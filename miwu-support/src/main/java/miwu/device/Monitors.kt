package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Mock
import miwu.annotation.Widgets
import miwu.layout.ChargerLayout
import miwu.mock.ChargerMockClient
import miwu.support.MiwuDevice
import miwu.widget.ApplianceReading
import miwu.widget.Text

@Device("lock")
@Device("safe-box")
@Device("door")
@DeviceServices("door", "battery", "motion-detection")
@Widgets(ApplianceReading::class)
class DoorMonitor : MiwuDevice()

@Device("mopping-machine")
@Device("video-doorbell")
@Device("laptop")
@Device("pressure-sensor")
@Device("alertor")
@Device("sphygmomanometer")
@Device("garbage-can")
@DeviceServices("battery")
@Widgets(ApplianceReading::class)
class BatteryAppliance : MiwuDevice()

@Device("weather-sensor")
@DeviceServices("rain-sensor", "battery")
@Widgets(ApplianceReading::class)
class WeatherSensor : MiwuDevice()

@Device("plant-monitor")
@Device("flowerpot")
@DeviceServices("plant-monitor")
@Widgets(ApplianceReading::class)
class PlantMonitor : MiwuDevice()

@Device("pet-feeder")
@Device("pet-drinking-fountain")
@Device("fish-tank")
@DeviceServices
@Widgets(ApplianceReading::class)
class PetMonitor : MiwuDevice()

@Device("cat-litter-box")
@DeviceServices("cat-toilet", "ble-battery")
@Widgets(ApplianceReading::class)
class LitterBox : MiwuDevice()

@Device("router")
@Device("repeater")
@DeviceServices
@Widgets(ApplianceReading::class)
class NetworkMonitor : MiwuDevice()

@Device("jump-rope")
@Device("stationary-bicycle")
@Device("treadmill")
@Device("walking-pad")
@DeviceServices
@Widgets(ApplianceReading::class)
class ExerciseMonitor : MiwuDevice()

@Device("electric-blanket")
@Device("germicidal-lamp")
@Device("electronic-valve")
@Device("charging-pile")
@Device("garbage-disposal")
@Device("towel-rack")
@Device("foot-bath")
@Device("table")
@Device("gateway")
@Device("pump")
@Device("doorbell")
@Device("printer")
@Device("moxibustion")
@Device("safety-seat")
@Device("chair")
@Device("bed")
@Device("sofa")
@Device("pillow")
@Device("toilet")
@Device("sleep-monitor")
@Device("massage")
@Device("phone-holder")
@DeviceServices
@Widgets(ApplianceReading::class)
class HomeMonitor : MiwuDevice()

// 只展示实际可读的电量和充电状态，不把蓝牙事件推断为当前值。
@Device("remote-control")
@DeviceServices("battery", "single-use-battery", "switch-sensor")
@Widgets(ApplianceReading::class)
class RemoteBattery : MiwuDevice()

@Device("massager")
@DeviceServices("battery", "ble-battery")
@Widgets(ApplianceReading::class)
class Massager : MiwuDevice()

@Device("electric-power")
@Mock(ChargerMockClient::class)
@Device("night-light")
@Device("oral-irrigator")
@Device("phone")
@Device("toothbrush")
@Device("watch")
@Device("shaver")
@Device("vibration-sensor")
@DeviceServices("battery", "charger")
@Widgets(ApplianceReading::class, ChargerLayout::class)
class BatteryMonitor : MiwuDevice()

@Device("bike")
@Device("shoes")
@DeviceServices("ble-battery")
@Widgets(ApplianceReading::class)
class BluetoothBatteryMonitor : MiwuDevice()

@Device("bracelet")
@DeviceServices("motion-data")
@Widgets(ApplianceReading::class)
class StepMonitor : MiwuDevice()

@Device("nas")
@DeviceServices("nas-memory-management")
@Widgets(ApplianceReading::class)
class StorageMonitor : MiwuDevice()

@Device("clock")
@DeviceServices("environment")
@Widgets(Text::class)
class DesktopClock : MiwuDevice()

@Device("watermon")
@DeviceServices("water-use-details", "environment")
@Widgets(ApplianceReading::class, Text::class)
class WaterMonitor : MiwuDevice()
