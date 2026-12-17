package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.*
import miwu.miot.model.spec.SpecProperty
import miwu.support.MiwuWidget

@Widget
@ControlPanel
@Bind<Property>("air-conditioner", "target-temperature")
@Bind<Property>("dehumidifier", "target-humidity")
class NumberValueController : MiwuWidget<Number>() {
    val canIncrease get() = nextValue(1) != null
    val canDecrease get() = nextValue(-1) != null

    internal override fun accepts(property: SpecProperty) = "read" in property.access && when {
        property.format == "float" -> property.parsedValueRange != null
        property.isInteger() -> property.hasIntRange()
        else -> false
    }

    override fun onBoundValue(value: Any) {
        if (value is Number && value.toDouble().isFinite()) publishValue(value)
    }

    fun increase() {
        nextValue(1)?.let { update(it) }
    }

    fun decrease() {
        nextValue(-1)?.let { update(it) }
    }

    private fun nextValue(direction: Int): Number? {
        if (!allowWrite) return null
        val current = value?.toDouble() ?: return null
        return offset(current, direction)?.takeUnless { it.toDouble() == current }
    }

    fun offset(current: Double, direction: Int): Number? {
        val step = valueStepOrNull?.toDouble() ?: return null
        return field.boundProperty?.normalizeValue(current + step * direction) as? Number
    }
}
