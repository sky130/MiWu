package miwu.miot.kmp.impl.provider

import io.ktor.client.call.body
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.DefaultRequest
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.cookies.fillDefaults
import io.ktor.client.plugins.cookies.matches
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.discardRemaining
import io.ktor.http.ContentType
import io.ktor.http.Cookie
import io.ktor.http.CookieEncoding
import io.ktor.http.HttpHeaders
import io.ktor.http.Headers
import io.ktor.http.Parameters
import io.ktor.http.Url
import io.ktor.http.URLBuilder
import io.ktor.http.contentType
import io.ktor.http.parseServerSetCookieHeader
import io.ktor.http.parameters
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.io.IOException
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import miwu.miot.common.LOGIN_LONG_POLL_TIMEOUT_MILLIS
import miwu.miot.common.MIOT_SID
import miwu.miot.common.QRCODE_GENERATE_URL
import miwu.miot.common.SERVICE_LOGIN_AUTH_URL
import miwu.miot.common.SERVICE_LOGIN_URL
import miwu.miot.common.getRandomDeviceId
import miwu.miot.common.removePrefix
import miwu.miot.exception.MiotAuthException
import miwu.miot.exception.MiotBusinessException
import miwu.miot.exception.MiotConnectionException
import miwu.miot.exception.MiotNetworkException
import miwu.miot.exception.MiotHttpException
import miwu.miot.exception.MiotTimeoutException
import miwu.dispatchers.IoDispatcher
import miwu.miot.kmp.utils.MiotHttpClient
import miwu.miot.kmp.utils.json
import miwu.miot.kmp.utils.md5
import miwu.miot.kmp.utils.to
import miwu.miot.model.MiotUser
import miwu.miot.model.login.Location
import miwu.miot.model.login.Login
import miwu.miot.model.login.LoginQrCode
import miwu.miot.model.login.ServiceData
import miwu.miot.provider.MiotLoginProvider
import miwu.miot.utils.runCatchingSuspend
import org.koin.core.annotation.Singleton
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock

