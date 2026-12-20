package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.ControlPanel
import miwu.miot.model.spec.SpecProperty

@Widget
@ControlPanel(order = 1)
@Bind<Property>("*", "*")
class FanLevelController : IntegerControl() {
    override val isMultiAttribute = true

    // 部分风扇在同一服务中同时提供四档和无级调速，只保留可读写的精细调节。
    internal override val isAvailable: Boolean
        get() {
            if (serviceName != "fan") return true
            val properties = getService(serviceName)?.properties.orEmpty()
            val speed = properties.singleOrNull { it.isContinuousSpeed() }
            if (speed != null) return piid == speed.iid
            return propertyName == "fan-level" && !description.equals(STEPLESS_FAN_LEVEL, true)
        }

    private fun SpecProperty.isContinuousSpeed(): Boolean {
        val key = when (name) {
            "speed-level" -> "speed-level:00000023"
            "fan-level" -> if (description.equals(STEPLESS_FAN_LEVEL, true)) "fan-level:00000016" else return false
            else -> return false
        }
        val urn = "urn:miot-spec-v2:property:$key"
        if (type != urn && !type.startsWith("$urn:")) return false
        if ("write" !in access || !accepts(this) || !valueList.isNullOrEmpty()) return false
        val range = parsedValueRange ?: return false
        return range.step.toDouble() <= range.max.toDouble() - range.min.toDouble()
    }

    val options by lazy { valueList.distinctBy { it.value } }
    private val levels by lazy { options.map { it.value }.sorted() }
    val automatic by lazy {
        options.firstOrNull {
            it.description.trim().lowercase() in automaticNames ||
                it.descriptionTranslation.trim().lowercase() in automaticNames
        }?.value
    }
    private val manual by lazy { levels.filterNot { it == automatic } }
    // 滑块只使用手动档位的序号。协议值可以跳号，0 也可能是第一档。
    val lastManualIndex: Int
        get() = if (levels.isNotEmpty()) manual.lastIndex else (valueRange.second - valueRange.first) / valueStep

    fun manualIndex(level: Int): Int? {
        if (levels.isNotEmpty()) return manual.indexOf(level).takeIf { it >= 0 }
        val (min, max) = valueRange
        if (level !in min..max || (level - min) % valueStep != 0) return null
        return (level - min) / valueStep
    }

    fun manualLevel(index: Int): Int? {
        if (index !in 0..lastManualIndex) return null
        return if (levels.isNotEmpty()) manual[index] else valueRange.first + index * valueStep
    }

    val maxLevel get() = levels.lastOrNull() ?: valueRangeOrNull?.second
    val canIncrease get() = nextLevel(1) != null
    val canDecrease get() = nextLevel(-1) != null

    internal override fun accepts(property: SpecProperty) = super.accepts(property) &&
        "read" in property.access && (!property.valueList.isNullOrEmpty() || property.hasIntRange())

    fun select(level: Int) {
        if (level != automatic && manualIndex(level) == null) return
        // 连续点选时与排队中的目标比较，允许在预览刷新前切回原档位。
        updateRelative { current -> level.takeUnless { it == (current as? Number)?.toInt() } }
    }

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

    private companion object {
        const val STEPLESS_FAN_LEVEL = "Stepless Fan Level"
        val automaticNames = setOf("auto", "automatic", "ai", "smart", "自动", "自动档", "自动挡")
    }
}
