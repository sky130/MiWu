package miwu.widget

import miwu.miot.model.spec.SpecAtt
import miwu.support.api.WidgetObserver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PeripheralDeviceTest {
    @Test
    fun releasedPeripheralsLoadTheirStandardReadableProperties() {
        val cases = listOf(
            Case(
                device = "printer",
                service = "printer",
                properties = listOf(statusProperty("status", "00000007")),
            ),
            Case(
                device = "doorbell",
                service = "doorbell",
                properties = listOf(property("volume", "00000013", "uint8", access = readWriteNotify)),
            ),
            Case(
                device = "gateway",
                service = "gateway",
                properties = listOf(property("on", "00000006", "bool", access = readWriteNotify)),
            ),
            Case(
                device = "pump",
                service = "pump",
                properties = listOf(property("on", "00000006", "bool", access = readWriteNotify)),
            ),
            Case(
                device = "sphygmomanometer",
                service = "sphygmomanometer",
                properties = listOf(statusProperty("status", "00000007")),
            ),
            Case(
                device = "alertor",
                service = "alertor",
                properties = listOf(statusProperty("status", "00000007")),
            ),
            Case(
                device = "safety-seat",
                service = "safety-seat",
                properties = listOf(
                    property(
                        "ride-status", "00000387", "uint8", access = listOf("notify", "read"),
                        valueList = values(1 to "No Ride", 2 to "Riding"),
                    ),
                ),
            ),
            Case(
                device = "watermon",
                service = "water-use-details",
                properties = listOf(property("temperature", "00000020", "float", unit = "celsius")),
            ),
            Case(
                device = "pet-drinking-fountain",
                service = "pet-drinking-fountain",
                properties = listOf(
                    statusProperty("status", "00000007"),
                    property("water-shortage-status", "00000366", "bool"),
                ),
            ),
            Case(
                device = "plant-monitor",
                service = "plant-monitor",
                properties = listOf(
                    property("temperature", "00000020", "float", unit = "celsius"),
                    property("relative-humidity", "0000000C", "uint8", unit = "percentage"),
                    property("illumination", "0000004E", "float", unit = "lux"),
                    property("soil-ec", "00000084", "uint16"),
                ),
            ),
        )

        for (case in cases) {
            val readings = load(case.device, case.service, case.properties)
            assertEquals(case.device, case.properties.map { it.iid }, readings.map { it.piid })
            assertTrue(readings.all { it.allowWrite.not() })
        }
    }

    @Test
    fun standardPeripheralReadingsUseThePropertyValueAndIgnoreUnknownValues() {
        val gateway = load(
            "gateway",
            "gateway",
            listOf(property("on", "00000006", "bool", access = readWriteNotify)),
        ).single()
        assertEquals("已开启", gateway.display(true))

        val fountain = load(
            "pet-drinking-fountain",
            "pet-drinking-fountain",
            listOf(property("water-shortage-status", "00000366", "bool")),
        ).single()
        assertEquals("缺水", fountain.display(true))
        assertEquals("不缺水", fountain.display(false))

        val plant = load(
            "plant-monitor",
            "plant-monitor",
            listOf(property("soil-ec", "00000084", "uint16")),
        ).single()
        assertEquals("96", plant.display(96))
        assertEquals("--", plant.display(96.5))
    }

    @Test
    fun privateGattAndEventPropertiesDoNotCreatePeripheralReadings() {
        val standard = statusProperty("status", "00000007")
        val invalid = listOf(
            standard.copy(type = "urn:vendor-spec:property:status:00000007:vendor-1:1"),
            standard.copy(type = "urn:miot-spec-v2:property:status:0000FFFF:vendor-1:1"),
            standard.copy(source = 4, gattAccess = listOf<Any>("read", "notify")),
            standard.copy(access = listOf("notify")),
            standard.copy(access = listOf("write", "notify")),
        )

        for (property in invalid) {
            assertTrue(load("printer", "printer", listOf(property)).isEmpty())
        }

        val standardReadWrite = load(
            "doorbell",
            "doorbell",
            listOf(property("volume", "00000013", "uint8", access = readWriteNotify)),
        )
        assertFalse(standardReadWrite.isEmpty())
    }

    private fun load(device: String, service: String, properties: List<SpecAtt.Property>): List<ApplianceReading> {
        val spec = SpecAtt(
            description = "test",
            services = listOf(
                SpecAtt.Service(
                    description = service,
                    iid = 2,
                    properties = properties,
                    type = "urn:miot-spec-v2:service:$service:00007801:released-1:1",
                ),
            ),
            type = deviceUrn(device),
        ).apply { initVariable() }
        return loadDeviceWidgets(spec).filterIsInstance<ApplianceReading>()
    }

    private fun property(
        name: String,
        id: String,
        format: String,
        access: List<String> = readNotify,
        unit: String? = null,
        valueList: List<SpecAtt.Property.Value>? = null,
    ) = SpecAtt.Property(
        access = access,
        description = name,
        format = format,
        iid = nextPropertyId++,
        type = "urn:miot-spec-v2:property:$name:$id:released-1:1",
        unit = unit,
        valueList = valueList,
    )

    private fun statusProperty(name: String, id: String) = property(
        name = name,
        id = id,
        format = "uint8",
        valueList = values(1 to "Idle", 2 to "Busy"),
    )

    private fun values(vararg entries: Pair<Int, String>) = entries.map { (value, description) ->
        SpecAtt.Property.Value(description = description, value = value)
    }

    private fun ApplianceReading.display(value: Any): String? {
        dispatchProperty(siid, piid, value)
        var current: String? = null
        replayValue(object : WidgetObserver<String> {
            override fun onUpdateValue(value: String) {
                current = value
            }
        })
        return current
    }

    private data class Case(
        val device: String,
        val service: String,
        val properties: List<SpecAtt.Property>,
    )

    private companion object {
        val readNotify = listOf("read", "notify")
        val readWriteNotify = listOf("read", "write", "notify")
        var nextPropertyId = 1

        fun deviceUrn(name: String) = when (name) {
            "printer" -> "urn:miot-spec-v2:device:printer:0000A060:released-1:1"
            "doorbell" -> "urn:miot-spec-v2:device:doorbell:0000A03B:released-1:1"
            "gateway" -> "urn:miot-spec-v2:device:gateway:0000A019:released-1:1"
            "pump" -> "urn:miot-spec-v2:device:pump:0000A092:released-1:1"
            "sphygmomanometer" -> "urn:miot-spec-v2:device:sphygmomanometer:0000A07B:released-1:1"
            "alertor" -> "urn:miot-spec-v2:device:alertor:0000A040:released-1:1"
            "safety-seat" -> "urn:miot-spec-v2:device:safety-seat:0000A0D4:released-1:1"
            "watermon" -> "urn:miot-spec-v2:device:watermon:0000A0F1:released-1:1"
            "pet-drinking-fountain" ->
                "urn:miot-spec-v2:device:pet-drinking-fountain:0000A067:released-1:1"
            "plant-monitor" -> "urn:miot-spec-v2:device:plant-monitor:0000A030:released-1:1"
            else -> error("未覆盖的外围设备：$name")
        }
    }
}
