package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.*

@Widget
@ControlPanel
@Bind<Property>("light", "brightness")
class IntSeekbar : SeekbarControl() {
    override val icon get() = Icons.mapTo(propertyName)
}
