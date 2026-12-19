package miwu.mock

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import miwu.miot.att.get.GetAtt
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.spec.SpecAtt
import miwu.support.mock.MockMiotDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceMockClientsTest {
    @Test
    fun switchMockKeepsRepeatedServicesIndependent() = runTest {
        val spec = spec(
            device = "switch",
            services = listOf(
                service("switch", 2, listOf(property("on", 1, "bool", writable = true)), actions = listOf(action("toggle", 1))),
                service("switch", 3, listOf(property("on", 1, "bool", writable = true)), actions = listOf(action("toggle", 1))),
            ),
        )
        val client = SwitchMockClient(this, spec, device(spec))
        client.onInit()

        client.onAction(2, 1)
        assertEquals(true, read(client, 2 to 1))
        assertEquals(false, read(client, 3 to 1))

        client.onAction(3, 1)
        assertEquals(true, read(client, 2 to 1))
        assertEquals(true, read(client, 3 to 1))
    }

    @Test
    fun curtainMockMovesThroughRunningStateBeforeReachingPosition() = runTest {
        val spec = spec(
            device = "curtain",
            services = listOf(
                service(
                    "curtain",
                    2,
                    listOf(
                        property("motor-control", 1, "uint8", writable = true, values = listOf("Open", "Close", "Pause")),
                        property("status", 2, "uint8", values = listOf("Opening", "Closing", "Stop")),
                        property("current-position", 3, "uint8", range = listOf(0, 100, 1)),
                        property("target-position", 4, "uint8", writable = true, range = listOf(0, 100, 1)),
                    ),
                ),
            ),
        )
        val client = CurtainMockClient(this, spec, device(spec))
        client.onInit()

        client.onSet(arrayOf((2 to 1) to 0))
        runCurrent()
        assertEquals(0, read(client, 2 to 2))
        assertEquals(100, read(client, 2 to 4))

        advanceTimeBy(2_999)
        runCurrent()
        assertEquals(0, read(client, 2 to 2))
        assertEquals(0, read(client, 2 to 3))

        advanceTimeBy(1)
        runCurrent()
        assertEquals(2, read(client, 2 to 2))
        assertEquals(100, read(client, 2 to 3))
        assertEquals(100, read(client, 2 to 4))
    }

    @Test
    fun mediaMockUpdatesPlayingStateAndVolume() = runTest {
        val spec = spec(
            device = "speaker",
            services = listOf(
                service(
                    "speaker",
                    2,
                    listOf(
                        property("volume", 1, "uint8", writable = true, range = listOf(0, 100, 1)),
                        property("mute", 2, "bool", writable = true),
                    ),
                ),
                service(
                    "play-control",
                    3,
                    listOf(property("playing-state", 1, "uint8", values = listOf("Stop", "Pause", "Playing"))),
                    actions = listOf(action("play", 1), action("pause", 2), action("volume-up", 3)),
                ),
            ),
        )
        val client = MediaMockClient(this, spec, device(spec))
        client.onInit()

        client.onAction(3, 1)
        assertEquals(2, read(client, 3 to 1))
        client.onAction(3, 3)
        assertEquals(41, read(client, 2 to 1))
        client.onAction(3, 2)
        assertEquals(1, read(client, 3 to 1))
    }

    @Test
    fun programApplianceMockReflectsStartPauseAndStop() = runTest {
        val spec = spec(
            device = "washer",
            services = listOf(
                service(
                    "washer",
                    2,
                    listOf(
                        property("status", 1, "uint8", values = listOf("Off", "Busy", "Paused")),
                        property("run-status", 2, "uint8", values = listOf("Not Run", "Running", "Paused")),
                        property("on", 3, "bool", writable = true),
                        property("left-time", 4, "uint16", range = listOf(0, 1_440, 1)),
                    ),
                    actions = listOf(action("start-wash", 1), action("pause", 2), action("stop", 3)),
                ),
            ),
        )
        val client = ProgramApplianceMockClient(this, spec, device(spec))
        client.onInit()

        client.onAction(2, 1)
        assertEquals(1, read(client, 2 to 1))
        assertEquals(1, read(client, 2 to 2))
        assertEquals(45, read(client, 2 to 4))

        client.onAction(2, 2)
        assertEquals(2, read(client, 2 to 1))
        assertEquals(2, read(client, 2 to 2))

        client.onAction(2, 3)
        assertEquals(0, read(client, 2 to 1))
        assertEquals(0, read(client, 2 to 2))
        assertEquals(0, read(client, 2 to 4))
    }

    @Test
    fun mockClientRejectsUnknownAndReadonlyWrites() = runTest {
        val spec = spec(
            device = "switch",
            services = listOf(
                service(
                    "switch",
                    2,
                    listOf(
                        property("on", 1, "bool", writable = true),
                        property("status", 2, "uint8"),
                        property("mode", 3, "uint8", writable = true, values = listOf("Auto", "Manual")),
                    ),
                ),
            ),
        )
        val client = SwitchMockClient(this, spec, device(spec))
        client.onInit()

        assertTrue(client.onSet(arrayOf((2 to 2) to 1)).isFailure)
        assertTrue(client.onSet(arrayOf((2 to 3) to 99)).isFailure)
        assertTrue(client.onSet(arrayOf((2 to 99) to true)).isFailure)
        assertTrue(client.onAction(2, 99).isFailure)
    }

    @Test
    fun stateMachineFailuresAreObservable() = runTest {
        val spec = spec(
            device = "switch",
            services = listOf(
                service("switch", 2, listOf(property("on", 1, "bool", writable = true))),
            ),
        )
        val client = FailingMockClient(this, spec, device(spec))
        client.onInit()
        val failure = async { client.failures.first() }

        client.onSet(arrayOf((2 to 1) to true))
        runCurrent()

        val error = failure.await()
        assertEquals(2, error.siid)
        assertEquals(1, error.piid)
    }

    private suspend fun read(client: miwu.support.mock.MockMiotDeviceClient, key: GetAtt): Any? =
        client.onGet(arrayOf(key)).getOrThrow().result.single().value

    private fun spec(device: String, services: List<SpecAtt.Service>) = SpecAtt(
        description = device,
        services = services,
        type = "urn:miot-spec-v2:device:$device:0000A000:test-1:1",
    ).apply { initVariable() }

    private fun service(
        name: String,
        iid: Int,
        properties: List<SpecAtt.Property>,
        actions: List<SpecAtt.Action> = emptyList(),
    ) = SpecAtt.Service(
        actions = actions,
        description = name,
        iid = iid,
        properties = properties,
        type = "urn:miot-spec-v2:service:$name:00007800:test-1:1",
    )

    private fun property(
        name: String,
        iid: Int,
        format: String,
        writable: Boolean = false,
        values: List<String> = emptyList(),
        range: List<Any>? = null,
    ) = SpecAtt.Property(
        access = buildList {
            add("read")
            if (writable) add("write")
        },
        description = name,
        format = format,
        iid = iid,
        type = "urn:miot-spec-v2:property:$name:00000001:test-1:1",
        valueList = values.mapIndexed { value, description -> SpecAtt.Property.Value(description, value) }
            .takeIf { it.isNotEmpty() },
        valueRange = range,
    )

    private fun action(name: String, iid: Int) = SpecAtt.Action(
        description = name,
        iid = iid,
        `in` = emptyList(),
        out = emptyList(),
        type = "urn:miot-spec-v2:action:$name:00000001:test-1:1",
    )

    private class FailingMockClient(
        mockScope: kotlinx.coroutines.CoroutineScope,
        specAtt: SpecAtt,
        device: MiotDevice,
    ) : miwu.support.mock.MockMiotDeviceClient(mockScope, specAtt, device) {
        override fun onInit() {
            registerProperty("switch", "on") { _, _, _ -> error("状态机失败") }
        }
    }

    private fun device(spec: SpecAtt): MiotDevice =
        MockMiotDevice("test", "test", "test", spec.type).copy(specType = spec.type)
}
