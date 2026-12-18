package miwu.device

import miwu.support.MiwuDevice
import miwu.annotation.*
import miwu.widget.*

@Device("light")
@DeviceServices("fan", "fan-control")
@Widgets(
    ColorTemperatureSeekbar::class,
    IntSeekbar::class,
    FanController::class,
    FanLevelController::class,
    SwitchBar::class
)
class Light : MiwuDevice()