@Singleton
class MiotLoginProviderImpl(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : MiotLoginProvider {
    private val cookiesStorage = SimpleCookiesStorage()
    // 同一登录流程独占 Cookie，避免不同账号串用。
    private val sessionMutex = Mutex()
    private val sessionJobMutex = Mutex()
    private var sessionJob = SupervisorJob()
    private val httpClient = MiotHttpClient {
        install(HttpCookies) {
            storage = cookiesStorage
        }
        install(ContentNegotiation) {
            json(json)
        }
        install(DefaultRequest) {
            contentType(ContentType.Application.Json)
        }
        install(HttpTimeout) {
            socketTimeoutMillis = LOGIN_LONG_POLL_TIMEOUT_MILLIS
            requestTimeoutMillis = LOGIN_LONG_POLL_TIMEOUT_MILLIS
            connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
        }
        expectSuccess = true
    }

    override suspend fun login(user: String, pwd: String): Result<MiotUser> =
        inLoginSession {
            runCatchingSuspend {
                cookiesStorage.clear()
                val sidDetails = getLocation().getOrThrow()
                val pwdHash = pwd.md5()
                val body = parameters {
                    append("qs", sidDetails.qs ?: "")
                    append("sid", sidDetails.sid ?: "")
                    append("_sign", sidDetails.sign ?: "")
                    append("callback", sidDetails.callback ?: "")
                    append("user", user)
                    append("hash", pwdHash)
                    append("_json", "true")
                }
                get<String>(SERVICE_LOGIN_AUTH_URL, body)
                    .getOrThrow()
                    .removePrefix()
                    .parseLogin()
                    .execute()
                    .getOrThrow()
            }
        }

    override suspend fun loginByQrCode(pollUrl: String): Result<MiotUser> =
        inLoginSession { executeQrLogin(pollUrl) }

    override suspend fun loginByQrCode(
        pollUrl: String,
        onSuccess: suspend CoroutineScope.(MiotUser) -> Unit,
        onTimeout: suspend CoroutineScope.() -> Unit,
        onFailure: suspend CoroutineScope.(Throwable?) -> Unit,
        context: CoroutineContext
    ): Unit = withContext(ioDispatcher) {
        val result = inLoginSession { executeQrLogin(pollUrl) }
        result.fold(
            onSuccess = { user -> withContext(context) { onSuccess(user) } },
            onFailure = { error ->
                withContext(context) {
                    if (error is MiotTimeoutException) onTimeout() else onFailure(error)
                }
            },
        )
    }

    override suspend fun generateLoginQrCode() =
        inLoginSession {
            runCatchingSuspend {
                cookiesStorage.clear()
                val generateQrCode = buildLoginQrCodeUrl(Clock.System.now().toEpochMilliseconds())
                get<String>(generateQrCode)
                    .getOrThrow()
                    .removePrefix()
                    .to<LoginQrCode>()
                    .getOrThrow()
            }
        }

    override suspend fun refreshServiceToken(miotUser: MiotUser) =
        inLoginSession {
            runCatchingSuspend {
                cookiesStorage.clear()
                val cookies = with(miotUser) {
                    listOf(
                        Cookie("deviceId", deviceId, encoding = CookieEncoding.RAW),
                        Cookie("userId", userId, encoding = CookieEncoding.RAW),
                        Cookie("cUserId", cUserId, encoding = CookieEncoding.RAW),
                        Cookie("passToken", passToken, encoding = CookieEncoding.RAW),
                    )
                }
                cookiesStorage.addAll(Url(SERVICE_LOGIN_URL), cookies)
                val data = getLocation().getOrThrow()
                val serviceToken = getServiceToken(data.location).getOrThrow()
                miotUser.copy(
                    ssecurity = data.ssecurity,
                    serviceToken = serviceToken,
                )
            }
        }

    override suspend fun clearSession() {
        sessionJobMutex.withLock {
            sessionJob.cancel()
            sessionJob = SupervisorJob()
            sessionMutex.withLock { cookiesStorage.clear() }
        }
    }

    private suspend fun <T> inLoginSession(block: suspend () -> T): T {
        val session = sessionJobMutex.withLock { sessionJob }
        val operation = Job(session)
        val caller = currentCoroutineContext()[Job]
        val callerHandle = caller?.invokeOnCompletion { cause ->
            if (cause != null) operation.cancel()
        }
        if (caller?.isActive == false) operation.cancel()
        return try {
            withContext(operation) {
                sessionMutex.withLock { block() }
            }
        } finally {
            callerHandle?.dispose()
            operation.cancel()
        }
    }

    private suspend fun executeQrLogin(pollUrl: String): Result<MiotUser> =
        runCatchingSuspend {
            val login = requestQrLogin(pollUrl).getOrThrow()
            val (location, securityToken) = getServiceData().getOrThrow()
            login.location = location
            login.ssecurity = securityToken
            login.execute().getOrThrow()
        }

    private suspend fun requestQrLogin(pollUrl: String): Result<Login> =
        runCatchingSuspend {
            val response = httpClient.get(pollUrl)
            val accountCookies = response.headers.findAllSetCookies()
                .filter { it.name in LOGIN_ACCOUNT_COOKIES }
                .map {
                    Cookie(
                        name = it.name,
                        value = it.value,
                        path = "/",
                        encoding = CookieEncoding.RAW,
                    )
                }
            cookiesStorage.addAll(Url(SERVICE_LOGIN_URL), accountCookies)
            response.body<String>().removePrefix().parseLogin()
        }.recoverCatching { throw it.asLoginException() }

    private suspend fun Login.execute(): Result<MiotUser> = runCatchingSuspend {
        if (userId <= 0 || cUserId.isBlank() || passToken.isBlank() ||
            location.isBlank() || ssecurity.isBlank()
        ) {
            throw MiotAuthException.tokenMissing()
        }
        val serviceToken = getServiceToken(location).getOrThrow()
        MiotUser(
            userId.toString(),
            cUserId,
            nonce,
            ssecurity,
            psecurity,
            passToken,
            serviceToken,
            getRandomDeviceId()
        )
    }

    private suspend fun getServiceToken(location: String) = runCatchingSuspend {
        val response = try {
            httpClient.get(location)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            throw e.asLoginException()
        }
        try {
            response.headers.findSetCookie("serviceToken")
                ?.value
                ?: throw MiotAuthException.tokenMissing()
        } finally {
            response.discardRemaining()
        }
    }

    private suspend fun getLocation(): Result<Location> = runCatchingSuspend {
        get<String>(SERVICE_LOGIN_URL)
            .getOrThrow()
            .removePrefix()
            .to<Location>()
            .getOrThrow()
            .getOrThrowAuthException()
    }

    private suspend fun getServiceData(): Result<ServiceData> = runCatchingSuspend {
        val data = get<String>(SERVICE_LOGIN_URL)
            .getOrThrow()
            .removePrefix()
            .to<ServiceData>()
            .getOrThrow()
        if (data.location.isBlank() || data.securityToken.isBlank()) {
            throw MiotAuthException.tokenMissing()
        }
        data
    }

    private suspend inline fun <reified T> get(
        url: String,
        body: Any? = null,
    ): Result<T> = runCatchingSuspend {
        if (body is Parameters) {
            httpClient.post(url) { setBody(FormDataContent(body)) }.body<T>()
        } else {
            httpClient.get(url) { if (body != null) setBody(body) }.body<T>()
        }
    }.recoverCatching { throw it.asLoginException() }

    private fun Throwable.asLoginException(): Throwable = when {
        this is MiotNetworkException -> this
        isLoginTimeout() -> MiotTimeoutException("Login", this)
        this is ResponseException -> MiotHttpException("HTTP ${response.status.value}")
        this is IOException -> MiotConnectionException("Login", this)
        else -> this
    }

    private class SimpleCookiesStorage : CookiesStorage {
        private data class StoredCookie(val cookie: Cookie, val createdAtMillis: Long)

        private val storage = mutableListOf<StoredCookie>()
        private val mutex = Mutex()

        override suspend fun get(requestUrl: Url): List<Cookie> = mutex.withLock {
            removeExpired()
            storage.map(StoredCookie::cookie).filter { it.matches(requestUrl) }
        }

        override suspend fun addCookie(requestUrl: Url, cookie: Cookie) {
            mutex.withLock {
                val normalized = cookie.fillDefaults(requestUrl)
                storage.removeAll {
                    it.cookie.name == normalized.name &&
                        it.cookie.domain == normalized.domain &&
                        it.cookie.path == normalized.path
                }
                storage += StoredCookie(normalized, Clock.System.now().toEpochMilliseconds())
                removeExpired()
            }
        }

        override fun close() {
            // The owning HttpClient closes this storage after requests have stopped.
        }

        suspend fun addAll(requestUrl: Url, cookies: List<Cookie>) {
            cookies.forEach { addCookie(requestUrl, it) }
        }

        suspend fun clear() = mutex.withLock { storage.clear() }

        private fun removeExpired() {
            val now = Clock.System.now().toEpochMilliseconds()
            storage.removeAll { stored ->
                val expiresAt = stored.cookie.maxAge?.let { stored.createdAtMillis + it * 1_000L }
                    ?: stored.cookie.expires?.timestamp
                expiresAt != null && expiresAt <= now
            }
        }
    }

    private companion object {
        const val CONNECT_TIMEOUT_MILLIS = 30_000L
    }

}

internal fun String.parseLogin(): Login {
    // 失败响应可能不含成功登录所需的用户字段，先保留业务码。
    val payload = json.parseToJsonElement(this).jsonObject
    val code = payload["code"]?.jsonPrimitive?.intOrNull
    if (code != null && code != 0) throw MiotBusinessException.loginFailed(code)
    return json.decodeFromJsonElement(Login.serializer(), payload)
}

internal fun Throwable.isLoginTimeout(): Boolean {
    var current: Throwable? = this
    while (current != null) {
        if (current is SocketTimeoutException ||
            current is HttpRequestTimeoutException ||
            current is MiotTimeoutException
        ) {
            return true
        }
        current = current.cause
    }
    return false
}

private val LOGIN_ACCOUNT_COOKIES = setOf("userId", "cUserId", "passToken")

internal fun Headers.findAllSetCookies(): List<Cookie> =
    getAll(HttpHeaders.SetCookie)
        ?.flatMap { it.splitSetCookieHeader() }
        ?.map { parseServerSetCookieHeader(it) }
        .orEmpty()

internal fun Headers.findSetCookie(name: String): Cookie? =
    findAllSetCookies().firstOrNull { it.name == name }

internal fun String.splitSetCookieHeader(): List<String> {
    var comma = indexOf(',')

    if (comma == -1) {
        return listOf(this)
    }

    val result = mutableListOf<String>()
    var current = 0

    var equals = indexOf('=', comma)
    var semicolon = indexOf(';', comma)
    while (current < length && comma > 0) {
        if (equals < comma) {
            equals = indexOf('=', comma)
        }

        var nextComma = indexOf(',', comma + 1)
        while (nextComma in 0..<equals) {
            comma = nextComma
            nextComma = indexOf(',', nextComma + 1)
        }

        if (semicolon < comma) {
            semicolon = indexOf(';', comma)
        }

        // No more keys remaining.
        if (equals < 0) {
            result += substring(current)
            return result
        }

        // No ';' between ',' and '=' => We're on a header border.
        if (semicolon == -1 || semicolon > equals) {
            result += substring(current, comma)
            current = comma + 1
            // Update comma index at the end of loop.
        }

        // ',' in value, skip it and find next.
        comma = nextComma
    }

    if (current < length) {
        result += substring(current)
    }

    return result
}

internal fun buildLoginQrCodeUrl(nowMillis: Long): String =
    URLBuilder(QRCODE_GENERATE_URL).apply {
        parameters.append("_qrsize", "240")
        parameters.append("qs", "?sid=$MIOT_SID")
        parameters.append("callback", "https://sts.api.io.mi.com/sts")
        parameters.append("sid", MIOT_SID)
        parameters.append("serviceParam", "")
        parameters.append("_locale", "zh_CN")
        parameters.append("_dc", nowMillis.toString())
    }.buildString()
