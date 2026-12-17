package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.*

@Widget
@HeaderPanel
@Bind<Property>("light", "on")
@Bind<Property>("fan", "on")
@Bind<Property>("camera", "on")
@Bind<Property>("dehumidifier", "on")
class SwitchBar : SwitchControl() {
    override val icon get() = Icons.Power
}
