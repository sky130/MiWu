package miwu.miot.client.transport

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import miwu.miot.exception.MiotBusinessException
import miwu.miot.model.MiotResponse
import miwu.miot.model.att.ActionList
import miwu.miot.model.att.PropertyList
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.request.ActionBody
import miwu.miot.model.request.GetParams
import miwu.miot.model.request.SetParams

class TransportMiotDeviceClientTest {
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

    private class FakeDeviceClient(
        private val getResponse: MiotResponse<PropertyList> =
            MiotResponse(0, result = PropertyList()),
        private val setResponse: MiotResponse<PropertyList> =
            MiotResponse(0, result = PropertyList()),
        private val actionResponse: MiotResponse<ActionList> =
            MiotResponse(0, result = ActionList()),
    ) : TransportMiotDeviceClient() {
        override suspend fun requestGetProperties(body: GetParams) =
            getResponse

        override suspend fun requestSetProperties(body: SetParams) =
            setResponse

        override suspend fun requestAction(body: ActionBody) =
            actionResponse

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
