package miwu.widget

import kotlinx.coroutines.flow.MutableStateFlow
import miwu.miot.model.spec.SpecAtt
import miwu.support.api.WidgetObserver
import miwu.support.layout.MiwuWidgetLayout
import miwu.support.manager.MiotDeviceManager
import miwu.support.translate.ChineseTranslateHelper
import miwu.support.unit.ValueUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerDeviceTest {
    private val on = SpecAtt.Property(
        access = listOf("read", "write", "notify"), description = "Switch Status", format = "bool",
        iid = 1, type = "urn:miot-spec-v2:property:on:00000006",
    )

    @Test
    fun switchBarHidesOnlyGenericPowerDescriptions() {
        fun subtitle(label: String): String? {
            val spec = device(
                "urn:miot-spec-v2:device:heater:0000A01A:test-1:1",
                channel(2, "Heater", on.copy(description = label), "heater:0000780A"),
            )
            return (loadDeviceWidgets(spec, ChineseTranslateHelper).single() as SwitchBar).subtitle
        }
        for (label in listOf(" 开关 ", "电源开关", "switch status", "Power Switch", "On", "")) {
            assertNull(label, subtitle(label))
        }
        assertEquals("夜灯开关", subtitle("夜灯开关"))
        assertEquals("开关 2", subtitle("开关 2"))
    }

    @Test
    fun translatedCameraNamesStillDistinguishLenses() {
        val spec = device(
            "urn:miot-spec-v2:device:camera:0000A01C:test-1:1",
            channel(2, "Camera Control", service = "camera-control:0000783B"),
            channel(3, "摄像头", service = "camera-control:0000783B"),
        )
        val cameras = loadDeviceWidgets(spec, ChineseTranslateHelper).filterIsInstance<SwitchBar>()
        assertEquals(listOf("摄像头 1", "摄像头 2"), cameras.map { it.subtitle })
    }

    @Test
    fun energyLabelDropsOnlyTheDisplayedUnitAndKeepsTheMeterScope() {
        fun label(text: String, unit: String? = null): String {
            val meter = on.copy(
                description = text, format = "float", unit = unit,
                type = "urn:miot-spec-v2:property:power-consumption:0000002F",
            )
            val spec = device(
                "urn:miot-spec-v2:device:outlet:0000A002:cuco-cp5prd:1",
                channel(10, "Power Consumption", meter, "power-consumption:0000780E"),
            )
            return loadDeviceWidgets(spec, ChineseTranslateHelper).single().descriptionTranslation
        }
        assertEquals("kWh", ValueUnit.fromProperty("power-consumption"))
        assertEquals("kWh", ValueUnit.from("kwh"))
        assertEquals("耗电量", label("耗电量，单位：1kwh"))
        assertEquals("今日耗电量", label("今日耗电量, 单位: kWh", "kwh"))
        assertEquals("耗电量，单位：0.1kWh", label("耗电量，单位：0.1kWh"))
        assertEquals("耗电量，单位：1kWh", label("耗电量，单位：1kWh", "Wh"))
        assertEquals("耗电量", label("耗电量（单位:0,01Kwh）", "kWh"))
        assertEquals("耗电量", label("耗电量 (单位：0.01 kWh)", "kWh"))
        assertEquals("今日耗电量", label("今日耗电量（单位：kWh）", "kWh"))
    }

    @Test
    fun threeGangSwitchUsesServiceNamesAndOnlyWritesTheSelectedChannel() {
        val spec = device(
            "urn:miot-spec-v2:device:switch:0000A003:xiaomi-pro3:2:0000C810",
            channel(2, "Left Switch Service"), channel(3, "Middle Switch Service"),
            channel(4, "Right Switch Service"), channel(9, service = "indicator-light:00007803"),
        )
        spec.convertLanguage(mapOf(
            "service:002" to "开关左键", "service:003" to "开关中键", "service:004" to "开关右键",
        ))
        val buttons = loadDeviceWidgets(spec).filterIsInstance<SwitchButton>()
        assertEquals(listOf(2 to 1, 3 to 1, 4 to 1), buttons.map { it.siid to it.piid })
        assertEquals(listOf("开关左键", "开关中键", "开关右键"), buttons.map { it.title })

        val manager = RecordingManager()
        buttons.forEach { button ->
            button.bind(manager)
            button.toggle()
            button.dispatchProperty(3, 1, true)
            button.toggle()
        }
        assertEquals(listOf(false, true, false), buttons.map { it.canToggle })
        assertEquals(listOf(Triple(3, 1, false)), manager.writes)
    }

    @Test
    fun outletKeepsMeterAndSkipsVendorChannelsWithTheSameNames() {
        val privateChannel = channel(3, property = on.copy(type = "urn:cuco-spec:property:on:00000001"))
            .copy(type = "urn:cuco-spec:service:switch:00007801")
        val meter = on.copy(
            format = "float", access = listOf("read", "notify"),
            type = "urn:miot-spec-v2:property:power-consumption:0000002F",
        )
        val spec = device(
            "urn:miot-spec-v2:device:outlet:0000A002:cuco-cp5prd:1",
            channel(2), channel(7, "USB Switch Status"), privateChannel,
            channel(10, "Power Consumption", meter, "power-consumption:0000780E"),
        )
        spec.convertLanguage(mapOf("service:002" to "总控", "service:007" to "USB"))
        val widgets = loadDeviceWidgets(spec)
        val buttons = widgets.filterIsInstance<SwitchButton>()
        assertEquals(listOf(2, 7), buttons.map { it.siid })
        assertEquals(listOf("总控", "USB"), buttons.map { it.title })
        assertEquals(10, widgets.filterIsInstance<Text>().single().siid)
    }

    @Test
    fun relayNumbersIdenticalNamesAndIgnoresTheSwitchSensor() {
        val widgets = loadDeviceWidgets(device(
            "urn:miot-spec-v2:device:relay:0000A03D:bymiot-wlv1:1",
            channel(2), channel(3), channel(4), channel(5), channel(6, service = "switch-sensor:00007828"),
        ))
        val buttons = widgets.filterIsInstance<SwitchButton>()
        assertEquals((2..5).toList(), buttons.map { it.siid })
        assertEquals((1..4).map { "Switch $it" }, buttons.map { it.title })
    }

    @Test
    fun sixteenChannelRelayDoesNotRequireNotify() {
        val channels = (2..17).map { channel(it, property = on.copy(access = listOf("read", "write"))) }
        val spec = device("urn:miot-spec-v2:device:relay:0000A03D:pwzn-banana:1", *channels.toTypedArray())
        val buttons = loadDeviceWidgets(spec).filterIsInstance<SwitchButton>()
        assertEquals((2..17).map { it to 1 }, buttons.flatMap { it.propertyKeys() })
        assertTrue(buttons.all { it.allowWrite && !it.allowNotify })
    }

    @Test
    fun cardSwitchBindsOnlyTheActualPowerProperty() {
        val inserted = on.copy(
            access = listOf("read", "notify"), type = "urn:miot-spec-v2:property:card-insertion-state:00000106",
        )
        val card = channel(2, "Card Switch", inserted, "card-switch:000078A4")
        val sensor = device("urn:miot-spec-v2:device:card-switch:0000A0AA:bymiot-sensor:2", card)
        val reading = loadDeviceWidgets(sensor).single() as ApplianceReading
        val states = mutableListOf<String>()
        reading.addObserver(object : WidgetObserver<String> {
            override fun onUpdateValue(value: String) { states.add(value) }
        })
        reading.dispatchProperty(2, 1, false)
        reading.dispatchProperty(2, 1, true)
        assertEquals(listOf("未插卡", "已插卡"), states)
        assertFalse(reading.allowWrite)
        assertEquals(setOf(2 to 1), reading.propertyKeys())

        val models = listOf(
            "urn:miot-spec-v2:device:card-switch:0000A0AA:uwize-yzw16:1:0000C81B" to 2,
            "urn:miot-spec-v2:device:card-switch:0000A0AA:ppe-swk01:1:0000C81B" to 3,
        )
        for ((urn, piid) in models) {
            val spec = device(urn, card.copy(properties = listOf(inserted, on.copy(iid = piid))))
            val button = loadDeviceWidgets(spec).filterIsInstance<SwitchButton>().single()
            assertEquals(setOf(2 to piid), button.propertyKeys())
            assertEquals("Switch Status", button.title)
        }
    }

    @Test
    fun cardSwitchReadsTheStandardCardSensorWithoutUsingGattPermissions() {
        val inserted = on.copy(
            access = listOf("read", "notify"), source = 1, gattAccess = emptyList(),
            description = "Card Insertion State", type = "urn:miot-spec-v2:property:card-insertion-state:00000106:ppe-swk01:1",
        )
        fun readings(sensor: SpecAtt.Property, service: String = "card-switch:000078A4:ppe-swk01:1") =
            loadDeviceWidgets(device(
                "urn:miot-spec-v2:device:card-switch:0000A0AA:ppe-swk01:1:0000C81B",
                channel(2, "Card Switch", sensor, service),
            )).filterIsInstance<ApplianceReading>()

        val card = readings(inserted).single()
        assertEquals(setOf(2 to 1), card.propertyKeys())
        assertFalse(card.allowWrite)
        assertTrue(readings(inserted, "card-switch:00007800").isEmpty())
        for (invalid in listOf(
            inserted.copy(access = listOf("notify")),
            inserted.copy(gattAccess = listOf("read")),
            inserted.copy(source = 4),
            inserted.copy(format = "uint8"),
            inserted.copy(type = "urn:vendor-spec:property:card-insertion-state:00000106"),
            inserted.copy(type = "urn:miot-spec-v2:property:card-insertion-state:000001060"),
        )) {
            assertTrue(readings(invalid).isEmpty())
        }
    }

    @Test
    fun onlyStandardReadableWritableBooleanPowerIsControllable() {
        val spec = device(
            "urn:miot-spec-v2:device:switch:0000A003:test-1:1",
            channel(2, property = on.copy(access = listOf("read", "notify"))),
            channel(3, property = on.copy(access = listOf("write"))),
            channel(4, property = on.copy(format = "uint8")),
            channel(5).copy(type = "urn:vendor-spec:service:switch:00007801"),
            channel(6),
        )
        val buttons = loadDeviceWidgets(spec).filterIsInstance<SwitchButton>()
        assertEquals(listOf(6 to 1), buttons.flatMap { it.propertyKeys() })
        assertEquals(listOf(6), buttons.filter { it.allowWrite }.map { it.siid })
    }

    @Test
    fun appliancePowerKeepsReadOnlyDisplayAndDoesNotAcquireSwitchChannels() {
        for (type in listOf("air-conditioner", "air-purifier")) {
            val spec = device(
                "urn:miot-spec-v2:device:$type:0000A000:test-1:1",
                channel(2, "Appliance", on.copy(access = listOf("read")), "$type:00007800"), channel(3),
            )
            val button = loadDeviceWidgets(spec).filterIsInstance<SwitchButton>().single()
            assertEquals(setOf(2 to 1), button.propertyKeys())
            assertEquals("Switch Status", button.title)
            button.dispatchProperty(2, 1, true)
            assertFalse(button.canToggle)
        }
    }

    private fun device(type: String, vararg services: SpecAtt.Service) =
        SpecAtt("test", services.toList(), type).apply { initVariable() }

    private fun channel(
        iid: Int,
        description: String = "Switch",
        property: SpecAtt.Property = on,
        service: String = "switch:0000780C",
    ) = SpecAtt.Service(
        description = description, iid = iid, properties = listOf(property), type = "urn:miot-spec-v2:service:$service",
    )

    private class RecordingManager : MiotDeviceManager() {
        override val state = MutableStateFlow<State>(State.Idle)
        override val layout = MiwuWidgetLayout()
        val writes = mutableListOf<Triple<Int, Int, Any>>()
        override fun init() = Unit
        override fun stop() = Unit
        override fun doAction(siid: Int, aiid: Int, vararg input: Any) = error("Unexpected action")
        override fun updateValue(siid: Int, piid: Int, value: Any) {
            writes.add(Triple(siid, piid, value))
        }
    }
}
