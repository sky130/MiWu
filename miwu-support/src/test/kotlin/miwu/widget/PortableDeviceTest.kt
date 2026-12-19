package miwu.widget

import miwu.miot.model.spec.SpecAtt
import miwu.support.MiwuWidget
import miwu.support.api.WidgetObserver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortableDeviceTest {
    private val bodyWeight = SpecAtt.Property(
        access = listOf("read", "notify"), description = "Body Weight", format = "float", iid = 1,
        type = "urn:miot-spec-v2:property:body-weight:000000A2:yunmai-ms3001:1",
        valueRange = listOf(1, 200, 0.1),
    )

    @Test
    fun gestureOnlyReadsDetectionSwitch() {
        val switch = SpecAtt.Property(
            access = listOf("read", "write", "notify"), description = "Hand Gesture Detection Switch",
            format = "bool", iid = 1,
            type = "urn:miot-spec-v2:property:hand-gesture-detection-switch:000001AE:careco-o651:1:0000C840",
        )
        val gestureName = SpecAtt.Property(
            access = emptyList(), gattAccess = emptyList(), description = "Hand Gesture Name", format = "uint8", iid = 2,
            type = "urn:miot-spec-v2:property:hand-gesture-name:000001AF:careco-o651:1",
            valueList = listOf(SpecAtt.Property.Value("Yeah", 0), SpecAtt.Property.Value("Five", 1)),
        )
        val sensitivity = SpecAtt.Property(
            access = listOf("read", "write", "notify"), description = "Gesture Sensitivity", format = "uint8", iid = 3,
            type = "urn:miot-spec-v2:property:gesture-sensitivity:0000059F:careco-o651:2",
        )
        val gesture = service(2, "gesture:00007915:careco-o651:1:0000C840", switch, gestureName, sensitivity)
        val reading = load("gesture:0000A0E1:careco-o651:2:0000C840", gesture).single() as PortableReading

        assertEquals(setOf(2 to 1), reading.propertyKeys())
        assertFalse(reading.allowWrite)
        reading.dispatchProperty(2, 2, 1)
        assertNull(reading.currentText())
        assertEquals("已开启", reading.display(true))
        assertEquals("已关闭", reading.display(false))
        assertEquals("--", reading.display("unknown"))
    }

    @Test
    fun bodyWeightUsesCloudReadingWithoutAddingAUnit() {
        val reading = loadScale(bodyWeight).single() as PortableReading

        assertEquals(setOf(2 to 1), reading.propertyKeys())
        assertFalse(reading.allowWrite)
        assertEquals("", reading.valueUnit)
        assertNull(reading.currentText())
        assertEquals("72.5", reading.display(72.5))
        assertEquals("--", reading.display(Double.NaN))
        assertEquals("--", reading.display("72.5"))
    }

    @Test
    fun skipsGattOnlyNotifyOnlyAndNonNumericWeightProperties() {
        val variants = listOf(
            bodyWeight.copy(access = emptyList(), gattAccess = listOf("read", "notify")),
            bodyWeight.copy(access = listOf("notify")),
            bodyWeight.copy(format = "string"),
            bodyWeight.copy(valueList = listOf(SpecAtt.Property.Value("Unknown", 1))),
        )
        for (variant in variants) assertTrue(loadScale(variant).isEmpty())
    }

    @Test
    fun scooterAndOtherReuseBleBatteryAndKeepBatteryServiceScoped() {
        val samples = mapOf(
            "scooter:0000A077:ninebot-v1:1" to "ninebot-v1:1",
            "other:0000A098:doco-docov001:1" to "doco-docov001:1",
            "other:0000A098:guoshi-sem01:1" to "fengyu-beebird:1",
        )
        for ((deviceType, batteryVersion) in samples) {
            val bleBatteryLevel = SpecAtt.Property(
                access = listOf("read"), description = "BLE Battery Level", format = "uint8", iid = 1,
                type = "urn:miot-spec-v2:property:ble-battery-level:000000BD:$batteryVersion",
                unit = "percentage", valueRange = listOf(0, 100, 1),
            )
            val bleBattery = service(2, "ble-battery:0000787A:$batteryVersion", bleBatteryLevel)
            val unrelatedBattery = service(3, "battery:00007805:$batteryVersion", bleBatteryLevel.copy(
                type = "urn:miot-spec-v2:property:battery-level:00000014:$batteryVersion",
            ))
            val reading = load(deviceType, bleBattery, unrelatedBattery).single() as ApplianceReading
            assertEquals(setOf(2 to 1), reading.propertyKeys())
            assertFalse(reading.allowWrite)
            assertEquals("%", reading.valueUnit)
            assertEquals("48", reading.display(48))
            assertTrue(load(deviceType, bleBattery.copy(properties = listOf(
                bleBatteryLevel.copy(access = emptyList(), gattAccess = listOf("read")),
            ))).isEmpty())
        }
    }

    private fun loadScale(property: SpecAtt.Property) = load(
        "scale:0000A07D:yunmai-ms3001:1", service(2, "scale:0000786B:yunmai-ms3001:1", property),
    )

    private fun load(type: String, vararg services: SpecAtt.Service) = loadDeviceWidgets(
        SpecAtt("test", services.toList(), "urn:miot-spec-v2:device:$type").apply { initVariable() },
    )

    private fun service(id: Int, type: String, vararg properties: SpecAtt.Property) = SpecAtt.Service(
        description = type, iid = id, properties = properties.toList(), type = "urn:miot-spec-v2:service:$type",
    )

    private fun MiwuWidget<String>.display(value: Any): String? {
        dispatchProperty(siid, piid, value)
        return currentText()
    }

    private fun MiwuWidget<String>.currentText(): String? {
        var current: String? = null
        replayValue(object : WidgetObserver<String> {
            override fun onUpdateValue(value: String) {
                current = value
            }
        })
        return current
    }
}
