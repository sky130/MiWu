package miwu.widget

import miwu.annotation.Bind
import miwu.annotation.Property
import miwu.annotation.Widget
import miwu.annotation.widget.Header
import miwu.miot.model.spec.SpecProperty
import miwu.support.MiwuWidget

@Widget
@Header
@Bind<Property>("ai-detection", "face-detection-switch")
@Bind<Property>("ai-detection", "pet-detection-switch")
@Bind<Property>("ai-detection", "hand-gesture-detection-switch")
@Bind<Property>("ai-detection", "human-detection")
@Bind<Property>("ai-detection", "move-detection")
@Bind<Property>("ai-detection", "babycry-detection-switch")
@Bind<Property>("indicator-light", "on")
@Bind<Property>("indicator-light", "mode")
@Bind<Property>("indicator-light", "brightness")
@Bind<Property>("indicator-light", "color")
@Bind<Property>("indicator-light", "color-temperature")
@Bind<Property>("indicator-light", "flow")
@Bind<Property>("indicator-light", "saturability")
class VisionReading : MiwuWidget<String>() {
    override val allowWrite get() = false

    internal override fun accepts(property: SpecProperty): Boolean {
        if (!property.type.startsWith(PROPERTY_PREFIX) || "read" !in property.access) return false
        return property.format == "bool" || property.isInteger() || property.format == "float"
    }

    val label: String
        get() {
            val service = serviceDescriptionTranslation.ifBlank { serviceDescription }
            val property = descriptionTranslation.ifBlank { description }
            return if (service.isBlank()) property else "$service · $property"
        }

    override fun onBoundValue(value: Any) {
        val property = field.boundProperty
        val text = when (property?.format) {
            "bool" -> (value as? Boolean)?.let { if (it) "已开启" else "已关闭" }
            "float" -> value.numberText()
            else -> {
                val number = value as? Number ?: return publishValue("--")
                if (!number.toDouble().isFinite() || number.toDouble() % 1.0 != 0.0) {
                    null
                } else {
                    valueList.singleOrNull { it.value.toDouble() == number.toDouble() }
                        ?.let { it.descriptionTranslation.ifBlank { it.description } }
                        ?: number.toString().removeSuffix(".0")
                }
            }
        }
        publishValue(text?.takeIf(String::isNotBlank) ?: "--")
    }

    private fun Any.numberText(): String? {
        val number = this as? Number ?: return null
        val value = number.toDouble()
        return value.takeIf(Double::isFinite)?.toString()?.removeSuffix(".0")
    }

    private companion object {
        const val PROPERTY_PREFIX = "urn:miot-spec-v2:property:"
    }
}
