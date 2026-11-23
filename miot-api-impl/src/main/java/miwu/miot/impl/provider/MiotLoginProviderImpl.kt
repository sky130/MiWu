package miwu.miot.impl.provider

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CoroutineDispatcher
import miwu.dispatchers.IoDispatcher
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
import miwu.miot.exception.MiotHttpException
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
import miwu.miot.utils.md5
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
import java.util.concurrent.TimeoutException
import kotlin.coroutines.CoroutineContext

@Singleton
class MiotLoginProviderImpl(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : MiotLoginProvider {
    private val cookieJar = SimpleCookieJar()
    /** Passport cookies are part of one login transaction and must not cross flows. */
    private val sessionMutex = Mutex()
    private val miotLoginClient = OkHttpClient {
        userAgent(MI_HOME_USER_AGENT)
        cookieJar(cookieJar)
        readTimeout(5, TimeUnit.MINUTES)
    }

    override suspend fun login(user: String, pwd: String): Result<MiotUser> =
        sessionMutex.withLock {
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
                    .to<Login>()
                    .getOrThrow()
                    .execute()
                    .getOrThrow()
            }
        }

    override suspend fun loginByQrCode(loginUrl: String): Result<MiotUser> =
        sessionMutex.withLock { executeQrLogin(loginUrl) }

    override suspend fun loginByQrCode(
        loginUrl: String,
        onSuccess: suspend CoroutineScope.(MiotUser) -> Unit,
        onTimeout: suspend CoroutineScope.() -> Unit,
        onFailure: suspend CoroutineScope.(Throwable?) -> Unit,
        context: CoroutineContext
    ): Unit = withContext(ioDispatcher) {
        val result = sessionMutex.withLock { executeQrLogin(loginUrl) }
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
        sessionMutex.withLock {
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
        sessionMutex.withLock {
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

    override suspend fun clearSession() = sessionMutex.withLock { cookieJar.clear() }

    private suspend fun executeQrLogin(loginUrl: String): Result<MiotUser> =
        runCatchingSuspend {
            cookieJar.clear()
            try {
                get<String>(loginUrl)
                    .getOrThrow()
                    .removePrefix()
                    .to<Login>()
                    .getOrThrow()
                    .also {
                        val (location, securityToken) = getServiceData().getOrThrow()
                        it.location = location
                        it.ssecurity = securityToken
                    }
                    .execute()
                    .getOrThrow()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                throw e.asQrLoginException()
            }
        }

    private suspend fun Login.execute(): Result<MiotUser> = runCatchingSuspend {
        if (code != 0) throw MiotBusinessException.loginFailed(code, desc)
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
        val response = get<Response>(location).getOrElse { e ->
            when (e) {
                is SocketTimeoutException, is TimeoutException -> throw MiotTimeoutException("Login", e)
                is IOException -> throw MiotConnectionException("Login", e)
                else -> throw MiotHttpException("Login", e)
            }
        }
        response.findSetCookie("serviceToken")
            ?.value
            ?: throw MiotAuthException.tokenMissing()
    }

    private suspend fun getLocation(headers: Map<String, String> = emptyMap()): Result<Location> = runCatchingSuspend {
        // 如果Location的code不是预期的是否可以在这里就把结果包装成异常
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

    private fun Throwable.asQrLoginException(): Throwable = when {
        this is MiotNetworkException -> this
        this is SocketTimeoutException || this is TimeoutException ->
            MiotTimeoutException("QR login", this)
        this is IOException -> MiotConnectionException("QR login", this)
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

        @Synchronized
        fun clear() = storage.clear()
    }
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

internal fun Response.findSetCookie(name: String): Cookie? =
    headers.values("Set-Cookie")
        .mapNotNull { Cookie.parse(request.url, it) }
        .firstOrNull { it.name == name }
