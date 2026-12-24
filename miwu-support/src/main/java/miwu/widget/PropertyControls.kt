package miwu.widget

import miwu.miot.model.spec.SpecAtt
import miwu.miot.model.spec.SpecProperty
import miwu.support.MiwuWidget

abstract class SwitchControl : MiwuWidget<Boolean>() {
    val canToggle get() = allowWrite && value != null

    internal override fun accepts(property: SpecProperty) =
        property.format == "bool" && "read" in property.access

    override fun onBoundValue(value: Any) {
        if (value is Boolean) publishValue(value)
    }

    fun toggle() {
        updateRelative { (it as? Boolean)?.not() }
    }
}

abstract class IntegerControl : MiwuWidget<Int>() {
    internal override fun accepts(property: SpecProperty) = property.isInteger()

    internal override fun bindRange(range: SpecAtt.Property.ValueRange) {
        field.setValueRange(range.min.toInt(), range.max.toInt(), range.step.toInt())
    }

    override fun onBoundValue(value: Any) {
        if (value is Number && value.toDouble() == value.toInt().toDouble()) publishValue(value.toInt())
    }
}

abstract class SeekbarControl : IntegerControl() {
    internal override fun accepts(property: SpecProperty) =
        super.accepts(property) && "read" in property.access && property.hasIntRange()

    fun alignedProgress(progress: Int): Int? =
        (field.boundProperty?.normalizeValue(progress) as? Number)?.toInt()

    fun setProgress(progress: Int) {
        if (!allowWrite || value == null) return
        val target = alignedProgress(progress) ?: return
        if (target != value) update(target)
    }
}

internal fun SpecProperty.isInteger() = when (format) {
    "uint8", "int8", "uint16", "int16", "int32", "uint32", "int64", "uint64" -> true
    else -> false
}

internal fun SpecProperty.hasIntRange(): Boolean {
    val range = parsedValueRange ?: return false
    return range.max.toDouble() - range.min.toDouble() in 1.0..Int.MAX_VALUE.toDouble() &&
        listOf(range.min, range.max, range.step).all { it.toDouble() == it.toInt().toDouble() }
}
