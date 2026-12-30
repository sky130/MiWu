package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.PowerSwitchButton

@Device("relay")
@DeviceServices("switch")
@Widgets(PowerSwitchButton::class)
class Relay : MiwuDevice()
