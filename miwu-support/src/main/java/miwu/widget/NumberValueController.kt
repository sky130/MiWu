package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.*
import miwu.miot.model.spec.SpecAtt
import miwu.miot.model.spec.SpecProperty
import miwu.support.MiwuWidget

@Widget
@ControlPanel
@Bind<Property>("air-conditioner", "target-temperature")
@Bind<Property>("dehumidifier", "target-humidity")
@Bind<Property>("humidifier", "target-humidity")
@Bind<Property>("heater", "target-temperature")
@Bind<Property>("thermostat", "target-temperature")
class NumberValueController : NumericControl<Number>() {
    override fun convert(value: Number) = value
}

abstract class NumericControl<T : Number> : MiwuWidget<T>() {
    protected abstract fun convert(value: Number): T

    /** 仅缩短与规格属性匹配的标准目标名称，保留厂商定制的文案。 */
    val controlLabel by lazy {
        val name = propertyName.removePrefix("target-")
        if (name == propertyName || descriptionTranslation != translateHelper.translate(propertyName)) {
            return@lazy descriptionTranslation
        }
        translateHelper.translate(name).takeUnless { it == name || it.isBlank() } ?: descriptionTranslation
    }

    internal override fun bindRange(range: SpecAtt.Property.ValueRange) {
        field.setValueRange(convert(range.min), convert(range.max), convert(range.step))
    }

    val canIncrease get() = nextValue(1) != null
    val canDecrease get() = nextValue(-1) != null

    internal override fun accepts(property: SpecProperty) = "read" in property.access && when {
        property.format == "float" -> property.parsedValueRange != null
        property.isInteger() -> property.hasIntRange()
        else -> false
    }

    override fun onBoundValue(value: Any) {
        if (value is Number && value.toDouble().isFinite()) publishValue(convert(value))
    }

    fun increase() = updateRelative { nextValue(1, it as? Number) }

    fun decrease() = updateRelative { nextValue(-1, it as? Number) }

    private fun nextValue(direction: Int, from: Number? = value): T? {
        if (!allowWrite) return null
        val current = from?.toDouble() ?: return null
        return offset(current, direction)?.takeUnless { it.toDouble() == current }?.let(::convert)
    }

    fun offset(current: Double, direction: Int): Number? {
        val step = valueStepOrNull?.toDouble() ?: return null
        return field.boundProperty?.normalizeValue(current + step * direction) as? Number
    }
}
