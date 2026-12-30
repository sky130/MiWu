package miwu.device

import miwu.annotation.Device
import miwu.annotation.Mock
import miwu.mock.HumidifierMockClient
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.FanController
import miwu.widget.ModeButton
import miwu.widget.NumberValueController
import miwu.widget.SwitchBar

@Device("humidifier")
@Mock(HumidifierMockClient::class)
@DeviceServices
@Widgets(
    SwitchBar::class,
    NumberValueController::class,
    FanController::class,
    ModeButton::class,
)
class Humidifier : MiwuDevice()
