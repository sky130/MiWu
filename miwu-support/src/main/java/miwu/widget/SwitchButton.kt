package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.*

@Widget
@Body
@Bind<Property>("air-conditioner", "on")
@Bind<Property>("air-purifier", "on")
open class SwitchButton : SwitchControl() {
    override val icon get() = Icons.Power
    open val title get() = descriptionTranslation
}
