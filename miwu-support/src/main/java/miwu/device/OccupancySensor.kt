package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.SensorReading

@Device("occupancy-sensor")
@DeviceServices
@Widgets(SensorReading::class)
class OccupancySensor : MiwuDevice()
