package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.ApplianceReading
import miwu.widget.HouseholdReading
import miwu.widget.VisionReading

@Device("mattress")
@Device("robot")
@DeviceServices
@Widgets(HouseholdReading::class)
class HouseholdMainService : MiwuDevice()

@Device("insect-killer")
@DeviceServices("insecticide")
@Widgets(HouseholdReading::class, ApplianceReading::class)
class InsectKiller : MiwuDevice()

@Device("roller-shutter")
@DeviceServices("ambient-light")
@Widgets(HouseholdReading::class)
class RollerShutter : MiwuDevice()

// DeviceServices 只接受标准 URN，厂商字段由 HouseholdReading 按实例规格筛选。
@Device("bedstand")
@Device("cup")
@Device("beauty-instrument")
@Device("rangefinder")
@Device("engraving-machine")
@Device("tracker")
@Device("timer")
@Widgets(HouseholdReading::class)
class HouseholdVendorReadings : MiwuDevice()

@Device("pet-toy")
@DeviceServices("ambient-light", "ai-detection")
@Widgets(HouseholdReading::class, VisionReading::class)
class PetToy : MiwuDevice()
