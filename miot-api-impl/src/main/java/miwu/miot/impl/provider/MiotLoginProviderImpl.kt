package miwu.miot.impl.provider

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CoroutineDispatcher
import miwu.dispatchers.IoDispatcher
import miwu.miot.common.LOGIN_LONG_POLL_TIMEOUT_MILLIS
import miwu.miot.common.MIOT_SID
import miwu.miot.common.MI_HOME_USER_AGENT
import miwu.miot.common.QRCODE_GENERATE_URL
import miwu.miot.common.SERVICE_LOGIN_AUTH_URL
import miwu.miot.common.SERVICE_LOGIN_URL
import miwu.miot.common.getRandomDeviceId
import miwu.miot.common.removePrefix
import miwu.miot.exception.MiotAuthException
import miwu.miot.exception.MiotBusinessException
import miwu.miot.exception.MiotConnectionException
import miwu.miot.exception.MiotNetworkException
import miwu.miot.exception.MiotTimeoutException
import miwu.miot.model.MiotUser
import miwu.miot.model.login.Login
import miwu.miot.model.login.LoginQrCode
import miwu.miot.model.login.ServiceData
import miwu.miot.model.login.Location
import miwu.miot.provider.MiotLoginProvider
import miwu.miot.utils.FormBody
import miwu.miot.utils.OkHttpClient
import miwu.miot.utils.get
import miwu.miot.utils.json
import miwu.miot.utils.md5
import miwu.miot.utils.request
import miwu.miot.utils.to
import miwu.miot.utils.userAgent
import miwu.miot.utils.runCatchingSuspend
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.RequestBody
import okhttp3.Response
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.koin.core.annotation.Singleton
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.TimeoutException
import kotlin.coroutines.CoroutineContext

