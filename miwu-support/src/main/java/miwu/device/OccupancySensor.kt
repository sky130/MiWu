package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Mock
import miwu.annotation.Widgets
import miwu.mock.SensorMockClient
import miwu.support.MiwuDevice
import miwu.widget.SensorReading

@Device("occupancy-sensor")
@Mock(SensorMockClient::class)
@DeviceServices
@Widgets(SensorReading::class)
class OccupancySensor : MiwuDevice()
