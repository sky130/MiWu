package miwu.device

import miwu.annotation.Device
import miwu.annotation.Mock
import miwu.mock.SwitchMockClient
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.PowerSwitchButton

@Device("switch")
@Mock(SwitchMockClient::class)
@DeviceServices
@Widgets(PowerSwitchButton::class)
class Switch : MiwuDevice()
