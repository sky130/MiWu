package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.ApplianceReading
import miwu.widget.MotorReading

// 同类设备还包括带落锁功能的门机，不能由 Open/Close 推断负载和位置方向。
@Device("motor-controller")
@DeviceServices
@Widgets(MotorReading::class, ApplianceReading::class)
class MotorController : MiwuDevice()
