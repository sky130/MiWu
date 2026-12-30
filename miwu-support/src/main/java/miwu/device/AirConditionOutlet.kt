package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.FanController
import miwu.widget.NumberValueController
import miwu.widget.SwitchButton

// 部分型号的 air-condition-outlet/on 是指示灯，空调电源由 air-conditioner/on 控制。
@Device("air-condition-outlet")
@DeviceServices("air-conditioner", "fan-control")
@Widgets(
    SwitchButton::class,
    NumberValueController::class,
    FanController::class,
)
class AirConditionOutlet : MiwuDevice()
