package miwu.layout

import miwu.annotation.Bind
import miwu.annotation.LayoutBindingKind
import miwu.annotation.LayoutChild
import miwu.annotation.Property
import miwu.annotation.Widget
import miwu.annotation.widget.ControlPanel
import miwu.miot.model.spec.SpecProperty
import miwu.support.MiwuLayout
import miwu.widget.ChargerModeButton
import miwu.widget.SwitchBar
import miwu.widget.Text

@Widget
@ControlPanel
@Bind<Property>("charger", "scene-mode")
@LayoutChild("mode", ChargerModeButton::class, "charger", "scene-mode", LayoutBindingKind.PROPERTY)
@LayoutChild("portOne", SwitchBar::class, "charger", "port-one-switch", LayoutBindingKind.PROPERTY)
@LayoutChild("portTwo", SwitchBar::class, "charger", "port-two-switch", LayoutBindingKind.PROPERTY)
@LayoutChild("portThree", SwitchBar::class, "charger", "port-three-switch", LayoutBindingKind.PROPERTY)
@LayoutChild("portFour", SwitchBar::class, "charger", "port-four-switch", LayoutBindingKind.PROPERTY)
@LayoutChild("power", Text::class, "charger", "total-power", LayoutBindingKind.PROPERTY)
class ChargerLayout : MiwuLayout<Unit>() {
    override val allowRead get() = false
    override val allowWrite get() = false

    internal override fun accepts(property: SpecProperty): Boolean =
        property.name == "scene-mode" &&
            property.type == SCENE_MODE_TYPE &&
            property.format == "uint8" &&
            "read" in property.access &&
            !property.valueList.isNullOrEmpty()

    internal override val isAvailable: Boolean
        get() = miotSpecAtt.type in AP01_TYPES &&
            getService("charger")?.type == CHARGER_SERVICE

    companion object {
        const val CHARGER_SERVICE = "urn:njcuk-spec:service:charger:00007802:njcuk-ap01:1"
        const val SCENE_MODE_TYPE = "urn:njcuk-spec:property:scene-mode:00000001:njcuk-ap01:1"
        val AP01_TYPES = setOf(
            "urn:miot-spec-v2:device:electric-power:0000A0BA:njcuk-ap01:1",
            "urn:miot-spec-v2:device:electric-power:0000A0BA:njcuk-ap01:2",
            "urn:miot-spec-v2:device:electric-power:0000A0BA:njcuk-ap01:3",
        )
    }
}
