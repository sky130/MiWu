package miwu.widget

import miwu.miot.model.spec.SpecAtt
import miwu.miot.model.spec.SpecProperty
import miwu.support.MiwuWidget
import miwu.support.api.WidgetObserver
import miwu.support.generated.widget.PropertyRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MobilityDeviceTest {
    private val on = property(1, "on:00000006", "bool").copy(access = readWrite)
    private val status = property(2, "status:00000007", "uint8").copy(
        valueList = listOf("Idle", "Busy", "Delay").mapIndexed { index, label ->
            SpecAtt.Property.Value(label, index + 1)
        },
    )
    private val fault = property(3, "fault:00000009", "uint8").copy(
        valueList = listOf(SpecAtt.Property.Value("No Faults", 0)),
    )
    private val driving = property(4, "driving-status:000000B9", "bool")
    private val position = listOf(
        property(5, "longitude:000000BA", "float"),
        property(6, "latitude:000000BB", "float"),
        property(7, "current-address:000000BC", "string"),
    )
    private val brightness = property(3, "brightness:0000000D", "uint8").copy(
        access = readWrite, unit = "percentage", valueRange = listOf(1, 100, 1),
    )

    @Test
    fun carOnlyReadsAirConditioningStatusAndFault() {
        val conditioner = load(
            "car:0000A074:z9527-qcfh:1",
            service(5, "air-conditioner:0000780F:z9527-qcfh:1", on, fault, status.copy(iid = 5),
                property(4, "target-temperature:00000021", "float").copy(access = readWrite)),
            service(4, "ai-detection:000078C8:z9527-qcfh:1", property(21, "people-number:00000380", "uint8")),
        )
        assertReadOnly(conditioner, 5 to 3, 5 to 5)
        assertEquals("No Faults", conditioner.reading("fault").display(0L))
        assertEquals("--", conditioner.reading("fault").display(9))
        val operatingState = conditioner.reading("status")
        operatingState.valueList[1].descriptionTranslation = "运行中"
        assertEquals("运行中", operatingState.display(2))
        assertEquals("--", operatingState.display(2.5))

        val outlet = load(
            "car:0000A074:z9527-chui2:2",
            service(3, "air-condition-outlet:000078A3:z9527-chui2:1", on, status, fault.copy(iid = 5),
                property(3, "mode:00000008", "uint8").copy(access = readWrite)),
        )
        assertReadOnly(outlet, 3 to 2, 3 to 5)
        assertEquals("Delay", outlet.reading("status").display(3))
        assertTrue(load("car:0000A074:z9527-mdd8:1", service(1, "device-information:00007801")).isEmpty())
    }

    @Test
    fun carlightReadsBrightnessWithoutAddingDeprecatedSwitchOrEffects() {
        val lamp = service(2, "ambient-light:0000789D:xiaomi-cars1:1", on, brightness,
            property(4, "color:0000000E", "uint32").copy(access = readWrite),
            property(5, "parking-lights:0000034C", "bool").copy(access = readWrite),
        ).copy(actions = listOf(SpecAtt.Action("Toggle", 1, emptyList(), emptyList(), "urn:miot-spec-v2:action:toggle:0000280C")))
        val widgets = load("carlight:0000A0D2:xiaomi-cars1:3", lamp)
        assertReadOnly(widgets, 2 to 3)
        val reading = widgets.reading("brightness")
        assertEquals("%", reading.valueUnit)
        assertEquals("80", reading.display(80))
        assertEquals("--", reading.display(101))
    }

    @Test
    fun recorderAndDisplaysNeverSubscribeToLocation() {
        val recorder = load(
            "driving-recorder:0000A076:midr-x200s:1",
            service(2, "head-up-display:00007887:midr-x200s:1", on, status.copy(valueList = status.valueList!!.take(2)),
                fault, driving, *position.toTypedArray()),
        )
        assertReadOnly(recorder, 2 to 2, 2 to 3, 2 to 4)
        assertEquals("Idle", recorder.reading("status").display(1))
        assertEquals("--", recorder.reading("status").display(3))

        val display = load(
            "head-up-display:0000A09F:ileja-ccms:1",
            service(2, "head-up-display:00007887:ileja-ccms:1", driving, position[0], position[1]),
        )
        assertReadOnly(display, 2 to 4)
        val mirror = load(
            "rearview-mirror:0000A079:midr-m5:1",
            service(2, "rearview-mirror:00007879:midr-m5:1", driving.copy(iid = 1),
                *position.mapIndexed { index, item -> item.copy(iid = index + 2) }.toTypedArray()),
        )
        assertReadOnly(mirror, 2 to 1)
        for (item in listOf(recorder, display, mirror).map { it.reading("driving-status") }) {
            assertEquals("行驶中", item.display(true))
            assertEquals("未行驶", item.display(false))
            assertEquals("--", item.display("malformed"))
        }
    }

    @Test
    fun checksReadAccessFormatsAndStandardNamespace() {
        val urn = "carlight:0000A0D2:xiaomi-cars1:3"
        val light = service(2, "ambient-light:0000789D:xiaomi-cars1:1", brightness)
        for (bad in listOf(
            brightness.copy(access = listOf("notify"), gattAccess = listOf("read")),
            brightness.copy(format = "string"),
            brightness.copy(unit = null),
            brightness.copy(type = brightness.type.replace("miot-spec-v2", "xiaomi-spec")),
        )) {
            assertTrue(load(urn, light.copy(properties = listOf(bad))).isEmpty())
        }
        assertTrue(load(urn, light.copy(type = light.type.replace("miot-spec-v2", "xiaomi-spec"))).isEmpty())
        assertTrue(load("head-up-display:0000A09F:ileja-ccm:1",
            service(2, "head-up-display:00007887:ileja-ccm:1", driving.copy(format = "uint8"))).isEmpty())
    }

    @Test
    fun s32UsesScopedChannelReadingsAndPreservesTheSharedBatteryBinding() {
        val states = microphoneStatus("yuemee-spec", "yuemee-s32", readNotify)
        val battery = microphoneBattery("yuemee-spec", "yuemee-s32", readNotify)
        val widgets = load("microphone:0000A0C0:yuemee-s32:1", states, battery)
        assertEquals(ApplianceReading::class, PropertyRegistry.registry["battery" to "battery-level"])
        assertReadOnly(widgets, 2 to 1, 2 to 2, 3 to 1)
        assertEquals("Connect", widgets.reading("dongle-state").display(1))

        val channels = widgets.filterIsInstance<MicrophoneChannels>().single()
        assertReadOnly(channels.children.values.toList(), 2 to 2, 3 to 1)
        val state = checkNotNull(channels.childAs<MobilityReading>("state"))
        assertEquals("1 未连接\n2 已连接", state.display("0,1"))
        assertEquals("1 --\n2 已连接", state.display("2,1"))
        assertEquals("--", state.display("unknown"))
        val level = checkNotNull(channels.childAs<MobilityReading>("battery"))
        assertEquals("1 100%\n2 0%", level.display("100,0"))
        assertEquals("1 70%\n2 --", level.display("70,101"))
        assertEquals("--", level.display(""))
    }

    @Test
    fun s33OnlyUsesReceiverStateAndNeverReadsTheGattFields() {
        val widgets = load("microphone:0000A0C0:xiaomi-s33:1",
            microphoneStatus("xiaomi-spec", "xiaomi-s33", emptyList()),
            microphoneBattery("xiaomi-spec", "xiaomi-s33", emptyList()),
        )
        assertReadOnly(widgets, 2 to 1)
        assertEquals("Unconnect", widgets.reading("dongle-state").display(0))
        assertTrue(widgets.none { it is MicrophoneChannels })
    }

    private fun assertReadOnly(widgets: List<MiwuWidget<*>>, vararg keys: Pair<Int, Int>) {
        assertEquals(keys.toList(), widgets.flatMap { it.propertyKeys() })
        for (widget in widgets) {
            assertFalse(widget.allowWrite)
            assertTrue(widget.aiid < 0)
        }
    }

    private fun List<MiwuWidget<*>>.reading(name: String) =
        filterIsInstance<MobilityReading>().single { it.propertyName == name }

    private fun MobilityReading.display(raw: Any): String? {
        dispatchProperty(siid, piid, raw)
        var text: String? = null
        replayValue(object : WidgetObserver<String> {
            override fun onUpdateValue(value: String) { text = value }
        })
        return text
    }

    private fun load(type: String, vararg services: SpecAtt.Service) = loadDeviceWidgets(
        SpecAtt(type, services.toList(), "urn:miot-spec-v2:device:$type").apply { initVariable() },
    )

    private fun service(iid: Int, type: String, vararg properties: SpecProperty) = SpecAtt.Service(
        description = type, iid = iid, properties = properties.toList(), type = "urn:miot-spec-v2:service:$type",
    )

    private fun property(iid: Int, type: String, format: String) = SpecProperty(
        access = readNotify, description = type.substringBefore(':'), format = format, iid = iid,
        type = "urn:miot-spec-v2:property:$type",
    )

    private fun microphoneStatus(namespace: String, model: String, channelAccess: List<String>) = SpecAtt.Service(
        description = "devic-status", iid = 2, type = "urn:$namespace:service:devic-status:00007801:$model:1",
        properties = listOf(
            SpecProperty(readWrite, "dongle-state", "uint8", iid = 1,
                type = "urn:$namespace:property:dongle-state:00000001:$model:1", valueList = listOf(
                    SpecAtt.Property.Value("Unconnect", 0), SpecAtt.Property.Value("Connect", 1),
                ),
            ),
            SpecProperty(channelAccess, "mi-state", "string", iid = 2,
                type = "urn:$namespace:property:mi-state:00000002:$model:1", gattAccess = readNotify),
        ),
    )

    private fun microphoneBattery(namespace: String, model: String, access: List<String>) = SpecAtt.Service(
        description = "battery", iid = 3, type = "urn:$namespace:service:battery:00007802:$model:1",
        properties = listOf(SpecProperty(access, "battery-level", "string", iid = 1,
            type = "urn:$namespace:property:battery-level:00000001:$model:1", gattAccess = readNotify)),
    )

    private companion object {
        val readNotify = listOf("read", "notify")
        val readWrite = listOf("read", "write", "notify")
    }
}
