package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Mock
import miwu.annotation.Widgets
import miwu.mock.AirFlowMockClient
import miwu.support.MiwuDevice
import miwu.widget.FanController
import miwu.widget.SwitchBar
import miwu.widget.Text

@Device("air-fresh")
@Mock(AirFlowMockClient::class)
@DeviceServices("environment")
@Widgets(
    Text::class,
    SwitchBar::class,
    FanController::class,
)
class AirFresh : MiwuDevice()
