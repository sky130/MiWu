package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.SensorReading

@Device("motion-sensor")
@DeviceServices("customized-service-for-ble")
@Widgets(SensorReading::class)
class MotionSensor : MiwuDevice()
