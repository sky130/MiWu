package miwu.widget

import miwu.miot.model.spec.SpecAtt
import miwu.support.api.WidgetObserver
import miwu.support.generated.device.DeviceRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApplianceReadingTest {
    private val status = SpecAtt.Property(
        access = listOf("read", "notify"), description = "Status", format = "uint8", iid = 2,
        type = "urn:miot-spec-v2:property:status:00000007",
        valueList = listOf(SpecAtt.Property.Value("Idle", 1), SpecAtt.Property.Value("Busy", 3)),
    )
    private val remaining = SpecAtt.Property(
        access = listOf("read", "notify"), description = "Left Time", format = "uint16", iid = 10,
        type = "urn:miot-spec-v2:property:left-time:0000003C", unit = "minutes", valueRange = listOf(0, 1440, 1),
    )

    @Test
    fun washerOnlyReadsItsOwnProgramAndPreservesUnknownStates() {
        val washer = service(2, "washer:00007834", status, remaining)
        val readings = load("washer:0000A01F:mibx5-f30vn:1", washer, service(7, "oven:00007862", status))
        assertEquals(listOf(2 to 2, 2 to 10), readings.flatMap { it.propertyKeys() })
        val state = readings.first()
        assertEquals("--", state.display(0))
        assertEquals("Busy", state.display(3))
        assertEquals("min", readings.last().valueUnit)
        assertEquals("36", readings.last().display(36L))
    }

    @Test
    fun malformedProgramFieldsAndEventOnlyDevicesHaveNoReadings() {
        val inputs = listOf(
            status.copy(access = listOf("notify")), status.copy(valueList = null),
            status.copy(format = "string"), remaining.copy(unit = null), remaining.copy(access = listOf("write")),
        )
        for (property in inputs) {
            assertTrue(load("washer:0000A01F:mibx5-f30vn:1", service(2, "washer:00007834", property)).isEmpty())
        }
    }

    @Test
    fun fridgeKeepsSeparateChambersAndIgnoresTargetTemperature() {
        val temperature = SpecAtt.Property(
            access = listOf("read"), description = "Temperature", format = "int8", iid = 1,
            type = "urn:miot-spec-v2:property:temperature:00000020",
        )
        val target = temperature.copy(
            iid = 2, access = listOf("read", "write"), type = "urn:miot-spec-v2:property:target-temperature:00000021",
        )
        val cold = service(3, "fridge-chamber:0000781A", temperature, target).copy(description = "冷藏室")
        val freezer = cold.copy(iid = 4, description = "冷冻室")
        val readings = load("fridge:0000A00F:midjd-bf08s:4:0000D01E", cold, freezer)
        assertEquals(listOf("冷藏室", "冷冻室"), readings.map { it.label })
        assertEquals(listOf(3 to 1, 4 to 1), readings.flatMap { it.propertyKeys() })
        assertEquals("-18", readings.last().display(-18))
    }

    @Test
    fun sharedProfileKeepsLocksReadOnlyEvenIfSpecOffersWrites() {
        val registry = DeviceRegistry.registry
        assertEquals(registry.getValue("door"), registry.getValue("lock"))
        assertEquals(registry.getValue("lock"), registry.getValue("safe-box"))
        val door = status.copy(
            access = listOf("read", "write"), iid = 1021, type = "urn:miot-spec-v2:property:door-state:0000006B",
            valueList = listOf(SpecAtt.Property.Value("Locked", 1)),
        )
        val item = load("lock:0000A038:xiaomi-5cg:1", service(3, "door:00007856", door)).single()
        assertFalse(item.allowWrite)
        assertEquals("Locked", item.display(1))
        assertEquals("--", item.display(2))
    }

    private fun load(type: String, vararg services: SpecAtt.Service) = loadDeviceWidgets(
        SpecAtt("test", services.toList(), "urn:miot-spec-v2:device:$type").apply { initVariable() },
    ).map { it as ApplianceReading }

    private fun service(id: Int, type: String, vararg properties: SpecAtt.Property) = SpecAtt.Service(
        description = type, iid = id, properties = properties.toList(), type = "urn:miot-spec-v2:service:$type",
    )

    private fun ApplianceReading.display(value: Any): String? {
        dispatchProperty(siid, piid, value)
        var current: String? = null
        replayValue(object : WidgetObserver<String> {
            override fun onUpdateValue(value: String) { current = value }
        })
        return current
    }
}
