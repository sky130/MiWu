package miwu.widget

import miwu.miot.model.spec.SpecAtt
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
            "urn:miot-spec-v2:device:timer:0000A0BD:hoto-kt:1",
            "urn:miot-spec-v2:device:tracker:0000A039:913101-d1:1",
            "urn:miot-spec-v2:device:tracker:0000A039:miot-1:1",
            "urn:miot-spec-v2:device:tracker:0000A039:miot-a2:1",
            "urn:miot-spec-v2:device:tracker:0000A039:xiaoxun-v1:1",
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

    private fun spec(type: String, vararg services: SpecAtt.Service) =
        SpecAtt("test", services.toList(), type).apply { initVariable() }
}
