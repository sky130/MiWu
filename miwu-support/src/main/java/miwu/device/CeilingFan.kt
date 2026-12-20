package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.FanController
import miwu.widget.SwitchBar

@Device("ceiling-fan")
@DeviceServices
@Widgets(
    SwitchBar::class,
    FanController::class,
)
class CeilingFan : MiwuDevice()
