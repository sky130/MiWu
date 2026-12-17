package miwu.miot.impl

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import miwu.miot.exception.MiotBusinessException
import miwu.miot.exception.MiotHttpException
import miwu.miot.impl.provider.MiotLoginProviderImpl
import miwu.miot.impl.provider.parseLogin
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class MiotLoginProviderTest {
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
    fun cancellingLongPollReleasesSessionAndPreservesNextLoginError() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
            server.enqueue(MockResponse().setBody("""&&&START&&&{"code":-42,"desc":"rejected"}"""))
            val client = MiotLoginProviderImpl(Dispatchers.IO)
            val url = server.url("/poll").toString()
            val pending = launch(Dispatchers.IO) { client.loginByQrCode(url) }
            assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
            withTimeout(5_000) {
                pending.cancelAndJoin()
                client.clearSession()
                val error = client.loginByQrCode(url).exceptionOrNull()
                assertEquals(-42, (error as MiotBusinessException).code)
            }
        }
    }

    @Test
    fun clearSessionCancelsInFlightLongPoll() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
            val client = MiotLoginProviderImpl(Dispatchers.IO)
            val pending = async(Dispatchers.IO) {
                client.loginByQrCode(server.url("/poll").toString())
            }
            assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
            withTimeout(2_000) { client.clearSession() }
            assertTrue(pending.await().isFailure)
        }
    }

    @Test
    fun httpErrorOmitsLoginUrl() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(403))
            val client = MiotLoginProviderImpl(Dispatchers.IO)
            val error = client.loginByQrCode(server.url("/poll?request=example").toString()).exceptionOrNull()
            assertEquals("HTTP 403", (error as MiotHttpException).message)
        }
    }
}
