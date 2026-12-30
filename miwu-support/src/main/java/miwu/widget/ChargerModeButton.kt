package miwu.widget

import miwu.annotation.Widget
import miwu.annotation.widget.Body
import miwu.icon.Icons

@Widget
@Body
class ChargerModeButton : IntegerControl() {
    override val icon get() = Icons.Mode

    fun select() {
        if (allowWrite) defaultValueOrNull?.let(::update)
    }
}
