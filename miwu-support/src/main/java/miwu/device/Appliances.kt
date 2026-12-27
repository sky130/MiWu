package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Mock
import miwu.annotation.Widgets
import miwu.mock.FridgeMockClient
import miwu.mock.ProgramApplianceMockClient
import miwu.mock.WaterPurifierMockClient
import miwu.support.MiwuDevice
import miwu.widget.ApplianceReading
import miwu.widget.FanController
import miwu.widget.FilterLifeReading
import miwu.widget.PowerSwitchButton
import miwu.widget.SwitchBar

// 程序型家电只看进度，启动、预约等操作留在米家完成。
@Device("washer")
@Mock(ProgramApplianceMockClient::class)
@Device("dryer")
@Device("clothes-dryer")
@Device("dishwasher")
@Device("sterilizer")
@Device("fruit-vegetable-purifier")
@Device("air-fryer")
@Device("cooker")
@Device("induction-cooker")
@Device("pressure-cooker")
@Device("cooking-machine")
@Device("multifunction-cooking-pot")
@Device("microwave-oven")
@Device("oven")
@Device("electric-steamer")
@Device("juicer")
@Device("health-pot")
@Device("baby-bottle-warmer")
@DeviceServices
@Widgets(ApplianceReading::class)
class TimedAppliance : MiwuDevice()

@Device("kettle")
@Device("coffee-machine")
@Device("ice-maker")
@Device("water-dispenser")
@Device("water-heater")
@Device("water-softener")
@Device("water-faucet")
@Device("shower")
@Device("teabar")
@DeviceServices
@Widgets(ApplianceReading::class)
class WaterAppliance : MiwuDevice()

@Device("boiler")
@DeviceServices("water-heater")
@Widgets(ApplianceReading::class)
class Boiler : MiwuDevice()

@Device("water-purifier")
@Mock(WaterPurifierMockClient::class)
@DeviceServices("tds-sensor", "filter")
@Widgets(ApplianceReading::class, FilterLifeReading::class)
class WaterPurifier : MiwuDevice()

@Device("fridge")
@Mock(FridgeMockClient::class)
@DeviceServices("fridge-chamber")
@Widgets(ApplianceReading::class)
class Fridge : MiwuDevice()

@Device("integrated-stove")
@Device("smart-stove")
@DeviceServices("kitchen-stove")
@Widgets(ApplianceReading::class)
class Stove : MiwuDevice()

@Device("hood")
@DeviceServices("fan-control")
@Widgets(SwitchBar::class, FanController::class)
class Hood : MiwuDevice()

@Device("bath-heater")
@Device("mirror")
@DeviceServices("light", "ptc-bath-heater")
@Widgets(SwitchBar::class, ApplianceReading::class)
class IntegratedLight : MiwuDevice()

@Device("control-panel")
@DeviceServices("switch")
@Widgets(PowerSwitchButton::class)
class ControlPanel : MiwuDevice()

@Device("mosquito-dispeller")
@DeviceServices
@Widgets(SwitchBar::class)
class MosquitoDispeller : MiwuDevice()
