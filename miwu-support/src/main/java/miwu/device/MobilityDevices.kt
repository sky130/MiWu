package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.MicrophoneChannels
import miwu.widget.MobilityReading

@Device("car")
@DeviceServices("air-condition-outlet", "air-conditioner")
@Widgets(MobilityReading::class)
class Car : MiwuDevice()

@Device("carlight")
@DeviceServices("ambient-light")
@Widgets(MobilityReading::class)
class CarLight : MiwuDevice()

@Device("driving-recorder")
@DeviceServices("head-up-display")
@Widgets(MobilityReading::class)
class DrivingRecorder : MiwuDevice()

@Device("head-up-display")
@DeviceServices
@Widgets(MobilityReading::class)
class HeadUpDisplay : MiwuDevice()

@Device("rearview-mirror")
@DeviceServices
@Widgets(MobilityReading::class)
class RearviewMirror : MiwuDevice()

// s32 和 s33 的接收器状态是带 read 权限的厂商属性，组件校验完整属性 URN。
@Device("microphone")
@Widgets(MobilityReading::class, MicrophoneChannels::class)
class Microphone : MiwuDevice()
