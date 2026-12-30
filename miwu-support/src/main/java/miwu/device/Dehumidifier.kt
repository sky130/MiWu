package miwu.device

import miwu.annotation.Device
import miwu.annotation.Mock
import miwu.mock.DehumidifierMockClient
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.FanController
import miwu.widget.FanLevelController
import miwu.widget.ModeButton
import miwu.widget.NumberValueController
import miwu.widget.SwitchBar
import miwu.widget.Text

@Device("dehumidifier")
@Mock(DehumidifierMockClient::class)
@DeviceServices("environment")
@Widgets(
    Text::class,
    ModeButton::class,
    NumberValueController::class,
    FanController::class,
    SwitchBar::class,
)
class Dehumidifier : MiwuDevice()