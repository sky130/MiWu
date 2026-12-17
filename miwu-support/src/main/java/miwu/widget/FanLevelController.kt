package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.Header
import miwu.miot.model.spec.SpecProperty

@Widget
@Header
@Bind<Property>("*", "*")
class FanLevelController : IntegerControl() {
    private val levels by lazy { valueList.map { it.value }.distinct().sorted() }
    val maxLevel get() = levels.lastOrNull() ?: valueRangeOrNull?.second
    val canIncrease get() = nextLevel(1) != null
    val canDecrease get() = nextLevel(-1) != null

    internal override fun accepts(property: SpecProperty) = super.accepts(property) &&
        "read" in property.access && (!property.valueList.isNullOrEmpty() || property.hasIntRange())

    fun increase() {
        updateRelative { nextLevel(1, (it as? Number)?.toInt()) }
    }

    fun decrease() {
        updateRelative { nextLevel(-1, (it as? Number)?.toInt()) }
    }

    private fun nextLevel(direction: Int, level: Int? = value): Int? {
        if (!allowWrite || level == null) return null
        if (levels.isNotEmpty()) {
            val index = levels.indexOf(level)
            return if (index < 0) null else levels.getOrNull(index + direction)
        }
        val (min, max) = valueRangeOrNull ?: return null
        val step = valueStepOrNull ?: return null
        val next = level.toLong() + step.toLong() * direction
        return next.takeIf { it in min.toLong()..max.toLong() }?.toInt()
    }
}
