package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.SensorReading
import miwu.widget.Text

@Device("air-monitor")
@DeviceServices("environment")
@Widgets(Text::class, SensorReading::class)
class AirMonitor : MiwuDevice()
