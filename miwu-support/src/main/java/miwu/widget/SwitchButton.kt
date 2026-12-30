package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.*
import miwu.miot.model.spec.SpecProperty

@Widget
@Body
@Bind<Property>("air-conditioner", "on")
@Bind<Property>("air-purifier", "on")
@Bind<Property>("fan", "horizontal-swing")
@Bind<Property>("vacuum-cleaner", "auto-dust-arrest")
open class SwitchButton : SwitchControl() {
    override val icon get() = when (propertyName) {
        "horizontal-swing" -> Icons.Swing
        "auto-dust-arrest" -> Icons.Auto
        else -> Icons.Power
    }

    internal override fun accepts(property: SpecProperty): Boolean {
        if (!super.accepts(property)) return false
        if (property.name != "auto-dust-arrest") return true
        val type = "urn:miot-spec-v2:property:auto-dust-arrest:000002CB"
        return (property.type == type || property.type.startsWith("$type:")) &&
            "write" in property.access && property.source == null && property.gattAccess.isNullOrEmpty()
    }

    open val title get() = descriptionTranslation
}
