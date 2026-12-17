package miwu.miot.kmp.utils

import de.jensklingenberg.ktorfit.Ktorfit
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.DefaultRequest
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.userAgent
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import miwu.miot.kmp.plugin.MiotAuth
import miwu.miot.common.MIOT_SERVER_URL
import miwu.miot.common.MI_HOME_USER_AGENT
import miwu.miot.exception.MiotAuthException
import miwu.miot.model.MiotUser

@Suppress("FunctionName")
fun MiotAuthHttpClient(user: MiotUser, engine: HttpClientEngine? = null) =
    if (engine == null) {
        MiotHttpClient { configureMiotAuth(user) }
    } else {
        HttpClient(engine) { configureMiotAuth(user) }
    }

private fun HttpClientConfig<*>.configureMiotAuth(user: MiotUser) {
    install(MiotAuth) {
        user(user)
    }
    install(ContentNegotiation) {
        json(json, ContentType.Application.Json)
        json(json, ContentType.Text.Plain)
    }
    install(DefaultRequest) {
        val deviceId = user.deviceId
        val userId = user.userId
        val serviceToken = user.serviceToken
        contentType(ContentType.Application.Json)
        userAgent(MI_HOME_USER_AGENT)
        headers["x-xiaomi-protocal-flag-cli"] = "PROTOCAL-HTTP2"
        headers["Cookie"] =
            "PassportDeviceId=${deviceId};userId=${userId};serviceToken=$serviceToken"
    }
    install(HttpTimeout) {
        val timeoutMillis = 30_000L
        connectTimeoutMillis = timeoutMillis
        requestTimeoutMillis = timeoutMillis
        socketTimeoutMillis = timeoutMillis
    }
    HttpResponseValidator {
        handleResponseExceptionWithRequest { error, _ ->
            if (error is ResponseException && error.response.status == HttpStatusCode.Unauthorized) {
                throw MiotAuthException.tokenExpired(error)
            }
        }
    }
    expectSuccess = true
}

@Suppress("FunctionName")
fun MiotAuthKtorfit(
    httpClient: HttpClient,
    baseUrl: String = MIOT_SERVER_URL,
) = Ktorfit.Builder()
    .baseUrl(baseUrl)
    .httpClient(httpClient)
    .build()
