package miwu.widget

import miwu.annotation.Widget
import miwu.miot.model.spec.SpecAtt.Property.Value
import miwu.support.MiwuWidget

@Widget
class MotorDirectionButton : MiwuWidget<Boolean>() {
    private var direction: Direction? = null
    private var command: Value? = null
    private var pause: Value? = null
    private var selected = false

    override val icon get() = when (direction) {
        Direction.Up -> Icons.PointUp
        Direction.Down -> Icons.PointDown
        Direction.Open, Direction.FlatOpen -> Icons.CurtainOpen
        Direction.Close -> Icons.CurtainClose
        null -> super.icon
    }

    val title: String
        get() = command?.descriptionTranslation?.takeIf { it.isNotBlank() }
            ?: direction?.command.orEmpty()

    private val currentCommand
        get() = when {
            !allowWrite || command == null -> null
            selected -> pause
            else -> command
        }
    internal override val isActiveControl get() = selected
    val canControl get() = currentCommand != null

    internal fun configure(direction: Direction) {
        this.direction = direction
        command = valueList.firstOrNull { it.description == direction.command }
        pause = valueList.firstOrNull { it.description == "Pause" }
        publishValue(selected)
    }

    internal fun updateStatus(status: String?) {
        val selected = direction?.matches(status) == true
        if (this.selected == selected) return
        this.selected = selected
        publishValue(selected)
    }

    override fun onBoundValue(value: Any) = Unit

    fun click() {
        currentCommand?.let { update(siid, piid, it.value) }
    }

    enum class Direction(internal val command: String, private vararg val movingStates: String) {
        Up("Up", "Rising", "Up"),
        Down("Down", "Down"),
        Open("Open", "Opening"),
        FlatOpen("Flat-Open"),
        Close("Close", "Closing");

        internal fun matches(status: String?) = status != null && status in movingStates
    }
}
