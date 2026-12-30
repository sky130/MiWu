package miwu.mock

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import miwu.miot.att.get.GetAtt
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.spec.SpecAtt
import miwu.support.mock.MockMiotDevice
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChargerMockClientTest {
    @Test
    fun ap01MockProvidesPortStatesAndRecalculatesTotalPower() = runTest {
        val spec = spec()
        val client = ChargerMockClient(this, spec, device(spec))
        client.onInit()

        assertEquals(true, read(client, 2 to 2))
        assertEquals(false, read(client, 2 to 5))
        assertEquals(65, read(client, 2 to 16))

        client.onSet(arrayOf((2 to 2) to false))
        runCurrent()
        assertEquals(false, read(client, 2 to 2))
        assertEquals(0, read(client, 2 to 16))

        client.onSet(arrayOf((2 to 5) to true))
        runCurrent()
        assertEquals(true, read(client, 2 to 5))
        assertEquals(45, read(client, 2 to 16))
    }

    private suspend fun read(client: ChargerMockClient, key: GetAtt): Any? =
        client.onGet(arrayOf(key)).getOrThrow().result.single().value

    private fun spec() = SpecAtt(
        description = "酷态科 AP01",
        type = "urn:miot-spec-v2:device:electric-power:0000A0BA:njcuk-ap01:1",
        services = listOf(
            SpecAtt.Service(
                description = "Charger",
                iid = 2,
                type = "urn:njcuk-spec:service:charger:00007802:njcuk-ap01:1",
                properties = listOf(
                    property("scene-mode", 1, "uint8", writable = true, values = listOf("AI", "Single")),
                    property("port-one-switch", 2, "bool", writable = true),
                    property("port-two-switch", 5, "bool", writable = true),
                    property("port-three-switch", 8, "bool", writable = true),
                    property("port-four-switch", 10, "bool", writable = true),
                    property("total-power", 16, "uint8", unit = "watt", range = listOf(0, 255, 1)),
                ),
            ),
        ),
    ).apply { initVariable() }

    private fun property(
        name: String,
        iid: Int,
        format: String,
        writable: Boolean = false,
        values: List<String> = emptyList(),
        range: List<Any>? = null,
        unit: String? = null,
    ) = SpecAtt.Property(
        access = buildList {
            add("read")
            if (writable) add("write")
        },
        description = name,
        format = format,
        iid = iid,
        type = "urn:njcuk-spec:property:$name:${iid.toString(16).padStart(8, '0')}:njcuk-ap01:1",
        unit = unit,
        valueList = values.mapIndexed { value, description -> SpecAtt.Property.Value(description, value + 1) }
            .takeIf { it.isNotEmpty() },
        valueRange = range,
    )

    private fun device(spec: SpecAtt): MiotDevice =
        MockMiotDevice("test", "test", "test", spec.type).copy(specType = spec.type)
}
