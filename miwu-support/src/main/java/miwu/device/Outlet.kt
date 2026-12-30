package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.PowerSwitchButton
import miwu.widget.Text

@Device("outlet")
@DeviceServices("switch", "power-consumption")
@Widgets(
    PowerSwitchButton::class,
    Text::class
)
class Outlet : MiwuDevice()
