package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.Header

@Widget
@Header
@Bind<Property>("fan", "fan-level")
@Bind<Property>("dehumidifier", "fan-level")
@ValueList(pointTo = FanLevelController::class)
class FanController : SeekbarControl()
