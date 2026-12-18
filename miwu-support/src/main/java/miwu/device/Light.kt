package miwu.device

import miwu.support.MiwuDevice
import miwu.annotation.*
import miwu.mock.LightMockClient
import miwu.widget.*

@Device("light")
@Mock(LightMockClient::class)
@DeviceServices("fan", "fan-control")
@Widgets(
    ColorTemperatureSeekbar::class,
    IntSeekbar::class,
    FanController::class,
    FanLevelController::class,
    SwitchBar::class
)
class Light : MiwuDevice()