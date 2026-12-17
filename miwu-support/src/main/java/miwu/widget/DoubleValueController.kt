package miwu.widget

import miwu.annotation.Widget
import miwu.annotation.widget.ControlPanel

@Widget
@ControlPanel
class DoubleValueController : NumericControl<Double>() {
    override fun convert(value: Number) = value.toDouble()
}
