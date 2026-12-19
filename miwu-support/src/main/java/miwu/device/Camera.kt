package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.*

@Device("camera")
@DeviceServices("camera-control")
@Widgets(
    SwitchBar::class
)
class Camera : MiwuDevice()

