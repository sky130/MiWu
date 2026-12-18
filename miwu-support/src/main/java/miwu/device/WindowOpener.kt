package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.layout.WindowOpenerLayout
import miwu.support.MiwuDevice
import miwu.widget.MotorReading

@Device("window-opener")
@DeviceServices
@Widgets(MotorReading::class, WindowOpenerLayout::class)
class WindowOpener : MiwuDevice()
