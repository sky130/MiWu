package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.*

@Widget
@Body
@Bind<Property>("air-conditioner", "mode")
@Bind<Property>("air-purifier", "mode")
@Bind<Property>("dehumidifier", "mode")
@ValueList
class ModeButton : IntegerControl() {
    override val icon get() = Icons.mapTo(description)

    fun select() {
        if (allowWrite) defaultValueOrNull?.let { update(it) }
    }
}
