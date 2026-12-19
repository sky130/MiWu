package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.StatusText
import miwu.widget.Text

@Device("gas-sensor")
@DeviceServices
@Widgets(StatusText::class, Text::class)
class GasSensor : MiwuDevice()
