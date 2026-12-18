package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.ApplianceReading
import miwu.widget.VisionReading

@Device("intercom")
@DeviceServices("ai-detection")
@Widgets(VisionReading::class)
class Intercom : MiwuDevice()

@Device("photography-video")
@DeviceServices
@Widgets(VisionReading::class)
class PhotographyVideo : MiwuDevice()

@Device("ir-remote-control")
@DeviceServices
@Widgets(VisionReading::class)
class IrRemoteControl : MiwuDevice()

@Device("dimmer")
@DeviceServices("indicator-light", "video-doorbell")
@Widgets(VisionReading::class, ApplianceReading::class)
class Dimmer : MiwuDevice()
