package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Mock
import miwu.annotation.Widgets
import miwu.mock.SensorMockClient
import miwu.support.MiwuDevice
import miwu.widget.SensorReading
import miwu.widget.Text

@Device("temperature-humidity-sensor")
@Mock(SensorMockClient::class)
@DeviceServices("environment")
@Widgets(Text::class, SensorReading::class)
class THSensor : MiwuDevice()
