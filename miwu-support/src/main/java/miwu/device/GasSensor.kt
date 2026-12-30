package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Mock
import miwu.annotation.Widgets
import miwu.mock.SensorMockClient
import miwu.support.MiwuDevice
import miwu.widget.StatusText
import miwu.widget.Text

@Device("gas-sensor")
@Mock(SensorMockClient::class)
@DeviceServices
@Widgets(StatusText::class, Text::class)
class GasSensor : MiwuDevice()
