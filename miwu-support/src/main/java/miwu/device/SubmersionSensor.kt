package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.ApplianceReading
import miwu.widget.SensorReading

@Device("submersion-sensor")
@DeviceServices("rain-sensor")
@Widgets(SensorReading::class, ApplianceReading::class)
class SubmersionSensor : MiwuDevice()
