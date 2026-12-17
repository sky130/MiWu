package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.*

@Widget
@Body
@Bind<Property>("air-conditioner", "on")
@Bind<Property>("air-purifier", "on")
class SwitchButton : SwitchControl() {
    override val icon get() = Icons.Power
}
