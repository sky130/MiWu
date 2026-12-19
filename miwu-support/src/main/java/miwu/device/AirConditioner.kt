package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Mock
import miwu.annotation.Widgets
import miwu.mock.AirConditionerMockClient
import miwu.support.MiwuDevice
import miwu.widget.FanController
import miwu.widget.ModeButton
import miwu.widget.NumberValueController
import miwu.widget.SwitchButton

@Device("air-conditioner")
@Mock(AirConditionerMockClient::class)
@DeviceServices("fan-control")
@Widgets(
    SwitchButton::class,
    ModeButton::class,
    NumberValueController::class,
    FanController::class,
)
class AirConditioner : MiwuDevice()
