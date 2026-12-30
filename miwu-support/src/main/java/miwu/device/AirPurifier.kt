package miwu.device

import miwu.support.MiwuDevice
import miwu.annotation.*
import miwu.mock.AirFlowMockClient
import miwu.widget.*

@Device("air-purifier")
@Mock(AirFlowMockClient::class)
@DeviceServices("environment", "filter")
@Widgets(
    FilterLifeReading::class,
    FanController::class,
    Text::class,
    StatusText::class,
    SwitchButton::class,
    ModeButton::class
)
class AirPurifier : MiwuDevice()
