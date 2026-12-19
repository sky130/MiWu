package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.ApplianceReading
import miwu.widget.PowerSwitchButton

@Device("card-switch")
@DeviceServices
@Widgets(ApplianceReading::class, PowerSwitchButton::class)
class CardSwitch : MiwuDevice()
