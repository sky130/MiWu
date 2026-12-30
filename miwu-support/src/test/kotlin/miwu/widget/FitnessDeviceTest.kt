package miwu.widget

import miwu.miot.model.spec.SpecAtt
import miwu.support.MiwuWidget
import miwu.support.api.WidgetObserver
import miwu.support.generated.device.DeviceRegistry
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FitnessDeviceTest {
    @Test
    fun releasedTypesWithoutStandardReadingsRemainUnregistered() {
        val unregistered = listOf(
            "urn:miot-spec-v2:device:ab-wheel:0000A0D8:xiaomi-jfl001:1",
            "urn:miot-spec-v2:device:dumbbell:0000A0DA:xiaomi-yl001:1",
            "urn:miot-spec-v2:device:dumbbell:0000A0DA:xiaomi-yl002:1",
            "urn:miot-spec-v2:device:kitchen-scale:0000A052:rrui-517:1",
            "urn:miot-spec-v2:device:kitchen-scale:0000A052:rrui-517b:1",
            "urn:miot-spec-v2:device:kitchen-scale:0000A052:yoda-cy80:1",
            "urn:miot-spec-v2:device:kitchen-scale:0000A052:yoda-e2:1",
            "urn:miot-spec-v2:device:kitchen-scale:0000A052:yoda-x3:1",
            "urn:miot-spec-v2:device:suitcase:0000A072:runmi-v1:1",
            "urn:miot-spec-v2:device:uwb:0000A0B3:miot-1:1",
            "urn:miot-spec-v2:device:breast-pump:0000A0CB:youha-s1:1",
        )

        for (urn in unregistered) {
            val deviceType = urn.substringAfter(":device:").substringBefore(':')
            assertNull("unexpected registration for $urn", DeviceRegistry.registry[deviceType])
            assertTrue(loadDeviceWidgets(spec(urn)).isEmpty())
        }
    }

    @Test
    fun trackerBatteryReadingLoadsOnlyForTheVerifiedVendorProfile() {
        val battery = SpecAtt.Property(
            access = listOf("read", "notify"),
            description = "Battery",
            format = "uint8",
            unit = "percentage",
            valueRange = listOf(0, 100, 1),
            iid = 7,
            type = "urn:913101-spec:property:battery:00000007:913101-d1:1",
        )
        val service = SpecAtt.Service(
            description = "custom",
            iid = 2,
            properties = listOf(battery),
            type = "urn:913101-spec:service:custom:00007801:913101-d1:1",
        )
        val reading = loadDeviceWidgets(
            spec("urn:miot-spec-v2:device:tracker:0000A039:913101-d1:1", service),
        ).single() as HouseholdReading

        assertEquals(setOf(2 to 7), reading.propertyKeys())
        assertEquals("电量", reading.label)
        assertEquals("%", reading.valueUnit)
        assertFalse(reading.allowWrite)
        assertEquals("72", reading.display(72))
        assertEquals("--", reading.display(101))
        for (model in listOf("miot-1", "miot-a2", "xiaoxun-v1")) {
            assertTrue(loadDeviceWidgets(spec("urn:miot-spec-v2:device:tracker:0000A039:$model:1", service)).isEmpty())
        }
    }

    @Test
    fun timerVolumeReadingLoadsAsReadOnlyVendorProfile() {
        val volume = SpecAtt.Property(
            access = listOf("read", "notify", "write"),
            description = "Volume Control",
            format = "uint8",
            valueRange = listOf(0, 2, 1),
            iid = 1,
            type = "urn:hoto-spec:property:volume-control:00000001:hoto-kt:1",
        )
        val service = SpecAtt.Service(
            description = "custom",
            iid = 6,
            properties = listOf(volume),
            type = "urn:hoto-spec:service:custom:00007801:hoto-kt:1",
        )
        val reading = loadDeviceWidgets(
            spec("urn:miot-spec-v2:device:timer:0000A0BD:hoto-kt:1", service),
        ).single() as HouseholdReading

        assertEquals(setOf(6 to 1), reading.propertyKeys())
        assertFalse(reading.allowWrite)
        assertEquals("音量档位", reading.label)
        assertEquals("2", reading.display(2))
        assertEquals("--", reading.display(3))
        val timer = "urn:miot-spec-v2:device:timer:0000A0BD:hoto-kt:1"
        for (variant in listOf(
            volume.copy(access = listOf("notify"), gattAccess = listOf("read")),
            volume.copy(iid = 2),
            volume.copy(format = "uint16"),
            volume.copy(valueRange = listOf(0, 10, 1)),
            volume.copy(type = volume.type.replace("hoto-spec", "other-spec")),
        )) {
            assertTrue(loadDeviceWidgets(spec(timer, service.copy(properties = listOf(variant)))).isEmpty())
        }
        assertTrue(loadDeviceWidgets(spec(timer, service.copy(iid = 7))).isEmpty())
    }

    @Test
    fun petToyOnlyReportsTheSwitchForEachVerifiedModel() {
        val lamp = SpecAtt.Property(
            description = "Switch Status", iid = 1, format = "bool", access = listOf("read", "write", "notify"),
            type = "urn:miot-spec-v2:property:on:00000006:miot-ff:1",
        )
        val detection = lamp.copy(iid = 5, type = "urn:miot-spec-v2:property:pet-detection-switch:000001AD:miot-888:1")
        val ambient = SpecAtt.Service(
            description = "Ambient Light", iid = 2, properties = listOf(lamp),
            type = "urn:miot-spec-v2:service:ambient-light:0000789D:miot-ff:1",
        )
        val ai = ambient.copy(
            type = "urn:miot-spec-v2:service:ai-detection:000078C8:miot-888:1",
            properties = listOf(detection, detection.copy(
                iid = 6, type = "urn:miot-spec-v2:property:human-detection:000001B0:miot-888:1",
            )),
        )
        val ff = "urn:miot-spec-v2:device:pet-toy:0000A0B5:miot-ff:1"
        val model888 = "urn:miot-spec-v2:device:pet-toy:0000A0B5:miot-888:1"
        val light = loadDeviceWidgets(spec(ff, ambient)).single() as HouseholdReading
        val pet = loadDeviceWidgets(spec(model888, ai)).single() as VisionReading
        assertEquals("氛围灯", light.label)
        assertEquals("宠物检测", pet.label)
        assertEquals(setOf(2 to 1), light.propertyKeys())
        assertEquals(setOf(2 to 5), pet.propertyKeys())
        assertFalse(light.allowWrite)
        assertFalse(pet.allowWrite)
        assertEquals("已开启", light.display(true))
        assertEquals("已关闭", pet.display(false))
        assertTrue(loadDeviceWidgets(spec(ff, ai)).isEmpty())
        assertTrue(loadDeviceWidgets(spec(model888, ambient)).isEmpty())
        assertTrue(loadDeviceWidgets(spec(model888, ai.copy(iid = 3))).isEmpty())
        assertTrue(loadDeviceWidgets(spec(ff, ambient.copy(properties = listOf(lamp.copy(access = listOf("notify")))))).isEmpty())
    }

    @Test
    fun gattOnlyKitchenScaleReadingIsIgnoredByProductionLoader() {
        val cookingWeight = SpecAtt.Property(
            access = emptyList(),
            description = "Cooking Weight",
            format = "string",
            gattAccess = listOf("read", "write", "notify"),
            iid = 1,
            type = "urn:miot-spec-v2:property:cooking-weight:00000287:yoda-cy80:1",
        )
        val kitchenScale = SpecAtt.Service(
            description = "Kitchen Scale",
            iid = 3,
            properties = listOf(cookingWeight),
            type = "urn:miot-spec-v2:service:kitchen-scale:000078F1:yoda-cy80:1",
        )

        assertTrue(
            loadDeviceWidgets(
                spec("urn:miot-spec-v2:device:kitchen-scale:0000A052:yoda-cy80:1", kitchenScale),
            ).isEmpty(),
        )
    }

    @Test
    fun vendorReadTrackerStateIsIgnoredByProductionLoader() {
        val rideStatus = SpecAtt.Property(
            access = listOf("read", "notify"),
            description = "Ride Status",
            format = "bool",
            iid = 5,
            type = "urn:913101-spec:property:ride-status:00000005:913101-d1:1",
        )
        val custom = SpecAtt.Service(
            description = "custom",
            iid = 2,
            properties = listOf(rideStatus),
            type = "urn:913101-spec:service:custom:00007801:913101-d1:1",
        )

        assertTrue(
            loadDeviceWidgets(
                spec("urn:miot-spec-v2:device:tracker:0000A039:913101-d1:1", custom),
            ).isEmpty(),
        )
    }

    @Test
    fun beautyInstrumentKeepsItsExistingRegistrationWithoutLoadingVendorReadings() {
        assertNotNull(DeviceRegistry.registry["beauty-instrument"])

        val power = SpecAtt.Property(
            access = listOf("read", "notify"),
            description = "On",
            format = "bool",
            iid = 1,
            type = "urn:qdmyk-spec:property:on:00000001:qdmyk-mry01:1",
        )
        val service = SpecAtt.Service(
            description = "myk-mry",
            iid = 2,
            properties = listOf(power),
            type = "urn:qdmyk-spec:service:myk-mry:00007801:qdmyk-mry01:1",
        )

        val widgets = loadDeviceWidgets(
            spec("urn:miot-spec-v2:device:beauty-instrument:0000A0B0:qdmyk-mry01:1", service),
        )
        assertEquals(1, widgets.size)
        assertFalse(widgets.single().allowWrite)
    }

    private fun MiwuWidget<String>.display(value: Any): String? {
        dispatchProperty(siid, piid, value)
        var current: String? = null
        replayValue(object : WidgetObserver<String> {
            override fun onUpdateValue(value: String) { current = value }
        })
        return current
    }

    private fun spec(type: String, vararg services: SpecAtt.Service) =
        SpecAtt("test", services.toList(), type).apply { initVariable() }
}
