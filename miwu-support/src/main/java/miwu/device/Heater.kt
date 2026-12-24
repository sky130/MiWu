package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.NumberValueController
import miwu.widget.SwitchBar

@Device("heater")
@DeviceServices
@Widgets(
    SwitchBar::class,
    NumberValueController::class,
)
class Heater : MiwuDevice()
