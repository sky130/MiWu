package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.*
import miwu.miot.model.spec.SpecProperty

@Widget
@Body
@Bind<Property>("air-conditioner", "mode")
@Bind<Property>("air-purifier", "mode")
@Bind<Property>("dehumidifier", "mode")
@Bind<Property>("humidifier", "mode")
@Bind<Property>("fan", "mode")
@ValueList
class ModeButton : IntegerControl() {
    override val icon get() = if (manualFanMode) Icons.Mode else Icons.mapTo(description)
    private val manualFanMode get() = serviceName == "air-purifier" && description == "None"
    override val descriptionTranslation by lazy {
        val label = super.descriptionTranslation
        if (manualFanMode && label in setOf("无", "挡位", "档位")) translateHelper.translate("Manual") else label
    }

    internal override fun accepts(property: SpecProperty) =
        super.accepts(property) && "read" in property.access

    fun select() {
        if (allowWrite) defaultValueOrNull?.let { update(it) }
    }
}
