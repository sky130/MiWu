package miwu.miot.kmp

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import miwu.miot.kmp.service.HomeService
import miwu.miot.kmp.service.createHomeService
import miwu.miot.kmp.impl.provider.buildLoginQrCodeUrl
import miwu.miot.kmp.impl.provider.findSetCookie
import miwu.miot.kmp.impl.provider.isLoginTimeout
import miwu.miot.kmp.impl.provider.parseLogin
import miwu.miot.exception.MiotAuthException
import miwu.miot.exception.MiotBusinessException
import miwu.miot.kmp.utils.MiotAuthHttpClient
import miwu.miot.kmp.utils.MiotAuthKtorfit
import miwu.miot.exception.MiotTimeoutException
import miwu.miot.model.MiotUser
import miwu.miot.model.request.GetDevices

class MiotTransportContractTest {
    @Test
    fun failedLoginDoesNotRequireUserFields() {
        val error = assertFailsWith<MiotBusinessException> {
            """{"code":-42,"desc":"rejected"}""".parseLogin()
        }
        assertEquals(-42, error.code)
    }

    @Test
    fun qrLoginAcceptsMinimalUserFields() {
        val login = """
            {"code":0,"userId":9007199254740993,"cUserId":"client","passToken":"pass"}
        """.trimIndent().parseLogin()

        assertEquals(9007199254740993L, login.userId)
        assertEquals("client", login.cUserId)
        assertEquals("pass", login.passToken)
    }

    @Test
    fun getDevicesUsesSharedRequestContract() = runBlocking {
        var requestBody = ""
        val (client, service) = contractService { body -> requestBody = body }

        service.getDevices(GetDevices(homeId = 123L, ownerUid = 456L, limit = 78))

        val body = Json.parseToJsonElement(requestBody).jsonObject
        assertEquals("123", body.getValue("home_id").jsonPrimitive.content)
        assertEquals("456", body.getValue("home_owner").jsonPrimitive.content)
        assertEquals("78", body.getValue("limit").jsonPrimitive.content)
        client.close()
    }

    @Test
    fun textPlainNullResultPreservesBusinessError() = runBlocking {
        val (client, service) = contractService()

        val response = service.getDevices(GetDevices(homeId = 123L, ownerUid = 456L))

        assertEquals(-1, response.code)
        assertEquals("no permit", response.message)
        assertEquals(null, response.result)
        client.close()
    }

    @Test
    fun unauthorizedResponseInvalidatesTheSession() = runBlocking {
        val engine = MockEngine { respond("", status = HttpStatusCode.Unauthorized) }
        val client = MiotAuthHttpClient(TEST_USER, engine)
        try {
            val service = MiotAuthKtorfit(client, "https://example.test/").createHomeService()
            assertFailsWith<MiotAuthException> {
                service.getDevices(GetDevices(homeId = 123L, ownerUid = 456L))
            }
        } finally {
            client.close()
        }
        Unit
    }

    @Test
    fun qrCodeParametersRemainIndividuallyAddressable() {
        val url = Url(buildLoginQrCodeUrl(123L))

        assertEquals("240", url.parameters["_qrsize"])
        assertEquals("?sid=xiaomiio", url.parameters["qs"])
        assertEquals("https://sts.api.io.mi.com/sts", url.parameters["callback"])
        assertEquals("xiaomiio", url.parameters["sid"])
        assertEquals("", url.parameters["serviceParam"])
        assertEquals("zh_CN", url.parameters["_locale"])
        assertEquals("123", url.parameters["_dc"])
    }

    @Test
    fun serviceTokenCanComeFromASecondSetCookieHeader() {
        val headers = headersOf(
            HttpHeaders.SetCookie,
            listOf("other=value; Path=/", "serviceToken=expected; Path=/"),
        )

        assertEquals("expected", headers.findSetCookie("serviceToken")?.value)
    }

    @Test
    fun wrappedLoginTimeoutIsClassifiedAsTimeout() {
        val timeout = MiotTimeoutException("Login")
        val wrapped = IllegalStateException("request failed", timeout)

        assertEquals(true, wrapped.isLoginTimeout())
    }

    private fun contractService(
        captureBody: (String) -> Unit = {},
    ): Pair<HttpClient, HomeService> {
        val engine = MockEngine { request ->
            val form = request.body as? FormDataContent
                ?: error("Unexpected request body: ${request.body::class}")
            captureBody(requireNotNull(form.formData["data"]))
            assertEquals(
                "PassportDeviceId=device-id;userId=user-id;serviceToken=service-token",
                request.headers[HttpHeaders.Cookie],
            )
            assertEquals(true, requireNotNull(form.formData["_nonce"]).isNotEmpty())
            assertEquals(true, requireNotNull(form.formData["signature"]).isNotEmpty())
            respond(
                content = """{"code":-1,"message":"no permit","result":null}""",
                headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Plain.toString()),
            )
        }
        val client = MiotAuthHttpClient(TEST_USER, engine)
        val service = MiotAuthKtorfit(client, "https://example.test/").createHomeService()
        return client to service
    }

    private companion object {
        val TEST_USER = MiotUser(
            userId = "user-id",
            cUserId = "c-user-id",
            nonce = 0,
            ssecurity = "c2VjcmV0",
            psecurity = "",
            passToken = "pass-token",
            serviceToken = "service-token",
            deviceId = "device-id",
        )
    }
}
