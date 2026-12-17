package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.Header
import miwu.support.MiwuWidget

@Widget
@Header
@Bind<Property>("*", "*")
class FanLevelController : MiwuWidget<Int>() {
    private val levels by lazy { valueList.map { it.value }.distinct().sorted() }
    private var current: Int? = null

    val maxLevel get() = levels.lastOrNull() ?: this.field.valueRange?.second
    val canIncrease get() = nextLevel(1) != null
    val canDecrease get() = nextLevel(-1) != null

    override fun onBoundValue(value: Any) {
        val level = (value as? Number)?.toInt() ?: return
        current = level
        publishValue(level)
    }

    fun increase() {
        nextLevel(1)?.let { update(it) }
    }

    fun decrease() {
        nextLevel(-1)?.let { update(it) }
    }

    private fun nextLevel(direction: Int): Int? {
        if (!allowWrite) return null
        val level = current ?: return null
        if (levels.isNotEmpty()) {
            val index = levels.indexOf(level)
            return if (index < 0) null else levels.getOrNull(index + direction)
        }
        val (min, max) = field.valueRange ?: return null
        val step = field.valueStep?.takeIf { it > 0 } ?: return null
        val next = level.toLong() + step.toLong() * direction
        return next.takeIf { it in min.toLong()..max.toLong() }?.toInt()
    }
}
