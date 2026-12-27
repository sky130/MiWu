package miwu.widget

import kotlinx.coroutines.test.runTest
import miwu.miot.model.spec.SpecAtt
import miwu.support.api.WidgetObserver
import miwu.support.generated.mock.MockRegistry
import miwu.support.mock.MockMiotDevice
import miwu.support.mock.MockMiotDeviceClient
import miwu.support.translate.ChineseTranslateHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SensorDeviceTest {
    @Test
    fun gasMockStartsWithTheDeclaredNormalStatusEvenWhenAlarmIsFirst() = runTest {
        val status = property(1, "status:00000007", "uint8").copy(
            valueList = values(1 to "Alarm", 2 to "Fault", 7 to "Normal Monitoring"),
        )
        val spec = SpecAtt(
            "Gas Sensor", listOf(service(2, "gas-sensor:00007837", status)),
            "urn:miot-spec-v2:device:gas-sensor:0000A022:test:1",
        )
        val device = MockMiotDevice("test", "mock-test", "test", spec.type)
        val client = MockRegistry.createMockClient("gas-sensor", this, spec, device) as MockMiotDeviceClient
        client.onInit()
        val reading = client.onGet(arrayOf(2 to 1)).getOrThrow().result.single()
        assertEquals(7, reading.value)
        assertEquals(1, status.getDefaultValue())
        client.close()
    }

    @Test
    fun gasKeepsTheExplicitExplosionLimitWithItsReading() {
        val concentration = property(3, "gas-concentration:00000067", "uint8", "percentage")
        val spec = SpecAtt(
            "Gas Sensor", listOf(service(2, "gas-sensor:00007837", concentration)),
            "urn:miot-spec-v2:device:gas-sensor:0000A022:lumi-acn02:1",
        )
        spec.convertLanguage(mapOf("service:002:property:003" to "天燃气浓度%LEL"))
        val reading = loadDeviceWidgets(spec, ChineseTranslateHelper).single()
        assertEquals("天然气浓度", reading.descriptionTranslation)
        assertEquals("%LEL", reading.valueUnit)
    }

    @Test
    fun gasUsesTheExistingStatusAndConcentrationBindings() {
        val widgets = load(
            "urn:miot-spec-v2:device:gas-sensor:0000A022:lumi-acn02:1",
            service(2, "gas-sensor:00007837",
                property(1, "status:00000007", "uint8").copy(valueList = values(1 to "Alarm", 0 to "Normal Monitoring")),
                property(2, "fault:00000009", "uint8"),
                property(3, "gas-concentration:00000067", "uint8", "percentage"),
            ),
        )
        assertEquals(listOf(StatusText::class, Text::class), widgets.map { it::class })
        assertEquals(listOf(2 to 1, 2 to 3), widgets.flatMap { it.propertyKeys() })
        assertEquals("%", widgets.last().valueUnit)
    }

    @Test
    fun smokeUsesTheInstancesEnumAndNeverInterpretsEventArgumentsAsStatus() {
        val status = load(
            "urn:miot-spec-v2:device:smoke-sensor:0000A023:bkxh-s1:1:0000D020",
            service(2, "smoke-sensor:00007838",
                property(1004, "status:00000007", "uint8").copy(
                    valueList = values(1 to "Normal Monitoring", 2 to "In Fire Alarm", 4 to "In Fault"),
                ),
                property(1059, "mute:00000040", "bool").copy(access = listOf("read", "write", "notify")),
                property(2, "event-type:000004B3", "uint8").copy(valueList = values(0 to "Smoke Alarm")),
            ),
        ).single() as SensorReading
        status.valueList[1].descriptionTranslation = "火灾报警"
        assertEquals("火灾报警", status.display(2L))
        assertEquals("In Fault", status.display(4))
        assertEquals("--", status.display(4.5))
        assertEquals("--", status.display(99))
    }

    @Test
    fun smokeTemperatureIsShownWhenTheDeviceExposesAReadableValue() {
        val reading = load(
            "urn:miot-spec-v2:device:smoke-sensor:0000A023:xiaomi-yg2:1:0000D020",
            service(2, "smoke-sensor:00007838",
                property(1001, "temperature:00000020", "float", "celsius"),
            ),
        ).single() as SensorReading
        assertEquals(setOf(2 to 1001), reading.propertyKeys())
        assertEquals("32.5", reading.display(32.5))
        assertEquals("--", reading.display(Double.NaN))
        assertTrue(load(
            "urn:miot-spec-v2:device:smoke-sensor:0000A023:xiaomi-yg2:1:0000D020",
            service(2, "smoke-sensor:00007838", property(1001, "temperature:00000020", "float", "kelvin")),
        ).isEmpty())
    }

    @Test
    fun booleanMeaningsAreSpecificToEachSensorAndInvalidReportsClearTheLastState() {
        fun checkState(urn: String, service: String, id: Int, type: String, yes: String, no: String) {
            val reading = load(urn, service(2, service, property(id, type, "bool"))).single() as SensorReading
            assertEquals(yes, reading.display(true))
            assertEquals(no, reading.display(false))
            assertEquals("--", reading.display(2))
        }
        checkState("urn:miot-spec-v2:device:magnet-sensor:0000A016:xiaomi-03:1",
            "magnet-sensor:00007827", 1012, "contact-state:0000007C", "已关闭", "已打开")
        checkState("urn:miot-spec-v2:device:submersion-sensor:0000A024:yutai-sj01:1:0000D017",
            "submersion-sensor:00007839", 1006, "submersion-state:0000007E", "浸水", "未浸水")
        checkState("urn:miot-spec-v2:device:smoke-sensor:0000A023:mirsz-s500:1",
            "smoke-sensor:00007838", 1043, "fire-alarm:000001F6", "报警", "未报警")
        checkState("urn:miot-spec-v2:device:occupancy-sensor:0000A0BF:bymiot-gl:1",
            "occupancy-sensor:000078C0", 1, "occupancy-status:00000166", "有人", "无人")
    }

    @Test
    fun motionAndItsDurationRemainIndependentReadings() {
        val readings = load(
            "urn:miot-spec-v2:device:motion-sensor:0000A014:lumi-aq2:1",
            service(2, "motion-sensor:00007825",
                property(1, "motion-state:0000007D", "bool"),
                property(2, "illumination:0000004E", "uint16", "lux"),
                property(3, "no-motion-duration:000000CB", "uint16", "minutes").copy(
                    valueList = values(2 to "2 Minutes", 5 to "5 Minutes"),
                ),
            ),
        ).filterIsInstance<SensorReading>()
        assertEquals(3, readings.size)
        assertEquals("有移动", readings[0].display(true))
        assertEquals("无移动", readings[0].display(false))
        assertEquals("25", readings[1].display(25))
        assertEquals("5 Minutes", readings[2].display(5))
        assertEquals("--", readings[2].display(1))
    }

    @Test
    fun motionEventsAndDurationDoNotImplyCurrentMotion() {
        val duration = load(
            "urn:miot-spec-v2:device:motion-sensor:0000A014:shuse-ss12:1:0000D013",
            service(2, "motion-sensor:00007825",
                property(5, "custom-no-motion-time:0000029D", "uint16", "minutes").copy(access = emptyList()),
                property(1001, "no-motion-duration:000000CB", "uint8").copy(
                    valueList = values(2 to "2 Minutes", 5 to "5 Minutes", 10 to "10 Minutes", 0 to "0 Minutes"),
                ),
            ),
        ).single() as SensorReading
        assertEquals(setOf(2 to 1001), duration.propertyKeys())
        assertEquals("0 Minutes", duration.display(0))
    }

    @Test
    fun shuseMotionSensorShowsItsReadableArmingMode() {
        val mode = property(1019, "customized-property-2:0000012C:shuse-ss20:1", "uint8").copy(
            source = 4,
            valueList = values(0 to "Deployment", 1 to "Deployment-Mute", 2 to "Retreat"),
        )
        val urn = "urn:miot-spec-v2:device:motion-sensor:0000A014:shuse-ss20:1:0000D013"
        val ble = service(4, "customized-service-for-ble:000078B4:shuse-ss20:1", mode)
        val reading = load(urn, ble).single() as SensorReading
        assertEquals("布防模式", reading.descriptionTranslation)
        assertTrue(!reading.allowWrite)
        assertTrue(load(urn.replace("ss20", "ss21"), ble).isEmpty())
        assertTrue(load(urn, ble.copy(iid = 5)).isEmpty())
        for (invalid in listOf(
            mode.copy(iid = 1018),
            mode.copy(valueList = values(0 to "On", 1 to "Off")),
            mode.copy(access = listOf("notify"), gattAccess = listOf("read")),
        )) {
            assertTrue(load(urn, ble.copy(properties = listOf(invalid))).isEmpty())
        }
        assertEquals("--", reading.display(1.5))
        assertEquals(setOf(4 to 1019), reading.propertyKeys())
        assertEquals("已布防", reading.display(0))
        assertEquals("静音布防", reading.display(1))
        assertEquals("已撤防", reading.display(2))
    }

    @Test
    fun motionStatusIgnoresBluetoothAndProximityOnTheSameService() {
        val device = "urn:miot-spec-v2:device:motion-sensor:0000A014:ainice-bt:2"
        val motion = property(21, "status:00000007:ainice-bt:1", "bool")
        val main = service(2, "motion-sensor:00007825:ainice-bt:1", motion.copy(iid = 4), motion.copy(iid = 16), motion)
        val reading = load(device, main).single() as SensorReading
        assertTrue(load(device, main.copy(properties = listOf(motion.copy(iid = 4)))).isEmpty())
        assertTrue(load(device.replace("ainice", "other"), main).isEmpty())
        assertTrue(load(device, main.copy(type = main.type.replace("00007825", "00000000"))).isEmpty())
        assertEquals(setOf(2 to 21), reading.propertyKeys())
        assertEquals("有移动", reading.display(true))
        assertEquals("无移动", reading.display(false))
    }

    @Test
    fun submersionStatusEnumIsDisplayedWhenStatePropertyIsMissing() {
        val status = property(1, "status:00000007", "uint8").copy(
            valueList = values(0 to "Dry", 1 to "Wet"),
        )
        val reading = load(
            "urn:miot-spec-v2:device:submersion-sensor:0000A024:vendor-status:1",
            service(2, "submersion-sensor:00007839", status),
        ).single() as SensorReading

        assertEquals(setOf(2 to 1), reading.propertyKeys())
        assertEquals("Dry", reading.display(0))
        assertEquals("Wet", reading.display(1))
    }

    @Test
    fun eventOnlyAndUnreadableSensorsDoNotCreateState() {
        val urn = "urn:miot-spec-v2:device:submersion-sensor:0000A024:lumi-aq1:1"
        val service = service(2, "submersion-sensor:00007839")
        assertTrue(load(urn, service).isEmpty())
        val state = property(1006, "submersion-state:0000007E", "bool")
        for (access in listOf(listOf("notify"), listOf("write"), emptyList())) {
            val unreadable = state.copy(access = access, gattAccess = listOf("read"))
            assertTrue(load(urn, service.copy(properties = listOf(unreadable))).isEmpty())
        }
    }

    @Test
    fun occupancyUsesOnlyTheOverallStateAndPreservesNonBinaryValues() {
        val status = property(1, "occupancy-status:00000166", "uint8").copy(
            valueList = values(0 to "No One", 1 to "Has Someone"),
        )
        val widgets = load(
            "urn:miot-spec-v2:device:occupancy-sensor:0000A0BF:xiaomi-p1:2",
            service(2, "occupancy-sensor:000078C0", status, property(5, "illumination:0000004E", "float", "lux")),
            service(4, "occupancy-sensor:000078C0", status),
            service(5, "occupancy-sensor:000078C0", status),
        )
        assertEquals(listOf(2 to 1, 2 to 5), widgets.flatMap { it.propertyKeys() })
        assertEquals(2, widgets.size)

        val occupancy = load(
            "urn:miot-spec-v2:device:occupancy-sensor:0000A0BF:bull-t1w1:1",
            service(2, "occupancy-sensor:000078C0", status.copy(
                iid = 1096, format = "uint32", valueList = values(0 to "No One", 1 to "Has One", 2 to "Disable"),
            )),
        ).single() as SensorReading
        assertEquals("Disable", occupancy.display(2L))
        assertEquals("--", occupancy.display(3L))

        val seconds = property(1, "occupancy-status:00000166", "int32", "seconds")
        assertTrue(load(
            "urn:miot-spec-v2:device:occupancy-sensor:0000A0BF:mipin-mc2:1:0000C824",
            service(2, "occupancy-sensor:000078C0", seconds),
        ).isEmpty())
    }

    @Test
    fun occupancyShowsOnlyTheCurrentStatesDurationInTheSameService() {
        val state = property(1, "occupancy-status:00000166", "bool")
        val present = property(3, "has-someone-duration:00000168", "uint8", "minutes")
        val absent = property(4, "no-one-duration:00000167", "uint8", "seconds")
        val spec = SpecAtt(
            "Occupancy Sensor",
            listOf(
                service(2, "occupancy-sensor:000078C0", state, present, absent,
                    property(2, "no-one-determine-time:00000169", "uint16", "seconds")),
                service(3, "occupancy-sensor:000078C0", state, present, absent),
            ),
            "urn:miot-spec-v2:device:occupancy-sensor:0000A0BF:bymiot-gl:1",
        )
        val reading = loadDeviceWidgets(spec, ChineseTranslateHelper).single() as SensorReading
        assertEquals(setOf(2 to 1, 2 to 3, 2 to 4), reading.propertyKeys())
        reading.dispatchProperty(2, 4, 15L)
        assertNull(reading.occupancyDuration)
        assertEquals("无人", reading.display(false))
        assertEquals("15 秒", reading.occupancyDuration)
        assertEquals("有人", reading.display(true))
        assertNull(reading.occupancyDuration)
        reading.dispatchProperty(2, 3, 8)
        assertEquals("8 分钟", reading.occupancyDuration)
        reading.dispatchProperty(2, 3, 0)
        assertNull(reading.occupancyDuration)
        assertEquals("无人", reading.display(false))
        assertNull(reading.occupancyDuration)

        val unsupported = service(2, "occupancy-sensor:000078C0", state,
            present.copy(access = listOf("notify"), gattAccess = listOf("read")), absent.copy(unit = null))
        assertEquals(setOf(2 to 1), load(spec.type, unsupported).single().propertyKeys())
    }

    @Test
    fun thermometerAddsTheReadableCo2ConcentrationWithoutGattSettingsOrExtraPollutants() {
        val urn = "urn:miot-spec-v2:device:temperature-humidity-sensor:0000A00A:xiaomi-3prog:1:0000D063"
        val sensor = service(7, "temperature-humidity-sensor:00007814",
            property(1001, "temperature:00000020", "float", "celsius"),
            property(1002, "relative-humidity:0000000C", "uint8", "percentage"))
        val co2 = property(1029, "co2-density:0000004B", "uint16", "ppm").copy(
            source = 4, gattAccess = listOf("read", "write", "notify"),
        )
        val ambient = service(8, "environment:0000780A", co2,
            property(1, "co2-collection-interval:00000632", "uint32", "seconds").copy(access = emptyList()),
            property(2, "hcho-density:000000B0", "float", "mg/m3"))
        val widgets = load(urn, sensor, ambient)
        assertEquals(listOf(7 to 1001, 7 to 1002, 8 to 1029), widgets.flatMap { it.propertyKeys() })
        val reading = widgets.last() as SensorReading
        assertEquals("ppm", reading.valueUnit)
        assertEquals("650", reading.display(650))
        assertEquals("--", reading.display(0.5))
        for (invalid in listOf(co2.copy(access = emptyList()), co2.copy(unit = null))) {
            assertEquals(2, load(urn, sensor, ambient.copy(properties = listOf(invalid))).size)
            val first = ambient.copy(iid = 6, properties = listOf(invalid))
            assertEquals(8, load(urn, sensor, first, ambient).last().siid)
        }
    }

    @Test
    fun illuminationRequiresNumericReadings() {
        val urn = "urn:miot-spec-v2:device:illumination-sensor:0000A029:lumi-mgl01:1:0000C80C"
        val light = property(1, "illumination:0000004E", "float", "lux")
        val reading = load(urn, service(2, "illumination-sensor:0000783D", light)).single() as SensorReading
        assertEquals("lux", reading.valueUnit)
        assertEquals("12.5", reading.display(12.5))
        assertEquals("--", reading.display(Double.NaN))
        assertEquals("--", reading.display("bad"))
        assertTrue(load(urn, service(2, "illumination-sensor:0000783D", light.copy(format = "bool"))).isEmpty())
    }

    @Test
    fun airMonitorMockUsesReadingsWithinTheDeclaredRanges() = runTest {
        val environment = service(3, "environment:0000780A",
            property(1, "relative-humidity:0000000C", "uint8", "percentage").copy(valueRange = listOf(0, 100, 1)),
            property(2, "temperature:00000020", "float", "celsius").copy(valueRange = listOf(-10, 40, 0.1)),
            property(4, "hcho-density:000000B0", "float", "mg/m3").copy(valueRange = listOf(0, 5, 0.001)),
        )
        val spec = SpecAtt("Monitor", listOf(environment), "urn:miot-spec-v2:device:air-monitor:0000A008:gvhome-jq01:1")
        val device = MockMiotDevice("test", "mock-test", "test", spec.type)
        val client = MockRegistry.createMockClient("air-monitor", this, spec, device) as MockMiotDeviceClient
        client.onInit()
        val results = client.onGet(arrayOf(3 to 1, 3 to 2, 3 to 4)).getOrThrow().result
        assertEquals(listOf<Number>(48, 23.5f, 0.017f), results.map { it.value })
        client.close()
    }

    @Test
    fun airMonitorShowsTemperatureHumidityAndOnePollutant() {
        val humidity = property(1, "relative-humidity:0000000C", "uint8", "percentage")
        val temperature = property(2, "temperature:00000020", "float", "celsius")
        val formaldehyde = load(
            "urn:miot-spec-v2:device:air-monitor:0000A008:gvhome-jq01:1",
            service(3, "environment:0000780A", humidity, temperature,
                property(3, "tvoc-density:00000065", "uint8"), property(4, "hcho-density:000000B0", "float", "mg/m3")),
        )
        assertEquals(listOf(3 to 1, 3 to 2, 3 to 4), formaldehyde.flatMap { it.propertyKeys() })
        assertEquals("0.017", (formaldehyde.last() as SensorReading).display(0.017))

        val particles = load(
            "urn:miot-spec-v2:device:air-monitor:0000A008:cgllc-cgdn1:2",
            service(3, "environment:0000780A", humidity,
                property(4, "pm2.5-density:00000034", "uint16", "μg/m3"), temperature.copy(iid = 7),
                property(8, "co2-density:0000004B", "uint16", "ppm")),
        )
        assertEquals(listOf(3 to 1, 3 to 4, 3 to 7), particles.flatMap { it.propertyKeys() })
        assertEquals(3, particles.filterIsInstance<Text>().size)
    }

    private fun load(urn: String, vararg services: SpecAtt.Service) =
        loadDeviceWidgets(SpecAtt("test", services.toList(), urn))

    private fun service(id: Int, type: String, vararg properties: SpecAtt.Property) = SpecAtt.Service(
        description = type, iid = id, type = "urn:miot-spec-v2:service:$type", properties = properties.toList(),
    )

    private fun property(id: Int, type: String, format: String, unit: String? = null) = SpecAtt.Property(
        access = listOf("read", "notify"), description = type, format = format, iid = id,
        type = "urn:miot-spec-v2:property:$type", unit = unit,
    )

    private fun values(vararg values: Pair<Int, String>) = values.map { SpecAtt.Property.Value(it.second, it.first) }

    private fun SensorReading.display(raw: Any): String? {
        dispatchProperty(siid, piid, raw)
        var text: String? = null
        replayValue(object : WidgetObserver<String> {
            override fun onUpdateValue(value: String) { text = value }
        })
        return text
    }
}
