package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.Header

@Widget
@Header
@Bind<Property>("fan", "fan-level")
@Bind<Property>("fan", "speed-level")
@Bind<Property>("air-purifier", "fan-level")
@Bind<Property>("dehumidifier", "fan-level")
@Bind<Property>("humidifier", "fan-level")
@Bind<Property>("thermostat", "fan-level")
@Bind<Property>("air-fresh", "fan-level")
@Bind<Property>("fan-control", "fan-level")
@Bind<Property>("ceiling-fan", "fan-level")
@ValueList(pointTo = FanLevelController::class)
class FanController : SeekbarControl()
