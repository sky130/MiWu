package miwu.widget

import miwu.annotation.Bind
import miwu.annotation.Property
import miwu.annotation.Widget
import miwu.annotation.widget.Header
import miwu.miot.model.spec.SpecProperty
import miwu.support.MiwuWidget
import miwu.support.unit.ValueUnit

internal fun SpecProperty.isMotorStatus() = type.startsWith("urn:miot-spec-v2:property:status:") &&
    "read" in access && isInteger() && !valueList.isNullOrEmpty()

@Widget
@Header
@Bind<Property>("curtain", "current-position")
@Bind<Property>("window-opener", "status")
@Bind<Property>("window-opener", "current-position")
@Bind<Property>("motor-controller", "status")
@Bind<Property>("motor-controller", "current-position")
class MotorReading : MiwuWidget<String>() {
    override val allowWrite get() = false

    internal override fun accepts(property: SpecProperty): Boolean = when (property.name) {
        "status" -> property.isMotorStatus()
        "current-position" -> "read" in property.access && property.unit == ValueUnit.Percentage &&
            property.isInteger() && property.hasIntRange() && property.valueList.isNullOrEmpty() &&
            property.parsedValueRange?.let { it.min.toInt() == 0 && it.max.toInt() == 100 } == true
        else -> false
    }

    override fun onBoundValue(value: Any) {
        val number = (value as? Number)?.takeIf { it.toDouble() == it.toInt().toDouble() }?.toInt()
        val text = when (propertyName) {
            "status" -> valueList.singleOrNull { it.value == number }?.let {
                it.descriptionTranslation.ifBlank { it.description }
            }
            // 有的电机 100% 表示闭合，只展示设备上报的位置。
            else -> number?.takeIf { it in 0..100 }?.toString()
        }
        publishValue(text?.takeIf { it.isNotBlank() } ?: "--")
    }
}
