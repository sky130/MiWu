package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.SwitchBar

@Device("diffuser")
@DeviceServices
@Widgets(SwitchBar::class)
class Diffuser : MiwuDevice()
