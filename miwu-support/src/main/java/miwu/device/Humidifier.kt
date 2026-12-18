package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.FanController
import miwu.widget.NumberValueController
import miwu.widget.SwitchBar

@Device("humidifier")
@DeviceServices
@Widgets(
    SwitchBar::class,
    NumberValueController::class,
    FanController::class,
)
class Humidifier : MiwuDevice()
