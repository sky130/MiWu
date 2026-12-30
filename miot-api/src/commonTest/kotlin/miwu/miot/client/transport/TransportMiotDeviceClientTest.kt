package miwu.miot.client.transport

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue
import miwu.miot.exception.MiotAuthException
import miwu.miot.exception.MiotClientException
import miwu.miot.exception.MiotBusinessException
import miwu.miot.exception.MiotParseException
import miwu.miot.model.MiotResponse
import miwu.miot.model.att.ActionList
import miwu.miot.model.att.PropertyList
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.request.ActionBody
import miwu.miot.model.request.GetParams
import miwu.miot.model.request.SetParams

class TransportMiotDeviceClientTest {
    @Test
    fun actionRequiresOneReceiptForTheRequestedDeviceServiceAndAction() = runBlocking {
        val expected = """{"did":"device","siid":1,"aiid":2,"code":0,"out":[42]}"""
        val invalid = listOf(
            "[]",
            "[$expected,$expected]",
            """[{"did":"other","siid":1,"aiid":2,"code":0,"out":[99]}]""",
            """[{"did":"device","siid":3,"aiid":2,"code":0}]""",
            """[{"did":"device","siid":1,"aiid":3,"code":-7}]""",
        )
        fun client(actions: String) = FakeDeviceClient(
            actionResponse = Json.decodeFromString("""{"code":0,"result":$actions}"""),
        )
        for (actions in invalid) {
            val result = client(actions).action(device(), 1, 2)
            assertTrue(result.exceptionOrNull()?.cause is MiotParseException)
        }
        assertEquals(listOf(42), client("[$expected]").action(device(), 1, 2).getOrThrow())
    }

    @Test
    fun missingOrUnrelatedWriteResultsCannotConfirmACommand() = runBlocking {
        val responses = listOf(
            "[]",
            """[{"did":"other","siid":1,"piid":2,"code":0}]""",
            """[{"did":"device","siid":1,"piid":3,"code":-7}]""",
            """[{"did":"device","siid":2,"piid":2,"code":1}]""",
        )
        for (response in responses) {
            val client = FakeDeviceClient(
                setResponse = Json.decodeFromString("""{"code":0,"result":$response}"""),
            )
            val result = client.set(device(), arrayOf((1 to 2) to false))
            assertTrue(result.exceptionOrNull()?.cause is MiotParseException)
        }
    }

    @Test
    fun batchWritesMatchEachRequestedPropertyRegardlessOfResponseOrder() = runBlocking {
        val client = FakeDeviceClient(
            setResponse = Json.decodeFromString(
                """{"code":0,"result":[{"did":"device","siid":1,"piid":3,"code":1},
                    {"did":"device","siid":1,"piid":2,"code":0}]}"""
            ),
        )
        val writes = arrayOf((1 to 2) to true, (1 to 3) to false)
        assertEquals(Unit, client.set(device(), writes).getOrThrow())
        val partial = client.set(device(), writes + ((1 to 4) to true))
        assertTrue(partial.exceptionOrNull()?.cause is MiotParseException)
    }

    @Test
    fun aMalformedSiblingDoesNotDiscardValidReadingsOrMixDevices() = runBlocking {
        val client = FakeDeviceClient(
            getResponse = Json.decodeFromString(
                """{"code":0,"result":[{"did":"device","siid":1,"piid":2,"code":0,"value":false},
                    {"siid":1,"piid":3,"code":-1},
                    {"did":"other","siid":1,"piid":2,"code":0,"value":true}]}"""
            ),
        )
        val response = client.get(device(), arrayOf(1 to 2, 1 to 3)).getOrThrow()
        assertEquals(false, response.result.single().value)
    }

    @Test
    fun pendingEntryIsAcceptedForCommandsOnly() = runBlocking {
        val properties = Json.decodeFromString<MiotResponse<PropertyList>>(
            """{"code":0,"result":[{"did":"device","siid":1,"piid":2,"code":1}]}"""
        )
        val client = FakeDeviceClient(
            getResponse = properties,
            setResponse = properties,
            actionResponse = Json.decodeFromString(
                """{"code":0,"result":[{"did":"device","siid":1,"aiid":2,"code":1}]}"""
            ),
        )

        assertEquals(Unit, client.set(device(), arrayOf((1 to 2) to false)).getOrThrow())
        assertEquals(Unit, client.action(device(), 1, 2).getOrThrow())
        assertEquals(1, client.get(device(), arrayOf(1 to 2)).getOrThrow().result.single().code)
    }

