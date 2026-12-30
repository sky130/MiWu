package miwu.widget

import kotlin.math.abs
import kotlin.math.round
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
    override val isMultiAttribute = true

    internal override val isAvailable: Boolean
        get() {
            if (deviceType != "pet-toy") return true
            return miotSpecAtt.type == "urn:miot-spec-v2:device:pet-toy:0000A0B5:miot-888:1" &&
                siid == 2 && piid == 5 &&
                miotSpecAtt.services.singleOrNull { it.iid == siid }?.type ==
                    "urn:miot-spec-v2:service:ai-detection:000078C8:miot-888:1" &&
                this.field.boundProperty?.type == "urn:miot-spec-v2:property:pet-detection-switch:000001AD:miot-888:1"
        }

    internal override fun accepts(property: SpecProperty): Boolean {
        if ("read" !in property.access || property.source != null || !property.gattAccess.isNullOrEmpty()) {
            return false
        }
        val expectedType = STANDARD_PROPERTY_TYPES[property.name] ?: return false
        if (property.type != expectedType && !property.type.startsWith("$expectedType:")) return false
        return when (property.name) {
            "face-detection-switch", "pet-detection-switch", "hand-gesture-detection-switch",
            "human-detection", "move-detection", "babycry-detection-switch", "on" ->
                property.format == "bool" && property.valueList.isNullOrEmpty()

            "mode" -> property.format == "uint8" && property.unit == null &&
                !property.valueList.isNullOrEmpty()

            "flow" -> property.format == "uint8" && property.unit == null &&
                !property.valueList.isNullOrEmpty()

            "brightness", "saturability" -> property.format == "uint8" &&
                property.unit == "percentage" && property.valueList.isNullOrEmpty() &&
                property.parsedValueRange != null

            "color" -> property.format == "uint32" && property.unit == "rgb" &&
                property.valueList.isNullOrEmpty() && property.parsedValueRange != null

            "color-temperature" -> property.format == "uint32" && property.unit == "kelvin" &&
                property.valueList.isNullOrEmpty() && property.parsedValueRange != null

            else -> false
        }
    }

    val label: String
        get() {
            if (deviceType == "pet-toy") return "宠物检测"
            val service = serviceDescriptionTranslation.ifBlank { serviceDescription }
            val property = descriptionTranslation.ifBlank { description }
            return if (service.isBlank()) property else "$service · $property"
        }

    override fun onBoundValue(value: Any) {
        val property = field.boundProperty
        val text = when {
            property?.format == "bool" -> (value as? Boolean)?.let { if (it) "已开启" else "已关闭" }
            property == null -> null
            valueList.isNotEmpty() -> {
                val number = value as? Number
                number?.takeIf { isValidNumber(property, it) }?.let { raw ->
                    valueList.singleOrNull { it.value.toDouble() == raw.toDouble() }
                        ?.let { it.descriptionTranslation.ifBlank { it.description } }
                }
            }

            else -> (value as? Number)?.takeIf { isValidNumber(property, it) }?.let {
                it.toString().removeSuffix(".0")
            }
        }
        publishValue(text?.takeIf(String::isNotBlank) ?: "--")
    }

    private fun isValidNumber(property: SpecProperty, value: Number): Boolean {
        val number = value.toDouble()
        if (!number.isFinite() || property.isInteger() && number % 1.0 != 0.0) return false
        val range = property.parsedValueRange ?: return true
        val min = range.min.toDouble()
        val max = range.max.toDouble()
        val step = range.step.toDouble()
        val position = (number - min) / step
        return number in min..max && abs(position - round(position)) < RANGE_TOLERANCE
    }

    private companion object {
        const val RANGE_TOLERANCE = 1e-9
        val STANDARD_PROPERTY_TYPES = mapOf(
            "face-detection-switch" to "urn:miot-spec-v2:property:face-detection-switch:000001AC",
            "pet-detection-switch" to "urn:miot-spec-v2:property:pet-detection-switch:000001AD",
            "hand-gesture-detection-switch" to "urn:miot-spec-v2:property:hand-gesture-detection-switch:000001AE",
            "human-detection" to "urn:miot-spec-v2:property:human-detection:000001B0",
            "move-detection" to "urn:miot-spec-v2:property:move-detection:000001B1",
            "babycry-detection-switch" to "urn:miot-spec-v2:property:babycry-detection-switch:000001B2",
            "on" to "urn:miot-spec-v2:property:on:00000006",
            "mode" to "urn:miot-spec-v2:property:mode:00000008",
            "brightness" to "urn:miot-spec-v2:property:brightness:0000000D",
            "color" to "urn:miot-spec-v2:property:color:0000000E",
            "color-temperature" to "urn:miot-spec-v2:property:color-temperature:0000000F",
            "flow" to "urn:miot-spec-v2:property:flow:00000010",
            "saturability" to "urn:miot-spec-v2:property:saturability:00000011",
        )
    }
}