@Singleton
class MiotLoginProviderImpl(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : MiotLoginProvider {
    private val cookieJar = SimpleCookieJar()
    // 同一登录流程独占 Cookie，避免不同账号串用。
    private val sessionMutex = Mutex()
    private val sessionGeneration = AtomicLong(0)
    private val miotLoginClient = OkHttpClient {
        userAgent(MI_HOME_USER_AGENT)
        cookieJar(cookieJar)
        connectTimeout(30, TimeUnit.SECONDS)
        writeTimeout(30, TimeUnit.SECONDS)
        // 长轮询读超时留出余量，确保应用层扫码 timeout 先生效。
        readTimeout(LOGIN_LONG_POLL_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
    }

    override suspend fun login(user: String, pwd: String): Result<MiotUser> =
        inLoginSession {
            runCatchingSuspend {
                cookieJar.clear()
                val sidDetails = getLocation().getOrThrow()
                val pwdHash = pwd.md5()
                val body = FormBody {
                    add("qs", sidDetails.qs ?: "")
                    add("sid", sidDetails.sid ?: "")
                    add("_sign", sidDetails.sign ?: "")
                    add("callback", sidDetails.callback ?: "")
                    add("user", user)
                    add("hash", pwdHash)
                    add("_json", "true")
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

    override suspend fun generateLoginQrCode(): Result<LoginQrCode> =
        inLoginSession {
            runCatchingSuspend {
                cookieJar.clear()
                val generateQrCode = buildLoginQrCodeUrl(System.currentTimeMillis())
                get<String>(generateQrCode)
                    .getOrThrow()
                    .removePrefix()
                    .to<LoginQrCode>()
                    .getOrThrow()
            }
        }

    override suspend fun refreshServiceToken(miotUser: MiotUser): Result<MiotUser> =
        inLoginSession {
            runCatchingSuspend {
                cookieJar.clear()
                val cookieHeader = with(miotUser) {
                    listOf(
                        "deviceId=$deviceId",
                        "userId=$userId",
                        "cUserId=$cUserId",
                        "passToken=$passToken",
                    ).joinToString("; ")
                }
                val data = getLocation(mapOf("Cookie" to cookieHeader)).getOrThrow()
                val serviceToken = getServiceToken(data.location).getOrThrow()
                miotUser.copy(
                    ssecurity = data.ssecurity,
                    serviceToken = serviceToken,
                )
            }
        }

    override suspend fun clearSession() {
        sessionGeneration.incrementAndGet()
        // 先打断旧会话的网络请求，避免退出流程等待长轮询或慢刷新。
        miotLoginClient.dispatcher.cancelAll()
        sessionMutex.withLock { cookieJar.clear() }
    }

    private suspend fun <T> inLoginSession(block: suspend () -> T): T {
        val generation = sessionGeneration.get()
        return sessionMutex.withLock {
            if (generation != sessionGeneration.get()) {
                throw CancellationException("Login session invalidated")
            }
            block()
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
        miotLoginClient.request(pollUrl, dispatcher = ioDispatcher) { response ->
            cookieJar.saveAccountCookies(response)
            response.body.string().removePrefix().parseLogin()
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

    private suspend fun getServiceToken(location: String): Result<String> = runCatchingSuspend {
        miotLoginClient.request(location, dispatcher = ioDispatcher) {
            it.findSetCookie("serviceToken")?.value ?: throw MiotAuthException.tokenMissing()
        }.getOrElse { throw it.asLoginException() }
    }

    private suspend fun getLocation(headers: Map<String, String> = emptyMap()): Result<Location> = runCatchingSuspend {
        get<String>(SERVICE_LOGIN_URL, headers = headers)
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
        body: RequestBody? = null,
        headers: Map<String, String> = emptyMap(),
    ): Result<T> = miotLoginClient.get<T>(url, body, headers, ioDispatcher)
        .recoverCatching { throw it.asLoginException() }

    private fun Throwable.asLoginException(): Throwable = when {
        this is MiotNetworkException -> this
        this is SocketTimeoutException || this is TimeoutException ->
            MiotTimeoutException("Login", this)
        this is IOException -> MiotConnectionException("Login", this)
        else -> this
    }

    class SimpleCookieJar : CookieJar {
        private val storage = mutableListOf<Cookie>()

        @Synchronized
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            cookies.forEach { cookie ->
                storage.removeAll {
                    it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path
                }
                if (cookie.expiresAt > System.currentTimeMillis()) storage += cookie
            }
        }

        @Synchronized
        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            storage.removeAll { it.expiresAt <= now }
            return storage.filter { it.matches(url) }
        }

        fun saveAccountCookies(response: Response) {
            val targetUrl = SERVICE_LOGIN_URL.toHttpUrl()
            val cookies = response.findSetCookies()
                .filter { it.name in LOGIN_ACCOUNT_COOKIES }
                .map { cookie ->
                    Cookie.Builder()
                        .name(cookie.name)
                        .value(cookie.value)
                        .hostOnlyDomain(targetUrl.host)
                        .path("/")
                        .apply {
                            if (cookie.expiresAt != Long.MAX_VALUE) expiresAt(cookie.expiresAt)
                            if (cookie.secure) secure()
                            if (cookie.httpOnly) httpOnly()
                        }
                        .build()
                }
            saveFromResponse(targetUrl, cookies)
        }

        @Synchronized
        fun clear() = storage.clear()
    }
}

internal fun String.parseLogin(): Login {
    // 失败响应可能不含成功登录所需的用户字段，先保留业务码。
    val payload = json.parseToJsonElement(this).jsonObject
    val code = payload["code"]?.jsonPrimitive?.intOrNull
    if (code != null && code != 0) throw MiotBusinessException.loginFailed(code)
    return json.decodeFromJsonElement(Login.serializer(), payload)
}

internal fun buildLoginQrCodeUrl(nowMillis: Long): String =
    QRCODE_GENERATE_URL.toHttpUrl().newBuilder()
        .addQueryParameter("_qrsize", "240")
        .addQueryParameter("qs", "?sid=$MIOT_SID")
        .addQueryParameter("callback", "https://sts.api.io.mi.com/sts")
        .addQueryParameter("sid", MIOT_SID)
        .addQueryParameter("serviceParam", "")
        .addQueryParameter("_locale", "zh_CN")
        .addQueryParameter("_dc", nowMillis.toString())
        .build()
        .toString()

private val LOGIN_ACCOUNT_COOKIES = setOf("userId", "cUserId", "passToken")

internal fun Response.findSetCookies(): List<Cookie> =
    headers.values("Set-Cookie")
        .mapNotNull { Cookie.parse(request.url, it) }

internal fun Response.findSetCookie(name: String): Cookie? =
    findSetCookies().firstOrNull { it.name == name }