    @Test
    fun pendingEntryDoesNotMaskTopLevelOrSiblingRejection() = runBlocking {
        val client = FakeDeviceClient(
            setResponse = Json.decodeFromString(
                """{"code":0,"result":[{"did":"device","siid":1,"piid":2,"code":1},
                    {"did":"device","siid":1,"piid":3,"code":-7}]}"""
            ),
            actionResponse = MiotResponse(1, "denied", ActionList()),
        )
        val set = client.set(device(), arrayOf((1 to 2) to false, (1 to 3) to true))
        val action = client.action(device(), 1, 2)
        assertEquals(-7, (set.exceptionOrNull() as MiotBusinessException).code)
        assertEquals(1, (action.exceptionOrNull() as MiotBusinessException).code)
    }

    @Test
    fun getPreservesBusinessErrorTypeAndCode() = runBlocking {
        val client = FakeDeviceClient(
            getResponse = MiotResponse(-7, "denied", PropertyList()),
        )

        val error = assertFailsWith<MiotBusinessException> {
            client.get(device(), arrayOf(1 to 2)).getOrThrow()
        }

        assertEquals(-7, error.code)
        assertEquals("Get device properties failed: denied", error.message)
    }

    @Test
    fun setPreservesBusinessErrorTypeAndCode() = runBlocking {
        val client = FakeDeviceClient(
            setResponse = MiotResponse(-8, "read only", PropertyList()),
        )

        val error = assertFailsWith<MiotBusinessException> {
            client.set(device(), arrayOf((1 to 2) to true)).getOrThrow()
        }

        assertEquals(-8, error.code)
        assertEquals("Set device properties failed: read only", error.message)
    }

    @Test
    fun actionPreservesBusinessErrorTypeAndCode() = runBlocking {
        val client = FakeDeviceClient(
            actionResponse = MiotResponse(-9, "unavailable", ActionList()),
        )

        val error = assertFailsWith<MiotBusinessException> {
            client.action(device(), siid = 1, aiid = 2).getOrThrow()
        }

        assertEquals(-9, error.code)
        assertEquals("Execute device action failed: unavailable", error.message)
    }

    @Test
    fun failedRequestsKeepOperationAndCauseWithoutSpec() = runBlocking {
        val cause = IllegalStateException("offline")
        val client = FakeDeviceClient(failure = cause)
        val device = device().copy(specType = null)
        val requests = listOf(
            "get device attributes" to client.get(device, arrayOf(1 to 2)),
            "set device attributes" to client.set(device, arrayOf((1 to 2) to true)),
            "execute action" to client.action(device, 1, 2, 42),
        )
        for ((operation, result) in requests) {
            val error = assertFailsWith<MiotClientException> { result.getOrThrow() }
            assertTrue(error.message.orEmpty().contains(operation))
            assertSame(cause, error.cause)
        }
    }

    @Test
    fun expiredSessionRemainsIdentifiable() = runBlocking {
        val expired = MiotAuthException.tokenExpired()
        val client = FakeDeviceClient(failure = expired)
        assertSame(expired, client.get(device(), arrayOf(1 to 2)).exceptionOrNull())
        assertSame(expired, client.set(device(), arrayOf((1 to 2) to true)).exceptionOrNull())
        assertSame(expired, client.action(device(), 1, 2).exceptionOrNull())
    }

    private class FakeDeviceClient(
        private val failure: Throwable? = null,
        private val getResponse: MiotResponse<PropertyList> =
            MiotResponse(0, result = PropertyList()),
        private val setResponse: MiotResponse<PropertyList> =
            MiotResponse(0, result = PropertyList()),
        private val actionResponse: MiotResponse<ActionList> =
            MiotResponse(0, result = ActionList()),
    ) : TransportMiotDeviceClient() {
        override suspend fun requestGetProperties(body: GetParams) =
            failure?.let { throw it } ?: getResponse

        override suspend fun requestSetProperties(body: SetParams) =
            failure?.let { throw it } ?: setResponse

        override suspend fun requestAction(body: ActionBody) =
            failure?.let { throw it } ?: actionResponse

        override fun close() = Unit
    }

    private fun device() = MiotDevice(
        bssid = "",
        comFlag = 0,
        did = "device",
        extra = MiotDevice.Extra(),
        freqFlag = false,
        isOnline = true,
        latitude = "",
        longitude = "",
        mac = "",
        model = "model",
        name = "device",
        orderTime = 0,
        permitLevel = 0,
        pid = 0,
        specType = "urn:miot-spec-v2:device:light:0000A001:demo-1:1",
        token = "",
        uid = 1,
    )
}
