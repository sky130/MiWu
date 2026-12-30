package miwu.widget

import miwu.annotation.Bind
import miwu.annotation.LayoutBindingKind
import miwu.annotation.LayoutChild
import miwu.annotation.Property
import miwu.annotation.Widget
import miwu.annotation.widget.Header
import miwu.miot.model.spec.SpecProperty
import miwu.support.MiwuLayout
import miwu.support.MiwuWidget
import miwu.support.unit.ValueUnit

@Widget
@Header
@Bind<Property>("air-condition-outlet", "status")
@Bind<Property>("air-condition-outlet", "fault")
@Bind<Property>("air-conditioner", "status")
@Bind<Property>("air-conditioner", "fault")
@Bind<Property>("ambient-light", "brightness")
@Bind<Property>("head-up-display", "status")
@Bind<Property>("head-up-display", "fault")
@Bind<Property>("head-up-display", "driving-status")
@Bind<Property>("rearview-mirror", "driving-status")
@Bind<Property>("devic-status", "dongle-state")
class MobilityReading : MiwuWidget<String>() {
    override val allowWrite get() = false

    internal override fun accepts(property: SpecProperty): Boolean {
        if ("read" !in property.access) return false
        return when (property.name) {
            "status" -> property.hasType("status:00000007") && property.hasEnum()
            "fault" -> property.hasType("fault:00000009") && property.hasEnum()
            "driving-status" -> property.hasType("driving-status:000000B9") && property.format == "bool"
            "brightness" -> property.hasType("brightness:0000000D") && property.isInteger() &&
                property.unit == ValueUnit.Percentage && property.valueList.isNullOrEmpty()
            "dongle-state" -> property.type in RECEIVER_STATES && property.hasEnum()
            "mi-state" -> property.isS32States()
            "battery-level" -> property.type == S32_BATTERY && property.format == "string"
            else -> false
        }
    }

    internal override val isAvailable: Boolean
        get() = if (deviceType == "microphone") propertyName == "dongle-state" else propertyName != "dongle-state"

    val label: String
        get() = when (propertyName) {
            "dongle-state" -> "接收器连接状态"
            "mi-state" -> "麦克风连接状态"
            "battery-level" -> "麦克风电量"
            else -> {
                val name = descriptionTranslation.ifBlank { description }
                if (deviceType == "car") "${serviceDescriptionTranslation.ifBlank { serviceDescription }} · $name"
                else name
            }
        }

    override fun onBoundValue(value: Any) {
        val text = when (propertyName) {
            "driving-status" -> when (value) {
                true -> "行驶中"
                false -> "未行驶"
                else -> null
            }
            "brightness" -> (value as? Number)?.toDouble()?.takeIf { it in 0.0..100.0 && it % 1 == 0.0 }
                ?.toInt()?.toString()
            "mi-state" -> channels(value) { state ->
                when (state) {
                    "0" -> "未连接"
                    "1" -> "已连接"
                    else -> null
                }
            }
            "battery-level" -> channels(value) { level ->
                level.toIntOrNull()?.takeIf { it in 0..100 }?.let { "$it%" }
            }
            else -> (value as? Number)?.toDouble()?.let { number ->
                valueList.singleOrNull { it.value.toDouble() == number }
                    ?.let { it.descriptionTranslation.ifBlank { it.description } }
            }
        }
        publishValue(text?.takeIf(String::isNotBlank) ?: "--")
    }

    private fun channels(value: Any, labelFor: (String) -> String?): String? {
        val labels = (value as? String)?.split(',')?.map { labelFor(it.trim()) } ?: return null
        if (labels.all { it == null }) return null
        return if (labels.size == 1) labels.single() else labels.mapIndexed { index, label ->
            "${index + 1} ${label ?: "--"}"
        }.joinToString("\n")
    }

    private fun SpecProperty.hasType(suffix: String): Boolean {
        val urn = "urn:miot-spec-v2:property:$suffix"
        return type == urn || type.startsWith("$urn:")
    }

    private fun SpecProperty.hasEnum() = isInteger() && !valueList.isNullOrEmpty()
}

// 已有 battery/battery-level 键对应数值电量。s32 的分路电量字符串只作为布局子项绑定。
@Widget
@Header
@Bind<Property>("devic-status", "mi-state")
@LayoutChild("state", MobilityReading::class, "devic-status", "mi-state", LayoutBindingKind.PROPERTY)
@LayoutChild("battery", MobilityReading::class, "battery", "battery-level", LayoutBindingKind.PROPERTY)
class MicrophoneChannels : MiwuLayout<Unit>() {
    override val allowRead get() = false
    override val allowWrite get() = false

    internal override fun accepts(property: SpecProperty) = "read" in property.access && property.isS32States()

    internal override val isAvailable: Boolean
        get() = miotSpecAtt.type == "urn:miot-spec-v2:device:microphone:0000A0C0:yuemee-s32:1"
}

private val RECEIVER_STATES = setOf(
    "urn:yuemee-spec:property:dongle-state:00000001:yuemee-s32:1",
    "urn:xiaomi-spec:property:dongle-state:00000001:xiaomi-s33:1",
)
private const val S32_BATTERY = "urn:yuemee-spec:property:battery-level:00000001:yuemee-s32:1"

private fun SpecProperty.isS32States() =
    type == "urn:yuemee-spec:property:mi-state:00000002:yuemee-s32:1" && format == "string"
