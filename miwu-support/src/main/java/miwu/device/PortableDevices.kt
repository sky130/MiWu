package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.ApplianceReading
import miwu.widget.PortableReading

@Device("gesture")
@DeviceServices
@Widgets(PortableReading::class)
class GestureSensor : MiwuDevice()

@Device("scale")
@DeviceServices
@Widgets(PortableReading::class)
class BodyScale : MiwuDevice()

@Device("scooter")
@Device("other")
@DeviceServices("ble-battery")
@Widgets(ApplianceReading::class)
class PortableBatteryDevice : MiwuDevice()
