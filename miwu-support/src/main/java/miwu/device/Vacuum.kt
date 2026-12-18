package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.StatusText
import miwu.widget.VacuumButton

@Device("vacuum")
@DeviceServices("battery")
@Widgets(
    VacuumButton::class,
    StatusText::class,
)
class Vacuum : MiwuDevice()
