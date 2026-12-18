package miwu.device

import miwu.support.MiwuDevice
import miwu.annotation.*
import miwu.mock.AirConditionerMockClient
import miwu.support.mock.DefaultMockMiotDeviceClient
import miwu.widget.*

@Device("air-conditioner")
@Mock(AirConditionerMockClient::class)
@Widgets(
    SwitchButton::class,
    ModeButton::class,
    NumberValueController::class
)
class AirConditioner : MiwuDevice()