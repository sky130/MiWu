package miwu.widget

import miwu.layout.ChargerLayout
import miwu.miot.model.spec.SpecAtt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargerDeviceTest {
    @Test
    fun ap01LoadsOneIndependentChargerCardWithFourPorts() {
        val layout = loadDeviceWidgets(ap01Spec()).single() as ChargerLayout

        assertEquals(
            setOf("mode", "portOne", "portTwo", "portThree", "portFour", "power"),
            layout.children.keys,
        )
        assertEquals(setOf(2 to 1, 2 to 2, 2 to 5, 2 to 8, 2 to 10, 2 to 16), layout.propertyKeys())
        assertTrue(layout.childAs<ChargerModeButton>("mode")!!.allowWrite)
        assertEquals("C1", (layout.childAs<SwitchBar>("portOne"))!!.title)
        assertEquals("A", (layout.childAs<SwitchBar>("portFour"))!!.title)
        assertEquals("W", layout.childAs<Text>("power")!!.valueUnit)
    }

    @Test
    fun gattOnlyFittingAndOtherElectricPowerModelsDoNotLoadTheAp01Card() {
        val fitting = ap01Spec().copy(
            type = "urn:miot-spec-v2:device:fitting:0000A0D1:njcuk-ad1204:1",
            services = listOf(
                service(
                    type = "urn:njcuk-spec:service:charger:00007801:njcuk-ad1204:1",
                    properties = listOf(property("scene-mode", 1, "uint8", read = false, source = 3)),
                ),
            ),
        ).apply { initVariable() }
        assertTrue(loadDeviceWidgets(fitting).isEmpty())

        val otherElectricPower = ap01Spec().copy(
            type = "urn:miot-spec-v2:device:electric-power:0000A0BA:njcuk-a11:1:0000C823",
        ).apply { initVariable() }
        assertTrue(loadDeviceWidgets(otherElectricPower).isEmpty())
    }

    private fun ap01Spec() = SpecAtt(
        description = "酷态科 AP01",
        type = "urn:miot-spec-v2:device:electric-power:0000A0BA:njcuk-ap01:1",
        services = listOf(
            service(
                type = "urn:njcuk-spec:service:charger:00007802:njcuk-ap01:1",
                properties = listOf(
                    property("scene-mode", 1, "uint8", writable = true, values = listOf("AI", "Single")),
                    property("port-one-switch", 2, "bool", writable = true),
                    property("port-one-s-switch", 3, "bool", writable = true),
                    property("port-one-info", 4, "uint32"),
                    property("port-two-switch", 5, "bool", writable = true),
                    property("port-two-s-switch", 6, "bool", writable = true),
                    property("port-two-info", 7, "uint32"),
                    property("port-three-switch", 8, "bool", writable = true),
                    property("port-three-info", 9, "uint32"),
                    property("port-four-switch", 10, "bool", writable = true),
                    property("port-four-info", 11, "uint32"),
                    property("total-power", 16, "uint8", unit = "watt", range = listOf(0, 255, 1)),
                ),
            ),
        ),
    ).apply { initVariable() }

    private fun service(type: String, properties: List<SpecAtt.Property>) = SpecAtt.Service(
        description = type,
        iid = 2,
        properties = properties,
        type = type,
    )

    private fun property(
        name: String,
        iid: Int,
        format: String,
        writable: Boolean = false,
        read: Boolean = true,
        values: List<String> = emptyList(),
        range: List<Any>? = null,
        unit: String? = null,
        source: Int? = null,
    ) = SpecAtt.Property(
        access = buildList {
            if (read) add("read")
            if (writable) add("write")
        },
        description = name,
        format = format,
        iid = iid,
        source = source,
        type = "urn:njcuk-spec:property:$name:${iid.toString(16).padStart(8, '0')}:njcuk-ap01:1",
        unit = unit,
        valueList = values.mapIndexed { value, description -> SpecAtt.Property.Value(description, value + 1) }
            .takeIf { it.isNotEmpty() },
        valueRange = range,
    )
}
