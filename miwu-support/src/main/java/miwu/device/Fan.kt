package miwu.device

import miwu.support.MiwuDevice
import miwu.annotation.*
import miwu.mock.AirFlowMockClient
import miwu.widget.*

@Device("fan")
@Mock(AirFlowMockClient::class)
@DeviceServices("fan-control", "battery")
@Widgets(
    FanController::class,
    ModeButton::class,
    SwitchButton::class,
    SwitchBar::class,
    ApplianceReading::class,
)
class Fan : MiwuDevice()
