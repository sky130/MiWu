package miwu.device

import miwu.annotation.Device
import miwu.annotation.Mock
import miwu.mock.MagnetSensorMockClient
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.SensorReading

@Device("magnet-sensor")
@Mock(MagnetSensorMockClient::class)
@DeviceServices
@Widgets(SensorReading::class)
class MagnetSensor : MiwuDevice()
