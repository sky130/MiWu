package miwu.widget

import kotlinx.coroutines.test.runTest
import miwu.miot.model.spec.SpecAtt
import miwu.support.MiwuWidget
import miwu.support.api.WidgetObserver
import miwu.support.generated.device.DeviceRegistry
import miwu.support.generated.mock.MockRegistry
import miwu.support.mock.MockMiotDevice
import miwu.support.mock.MockMiotDeviceClient
import miwu.support.translate.ChineseTranslateHelper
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
    fun fridgeReadsThreeIndependentChambersWithCloudReadAccess() = runTest {
        val temperature = SpecAtt.Property(
            access = listOf("read", "notify"), description = "Temperature", format = "int8", iid = 1,
            type = "urn:miot-spec-v2:property:temperature:00000020:midjd-bf08s:1:0000D01E",
            valueRange = listOf(-50, 100, 1), source = 1,
        )
        val cold = service(3, "fridge-chamber:0000781A:midjd-bf08s:1", temperature.copy(gattAccess = emptyList()))
            .copy(description = "Refrigerating Chamber")
        val frozen = cold.copy(iid = 4, description = "Freezing Chamber", properties = listOf(temperature))
        val variable = frozen.copy(iid = 6, description = "Change Chamber")
        val spec = SpecAtt(
            "Fridge", listOf(frozen, cold, variable), "urn:miot-spec-v2:device:fridge:0000A00F:midjd-bf08s:4:0000D01E",
        ).apply { initVariable() }.convertLanguage(mapOf(
            "service:003" to "冷藏室", "service:004" to "冷冻室", "service:006" to "变温舱",
        ))
        val readings = loadDeviceWidgets(spec, ChineseTranslateHelper).filterIsInstance<ApplianceReading>()
        assertEquals(listOf("冷冻室", "冷藏室", "变温舱"), readings.map { it.label })
        assertTrue(readings.none { it.allowWrite })
        val device = MockMiotDevice("test", "test", "test", spec.type)
        val client = MockRegistry.createMockClient("fridge", this, spec, device) as MockMiotDeviceClient
        client.onInit()
        val values = client.onGet(readings.flatMap { it.propertyKeys() }.toTypedArray()).getOrThrow().result
        assertEquals(listOf(-18, 4, 0), values.map { it.value })
        client.close()
    }

    @Test
    fun airFryerOnlyAcceptsKnownReadableSourceAndServiceForCookingState() {
        val fryer = "air-fryer:0000A0A4:xiaomi-maf16:3:0000D043"
        val cooking = status.copy(
            source = 1, gattAccess = emptyList(),
            valueList = listOf(SpecAtt.Property.Value("Off", 0), SpecAtt.Property.Value("Cooking Completed", 6)),
        )
        val program = service(2, "air-fryer:00007897:xiaomi-maf16:1", cooking, remaining.copy(iid = 22))
        val readings = load(fryer, program)
        assertEquals(listOf(2 to 2, 2 to 22), readings.flatMap { it.propertyKeys() })
        assertEquals("Cooking Completed", readings.first().display(6))
        assertEquals("--", readings.first().display(5))
        assertTrue(readings.none { it.allowWrite })
        assertTrue(load("washer:0000A01F:mibx5-f30vn:1", service(2, "washer:00007834", cooking)).isEmpty())
        assertTrue(load(fryer, service(2, "air-fryer:000078970", cooking)).isEmpty())
        for (invalid in listOf(
            cooking.copy(source = 4), cooking.copy(gattAccess = listOf("read")),
            cooking.copy(access = listOf("notify")), cooking.copy(valueList = null),
            cooking.copy(type = "urn:vendor-spec:property:status:00000007"),
        )) {
            assertTrue(load(fryer, program.copy(properties = listOf(invalid))).isEmpty())
        }
    }

    @Test
    fun cookerPollsProgramAndTimeOnlyFromStandardCloudProperties() {
        val cooker = "cooker:0000A00B:xiaomi-cmft3:2:0000D06B"
        val state = status.copy(iid = 1, source = 1)
        val time = remaining.copy(iid = 7, source = 1)
        val program = service(2, "cooker:00007815:xiaomi-cmft3:1:0000D06B", state, time)
        val readings = load(cooker, program)
        assertEquals(listOf(2 to 1, 2 to 7), readings.flatMap { it.propertyKeys() })
        assertEquals("Busy", readings.first().display(3))
        assertEquals("36", readings.last().display(36))
        assertTrue(readings.none { it.allowWrite })
        for (invalid in listOf(
            time.copy(source = 4), time.copy(unit = "percentage"), time.copy(format = "float"),
            time.copy(type = "urn:miot-spec-v2:property:left-time:0000003C0"),
            state.copy(valueList = emptyList()), state.copy(access = listOf("notify")),
        )) {
            assertTrue(load(cooker, program.copy(properties = listOf(invalid))).isEmpty())
        }
        assertTrue(load(cooker, service(2, "cooker:000078150", state)).isEmpty())
    }

    @Test
    fun toothbrushUsesCloudReadEvenWhenBatteryAlsoSupportsGatt() {
        val toothbrush = "toothbrush:0000A07E:xiaomi-cn01:1"
        val level = SpecAtt.Property(
            access = listOf("notify", "read"), description = "Battery Level", format = "uint8", iid = 1003,
            type = "urn:miot-spec-v2:property:battery-level:00000014:xiaomi-cn01:1",
            unit = "percentage", valueRange = listOf(0, 100, 1), source = 4, gattAccess = listOf("read", "notify"),
        )
        val battery = service(3, "battery:00007805:xiaomi-cn01:1", level)
        val reading = load(toothbrush, battery).single()
        assertEquals(setOf(3 to 1003), reading.propertyKeys())
        assertEquals("58", reading.display(58))
        assertFalse(reading.allowWrite)
        for (invalid in listOf(
            level.copy(access = listOf("notify")), level.copy(access = emptyList()), level.copy(source = 3),
            level.copy(unit = null), level.copy(format = "string"),
            level.copy(type = "urn:miot-spec-v2:property:battery-level:00000001"),
        )) {
            assertTrue(load(toothbrush, battery.copy(properties = listOf(invalid))).isEmpty())
        }
        assertTrue(load(toothbrush, service(3, "battery:000078050", level)).isEmpty())
    }

    @Test
    fun waterPurifierDistinguishesFilterLifeByServiceAndHidesAmbiguousNames() = runTest {
        val life = SpecAtt.Property(
            access = listOf("read", "notify"), description = "Filter Life Level", format = "uint8", iid = 1,
            type = "urn:miot-spec-v2:property:filter-life-level:0000001E:xiaomi-lx47:1",
            valueRange = listOf(0, 100, 1), unit = "percentage",
        )
        val filter = service(3, "filter:0000780B:xiaomi-lx47:1", life).copy(description = "Filter")
        val tds = service(4, "tds-sensor:0000780D", remaining.copy(
            iid = 2, type = "urn:miot-spec-v2:property:tds-out:0000002D", unit = null,
        ))
        val spec = SpecAtt(
            "Water Purifier", listOf(filter, tds, filter.copy(iid = 5)),
            "urn:miot-spec-v2:device:water-purifier:0000A013:xiaomi-lx47:1:0000D05A",
        ).apply { initVariable() }
        assertTrue(loadDeviceWidgets(spec).filterIsInstance<FilterLifeReading>().isEmpty())
        spec.convertLanguage(mapOf("service:003" to "PPC滤芯", "service:005" to "RO滤芯"))
        val widgets = loadDeviceWidgets(spec, ChineseTranslateHelper)
        val filters = widgets.filterIsInstance<FilterLifeReading>()
        assertEquals(listOf("PPC滤芯", "RO滤芯"), filters.map { it.serviceDescriptionTranslation })
        assertEquals(listOf(3 to 1, 5 to 1), filters.flatMap { it.propertyKeys() })
        assertTrue(filters.none { it.allowWrite })
        val device = MockMiotDevice("test", "test", "test", spec.type)
        val client = MockRegistry.createMockClient("water-purifier", this, spec, device) as MockMiotDeviceClient
        client.onInit()
        val values = client.onGet(arrayOf(3 to 1, 4 to 2, 5 to 1)).getOrThrow().result
        assertEquals(listOf(72, 12, 85), values.map { it.value })
        client.close()
        assertEquals("%", filters.first().valueUnit)
        assertEquals("72", filters.first().display(72L))
        assertEquals("0", filters.last().display(0))
        for (badValue in listOf(-1, 101, 0.5, Double.NaN)) assertEquals("--", filters.last().display(badValue))
        for (invalid in listOf(
            life.copy(access = listOf("notify")), life.copy(unit = "days"), life.copy(gattAccess = listOf("read")),
            life.copy(valueRange = listOf(0, 255, 1)), life.copy(type = "urn:vendor-spec:property:filter-life-level:0000001E"),
        )) {
            val malformed = spec.copy(services = listOf(filter.copy(properties = listOf(invalid))))
            assertTrue(loadDeviceWidgets(malformed).isEmpty())
        }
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

    @Test
    fun fridgeShowsSetPointOnlyForChambersWithoutMeasuredTemperature() {
        val target = remaining.copy(
            type = "urn:miot-spec-v2:property:target-temperature:00000021", unit = "celsius",
            format = "float", access = listOf("read", "write"), valueRange = listOf(-24, 8, 1),
        )
        val measured = target.copy(iid = 1, type = "urn:miot-spec-v2:property:temperature:00000020")
        val cold = service(3, "fridge-chamber:0000781A", target, measured).copy(description = "冷藏室")
        val frozen = service(4, "fridge-chamber:0000781A", target).copy(description = "冷冻室")
        val type = "fridge:0000A00F:midjd-bf08s:4:0000D01E"
        val readings = load(type, cold, frozen)
        assertEquals(listOf("冷藏室", "冷冻室 · 设定温度"), readings.map { it.label })
        assertTrue(readings.none { it.allowWrite })
        assertEquals("-18", readings.last().display(-18))
        assertTrue(load(type, frozen.copy(properties = listOf(target.copy(unit = null)))).isEmpty())
    }

    @Test
    fun additionalReadingsRequireTheCorrectServiceAndCloudReadPermission() {
        val level = remaining.copy(
            type = "urn:miot-spec-v2:property:battery-level:00000014", unit = "percentage",
            format = "uint8", source = 4, valueRange = listOf(0, 100, 1), gattAccess = listOf("read"),
        )
        val remote = "remote-control:0000A001:test:1"
        assertEquals("65", load(remote, service(2, "single-use-battery:0000793E", level)).single().display(65))
        assertTrue(load(remote, service(2, "single-use-battery:0000793E", level.copy(access = emptyList()))).isEmpty())
        val on = level.copy(type = "urn:miot-spec-v2:property:on:00000006", unit = null, format = "bool",
            source = null, gattAccess = null, valueRange = null, access = listOf("read", "write"))
        val rack = "towel-rack:0000A001:test:1"
        val reading = load(rack, service(2, "towel-rack:0000785D", on)).single()
        assertFalse(reading.allowWrite)
        assertEquals("已开启", reading.display(true))
        assertTrue(load(rack, service(2, "towel-rack:0000785D0", on)).isEmpty())
    }

    private fun load(type: String, vararg services: SpecAtt.Service) = loadDeviceWidgets(
        SpecAtt("test", services.toList(), "urn:miot-spec-v2:device:$type").apply { initVariable() },
    ).map { it as ApplianceReading }

    private fun service(id: Int, type: String, vararg properties: SpecAtt.Property) = SpecAtt.Service(
        description = type, iid = id, properties = properties.toList(), type = "urn:miot-spec-v2:service:$type",
    )

    private fun MiwuWidget<String>.display(value: Any): String? {
        dispatchProperty(siid, piid, value)
        var current: String? = null
        replayValue(object : WidgetObserver<String> {
            override fun onUpdateValue(value: String) { current = value }
        })
        return current
    }
}
