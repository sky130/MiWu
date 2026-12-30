package miwu.layout

import miwu.annotation.Bind
import miwu.annotation.LayoutBindingKind.PROPERTY
import miwu.annotation.LayoutChild
import miwu.annotation.Property
import miwu.annotation.Widget
import miwu.annotation.widget.ControlPanel
import miwu.miot.model.spec.SpecAtt.Property.Value
import miwu.miot.model.spec.SpecProperty
import miwu.widget.MotorDirectionButton
import miwu.widget.MotorDirectionButton.Direction
import miwu.widget.isMotorStatus

@Widget
@ControlPanel
@Bind<Property>("window-opener", "motor-control")
@LayoutChild("open", MotorDirectionButton::class, "window-opener", "motor-control", PROPERTY)
@LayoutChild("close", MotorDirectionButton::class, "window-opener", "motor-control", PROPERTY)
class WindowOpenerLayout : MotorControlLayout() {
    private var hangingOpen: Value? = null
    private var pauseCommand: Value? = null

    val hangingOpenTitle get() = hangingOpen?.let { it.descriptionTranslation.ifBlank { it.description } }
    val pauseTitle get() = pauseCommand?.let { it.descriptionTranslation.ifBlank { it.description } }

    internal override fun accepts(property: SpecProperty): Boolean {
        if ("write" !in property.access || property.format != "uint8" || property.valueRange != null) return false
        val commands = property.valueList ?: return false
        val names = commands.map { it.description }.toSet()
        if (commands.any { it.value !in 0..255 } || names.size != commands.size) return false
        if (commands.distinctBy { it.value }.size != commands.size) return false
        if ("Pause" !in names || "Close" !in names) return false
        return if ("Open" in names) {
            "Flat-Open" !in names && "Hanging-Open" !in names
        } else {
            "Flat-Open" in names && "Hanging-Open" in names
        }
    }

    override fun init() {
        if (child("open") == null || child("close") == null) return
        val status = getService(serviceName)?.properties?.singleOrNull { it.isMotorStatus() }

        // 双开型没有通用 Open，也可能完全没有运动状态，暂停必须能独立发送。
        hangingOpen = valueList.singleOrNull { it.description == "Hanging-Open" }
        pauseCommand = valueList.singleOrNull { it.description == "Pause" }
        val open = if (hangingOpen == null) Direction.Open else Direction.FlatOpen
        initControls(status, "open" to open, "close" to Direction.Close)
    }

    fun openHanging() {
        if (allowWrite) hangingOpen?.let { update(it.value) }
    }

    fun pause() {
        if (allowWrite) pauseCommand?.let { update(it.value) }
    }
}
