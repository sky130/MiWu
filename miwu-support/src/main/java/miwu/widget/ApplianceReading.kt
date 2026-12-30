package miwu.widget

import miwu.annotation.Bind
import miwu.annotation.Property
import miwu.annotation.Widget
import miwu.annotation.widget.Header
import miwu.miot.model.spec.SpecProperty
import miwu.miot.model.spec.SpecService
import miwu.support.MiwuWidget

/** 只读的状态、进度与测量值。服务范围由每组设备的 DeviceServices 决定。 */
@Widget
@Header
@Bind<Property>("washer", "status")
@Bind<Property>("washer", "left-time")
@Bind<Property>("dryer", "status")
@Bind<Property>("dryer", "left-time")
@Bind<Property>("clothes-dryer", "on")
@Bind<Property>("clothes-dryer", "left-time")
@Bind<Property>("dishwasher", "status")
@Bind<Property>("dishwasher", "left-time")
@Bind<Property>("sterilizer", "status")
@Bind<Property>("sterilizer", "left-time")
@Bind<Property>("fruit-vegetable-purifier", "status")
@Bind<Property>("fruit-vegetable-purifier", "left-time")
@Bind<Property>("air-fryer", "status")
@Bind<Property>("air-fryer", "left-time")
@Bind<Property>("cooker", "status")
@Bind<Property>("cooker", "left-time")
@Bind<Property>("induction-cooker", "status")
@Bind<Property>("induction-cooker", "left-time")
@Bind<Property>("pressure-cooker", "status")
@Bind<Property>("pressure-cooker", "left-time")
@Bind<Property>("cooking-machine", "status")
@Bind<Property>("cooking-machine", "left-time")
@Bind<Property>("multifunction-cooking-pot", "status")
@Bind<Property>("multifunction-cooking-pot", "left-time")
@Bind<Property>("microwave-oven", "status")
@Bind<Property>("microwave-oven", "left-time")
@Bind<Property>("oven", "status")
@Bind<Property>("oven", "left-time")
@Bind<Property>("electric-steamer", "status")
@Bind<Property>("electric-steamer", "left-time")
@Bind<Property>("juicer", "status")
@Bind<Property>("juicer", "left-time")
@Bind<Property>("health-pot", "status")
@Bind<Property>("health-pot", "left-time")
@Bind<Property>("baby-bottle-warmer", "status")
@Bind<Property>("baby-bottle-warmer", "temperature")
@Bind<Property>("kettle", "status")
@Bind<Property>("kettle", "temperature")
@Bind<Property>("coffee-machine", "status")
@Bind<Property>("coffee-machine", "temperature")
@Bind<Property>("ice-maker", "status")
@Bind<Property>("water-dispenser", "status")
@Bind<Property>("water-dispenser", "temperature")
@Bind<Property>("water-heater", "status")
@Bind<Property>("water-heater", "temperature")
@Bind<Property>("water-purifier", "status")
@Bind<Property>("tds-sensor", "tds-out")
@Bind<Property>("water-softener", "status")
@Bind<Property>("water-faucet", "temperature")
@Bind<Property>("shower", "water-temperature")
@Bind<Property>("teabar", "status")
@Bind<Property>("teabar", "temperature")
@Bind<Property>("boiler", "status")
@Bind<Property>("fridge-chamber", "temperature")
@Bind<Property>("fridge-chamber", "target-temperature")
@Bind<Property>("kitchen-stove", "status")
@Bind<Property>("smart-stove", "status")
@Bind<Property>("door", "door-state")
@Bind<Property>("battery", "battery-level")
@Bind<Property>("battery", "charging-state")
@Bind<Property>("vacuum-cleaner", "status")
@Bind<Property>("mopping-machine", "status")
@Bind<Property>("video-doorbell", "status")
@Bind<Property>("laptop", "status")
@Bind<Property>("pressure-sensor", "pressure-present-state")
@Bind<Property>("garbage-can", "status")
@Bind<Property>("rain-sensor", "rain-status")
@Bind<Property>("plant-monitor", "temperature")
@Bind<Property>("plant-monitor", "relative-humidity")
@Bind<Property>("plant-monitor", "illumination")
@Bind<Property>("plant-monitor", "soil-ec")
@Bind<Property>("pet-feeder", "pet-food-left-level")
@Bind<Property>("pet-drinking-fountain", "status")
@Bind<Property>("pet-drinking-fountain", "water-shortage-status")
@Bind<Property>("cat-toilet", "status")
@Bind<Property>("fish-tank", "temperature")
@Bind<Property>("router", "connected-device-number")
@Bind<Property>("repeater", "connected-device-number")
@Bind<Property>("treadmill", "working-time")
@Bind<Property>("treadmill", "current-step-count")
@Bind<Property>("walking-pad", "working-time")
@Bind<Property>("walking-pad", "current-step-count")
@Bind<Property>("electric-blanket", "on")
@Bind<Property>("germicidal-lamp", "on")
@Bind<Property>("electronic-valve", "valve-switch")
@Bind<Property>("charging-pile", "status")
@Bind<Property>("garbage-disposal", "on")
@Bind<Property>("towel-rack", "temperature")
@Bind<Property>("foot-bath", "temperature")
@Bind<Property>("foot-bath", "left-time")
@Bind<Property>("table", "status")
@Bind<Property>("chair", "status")
@Bind<Property>("bed", "mode")
@Bind<Property>("sofa", "mode")
@Bind<Property>("pillow", "status")
@Bind<Property>("toilet", "mode")
@Bind<Property>("sleep-monitor", "sleep-state")
@Bind<Property>("massage", "status")
@Bind<Property>("phone-holder", "status")
@Bind<Property>("alertor", "status")
@Bind<Property>("sphygmomanometer", "status")
@Bind<Property>("jump-rope", "jump-count")
@Bind<Property>("jump-rope", "exercise-time")
@Bind<Property>("stationary-bicycle", "workout-status")
@Bind<Property>("stationary-bicycle", "exercise-time")
@Bind<Property>("gateway", "on")
@Bind<Property>("pump", "on")
@Bind<Property>("doorbell", "volume")
@Bind<Property>("printer", "status")
@Bind<Property>("moxibustion", "temperature")
@Bind<Property>("moxibustion", "left-time")
@Bind<Property>("safety-seat", "ride-status")
@Bind<Property>("ble-battery", "ble-battery-level")
@Bind<Property>("motion-data", "current-step-count")
@Bind<Property>("nas-memory-management", "storage-free-space")
@Bind<Property>("water-use-details", "temperature")
@Bind<Property>("card-switch", "card-insertion-state")
@Bind<Property>("towel-rack", "on")
@Bind<Property>("towel-rack", "mode")
@Bind<Property>("toilet", "on")
@Bind<Property>("toilet", "status")
@Bind<Property>("toilet", "seating-state")
@Bind<Property>("gateway", "guard-mode")
@Bind<Property>("gateway", "access-mode")
@Bind<Property>("pet-feeder", "status")
@Bind<Property>("pet-feeder", "on")
@Bind<Property>("pet-feeder", "fault")
@Bind<Property>("pet-drinking-fountain", "on")
@Bind<Property>("fish-tank", "on")
@Bind<Property>("fish-tank", "water-pump")
@Bind<Property>("integrated-stove", "on")
@Bind<Property>("induction-cooker", "temperature")
@Bind<Property>("massager", "on")
@Bind<Property>("massager", "mode")
@Bind<Property>("massage", "on")
@Bind<Property>("massage", "mode")
@Bind<Property>("table", "mode")
@Bind<Property>("table", "fault")
@Bind<Property>("bed", "fault")
@Bind<Property>("alertor", "on")
@Bind<Property>("single-use-battery", "battery-level")
@Bind<Property>("battery", "ble-battery-level")
@Bind<Property>("battery", "status")
@Bind<Property>("switch-sensor", "mode")
@Bind<Property>("ptc-bath-heater", "mode")
@Bind<Property>("ptc-bath-heater", "temperature")
@Bind<Property>("diffuser", "mode")
@Bind<Property>("diffuser", "status")
@Bind<Property>("motor-controller", "fault")
@Bind<Property>("camera-control", "night-shot")
@Bind<Property>("motion-detection", "motion-detection")
@Bind<Property>("video-doorbell", "night-shot")
@Bind<Property>("projector", "on")
@Bind<Property>("projector", "status")
@Bind<Property>("audio-video-amplifier", "mode")
@Bind<Property>("thermostat", "temperature")
@Bind<Property>("gateway", "fault")
@Bind<Property>("toilet", "fault")
@Bind<Property>("water-purifier", "fault")
@Bind<Property>("foot-bath", "on")
@Bind<Property>("foot-bath", "mode")
@Bind<Property>("dryer", "mode")
@Bind<Property>("ptc-bath-heater", "heat-level")
@Bind<Property>("router", "status")
@Bind<Property>("water-dispenser", "mode")
@Bind<Property>("pillow", "mode")
@Bind<Property>("video-doorbell", "on")
@Bind<Property>("treadmill", "on")
@Bind<Property>("insecticide", "insecticide-self-delivery")
class ApplianceReading : MiwuWidget<String>() {
    override val allowWrite get() = false
    override val isMultiAttribute = true

    internal override fun accepts(property: SpecProperty): Boolean {
        if ("read" !in property.access || !property.type.startsWith("urn:miot-spec-v2:property:")) return false
        if (!property.hasExpectedStandardType()) return false
        if (property.name in ENUMERATION_PROPERTIES && property.valueList.isNullOrEmpty()) return false
        if (property.source != null) return property.acceptsSource()
        if (!property.gattAccess.isNullOrEmpty()) return false
        if (property.name == "target-temperature") {
            return (property.isInteger() || property.format == "float") && property.unit == "celsius" &&
                property.valueList.isNullOrEmpty() && property.parsedValueRange != null
        }
        if (property.name == "card-insertion-state") {
            return property.format == "bool" && property.valueList.isNullOrEmpty()
        }
        if (property.format == "bool") return booleanText(property.name, true) != null
        if (!property.valueList.isNullOrEmpty()) return property.isInteger()
        if (property.format != "float" && !property.isInteger()) return false
        return when (property.name) {
            "working-time", "left-time", "exercise-time" -> property.unit == "seconds" || property.unit == "minutes"
            "temperature", "water-temperature", "illumination", "relative-humidity", "current-step-count",
            "connected-device-number", "tds-out", "jump-count", "volume", "soil-ec" -> true
            "storage-free-space" -> property.unit == "MByte"
            "battery-level", "ble-battery-level" -> property.unit == "percentage"
            else -> false
        }
    }

    private fun SpecProperty.hasExpectedStandardType(): Boolean {
        val expected = STANDARD_PROPERTY_TYPES[name] ?: return true
        return type == expected || type.startsWith("$expected:")
    }

    // access 中已确认 read，额外声明的 GATT 权限不影响已核对的云端读数。
    private fun SpecProperty.acceptsSource(): Boolean {
        if (name == "card-insertion-state") return source == 1 && format == "bool" && valueList.isNullOrEmpty()
        if (!valueList.isNullOrEmpty()) return isInteger() && name in ENUMERATION_PROPERTIES
        return when (name) {
            "on", "valve-switch", "pressure-present-state", "water-shortage-status" -> format == "bool"
            "temperature" -> (isInteger() || format == "float") &&
                (unit == null || unit == "celsius" || unit == "fahrenheit")
            "battery-level" -> format == "uint8" && unit == "percentage"
            "left-time", "working-time", "exercise-time" -> isInteger() &&
                (unit == "minutes" || unit == "seconds" || unit == "hours")
            "current-step-count", "jump-count", "tds-out" -> isInteger() && unit == null
            else -> false
        }
    }

    // source 属性的服务类型需要吻合，避免把同名的厂商字段显示成标准读数。
    internal override val isAvailable: Boolean
        get() {
            val property = this.field.boundProperty ?: return false
            val service = getService(serviceName) ?: return false
            if (serviceName == "thermostat") {
                if (property.unit != "celsius" || !property.valueList.isNullOrEmpty()) return false
            }
            if (serviceName == "battery" && propertyName == "status" && deviceType != "scale") return false
            if (propertyName == "target-temperature") {
                if (deviceType != "fridge" || service.type.split(':').getOrNull(4) != "0000781A") return false
                return service.properties.orEmpty().none { it.name == "temperature" && accepts(it) && service.matchesSource(it) }
            }
            return service.matchesSource(property)
        }

    private fun SpecService.matchesSource(property: SpecProperty): Boolean {
        val source = property.source
        if (source == null && property.name !in additionalProperties[name].orEmpty()) return true
        val serviceId = SOURCE_SERVICES[name] ?: return source == null
        val urn = "urn:miot-spec-v2:service:$name:$serviceId"
        if (type != urn && !type.startsWith("$urn:")) return false
        if (source == null) return true
        val supported = when (name) {
            "single-use-battery", "battery", "door", "electronic-valve", "sleep-monitor" -> source == 1 || source == 4
            "jump-rope" -> source == 3 || source == 4
            "pump", "charging-pile", "foot-bath", "treadmill", "safety-seat",
            "electric-blanket", "bed", "pet-drinking-fountain" -> source == 4
            "rain-sensor", "switch-sensor" -> source == 1
            "massager" -> source == 1 || source == 3 || source == 4
            "diffuser", "dryer" -> source == 4
            else -> source == 1 && property.gattAccess.isNullOrEmpty()
        }
        if (!supported) return false
        return when (name) {
            "tds-sensor" -> deviceType == "water-purifier"
            "fridge-chamber" -> deviceType == "fridge"
            "rain-sensor" -> deviceType == "weather-sensor" || deviceType == "submersion-sensor"
            "door" -> deviceType == "door" || deviceType == "lock" || deviceType == "safe-box"
            "single-use-battery", "switch-sensor" -> deviceType == "remote-control"
            "battery" -> true
            else -> name == deviceType
        }
    }

    private val peers by lazy {
        miotSpecAtt.services.filter { service ->
            service.name == serviceName && service.type.startsWith("urn:miot-spec-v2:service:") &&
                service.properties.orEmpty().any {
                    it.name == propertyName && accepts(it) && service.matchesSource(it)
                }
        }
    }

    val label: String
        get() {
            if (serviceName != "fridge-chamber" && peers.size <= 1) return descriptionTranslation
            val name = serviceDescriptionTranslation.ifBlank { serviceDescription }
            val repeated = peers.count { serviceLabel(it) == name } > 1
            val channel = if (repeated) "$name ${peers.indexOfFirst { it.iid == siid } + 1}" else name
            if (propertyName == "target-temperature") return "$channel · 设定温度"
            return if (serviceName == "fridge-chamber") channel else "$channel · $descriptionTranslation"
        }

    override fun onBoundValue(value: Any) {
        val number = value as? Number
        val property = checkNotNull(field.boundProperty)
        val text = when {
            property.format == "bool" -> (value as? Boolean)?.let { booleanText(propertyName, it) }
            number == null || !number.toDouble().isFinite() -> null
            property.isInteger() && number.toDouble() % 1 != 0.0 -> null
            valueList.isNotEmpty() -> valueList.singleOrNull { it.value.toDouble() == number.toDouble() }
                ?.let { it.descriptionTranslation.ifBlank { it.description } }
            else -> number.toString().removeSuffix(".0")
        }
        publishValue(text?.takeIf(String::isNotBlank) ?: "--")
    }

    private fun booleanText(name: String, state: Boolean) = when (name) {
        "seating-state" -> if (state) "已落座" else "未落座"
        "guard-mode" -> if (state) "已布防" else "已撤防"
        "insecticide-self-delivery", "water-pump", "motion-detection", "on", "valve-switch" -> if (state) "已开启" else "已关闭"
        "card-insertion-state" -> if (state) "已插卡" else "未插卡"
        "pressure-present-state" -> if (state) "有压力" else "无压力"
        "water-shortage-status" -> if (state) "缺水" else "不缺水"
        else -> null
    }

    private companion object {
        val ENUMERATION_PROPERTIES = setOf(
            "status", "door-state", "charging-state", "rain-status", "ride-status", "sleep-state", "mode",
            "access-mode", "fault", "night-shot", "heat-level",
        )
        val additionalProperties = mapOf(
            "insecticide" to setOf("insecticide-self-delivery"),
            "treadmill" to setOf("on"),
            "pillow" to setOf("mode"),
            "water-dispenser" to setOf("mode"),
            "router" to setOf("status"),
            "dryer" to setOf("mode"),
            "foot-bath" to setOf("on", "mode"),
            "water-purifier" to setOf("fault"),
            "thermostat" to setOf("temperature"),
            "towel-rack" to setOf("on", "mode"),
            "toilet" to setOf("fault", "on", "status", "seating-state"),
            "gateway" to setOf("fault", "guard-mode", "access-mode"),
            "pet-feeder" to setOf("status", "on", "fault"),
            "pet-drinking-fountain" to setOf("on"),
            "fish-tank" to setOf("on", "water-pump"),
            "integrated-stove" to setOf("on"),
            "induction-cooker" to setOf("temperature"),
            "massager" to setOf("on", "mode"),
            "massage" to setOf("on", "mode"),
            "table" to setOf("mode", "fault"),
            "bed" to setOf("fault"),
            "alertor" to setOf("on"),
            "single-use-battery" to setOf("battery-level"),
            "battery" to setOf("ble-battery-level", "status"),
            "switch-sensor" to setOf("mode"),
            "ptc-bath-heater" to setOf("heat-level", "mode", "temperature"),
            "diffuser" to setOf("mode", "status"),
            "motor-controller" to setOf("fault"),
            "camera-control" to setOf("night-shot"),
            "motion-detection" to setOf("motion-detection"),
            "video-doorbell" to setOf("on", "night-shot"),
            "projector" to setOf("on", "status"),
            "audio-video-amplifier" to setOf("mode"),
        )
        val SOURCE_SERVICES = mapOf(
            "insecticide" to "00007934",
            "pillow" to "0000788D",
            "water-dispenser" to "00007891",
            "router" to "00007864",
            "dryer" to "00007895",
            "thermostat" to "0000784A",
            "towel-rack" to "0000785D",
            "toilet" to "00007877",
            "gateway" to "00007875",
            "pet-feeder" to "00007847",
            "fish-tank" to "00007894",
            "integrated-stove" to "00007868",
            "induction-cooker" to "0000785E",
            "massager" to "0000788E",
            "massage" to "00007829",
            "table" to "000078A0",
            "alertor" to "0000788A",
            "single-use-battery" to "0000793E",
            "switch-sensor" to "00007828",
            "ptc-bath-heater" to "0000783B",
            "diffuser" to "00007833",
            "motor-controller" to "00007832",
            "camera-control" to "0000782F",
            "motion-detection" to "0000784F",
            "video-doorbell" to "00007863",
            "projector" to "00007840",
            "audio-video-amplifier" to "0000790C",
            "fridge-chamber" to "0000781A", "air-fryer" to "00007897", "card-switch" to "000078A4",
            "cooker" to "00007815", "kettle" to "00007813", "water-purifier" to "00007821",
            "water-heater" to "0000783E",
            "tds-sensor" to "0000780D", "sleep-monitor" to "00007885", "bed" to "0000785C",
            "electric-blanket" to "00007844", "pet-drinking-fountain" to "00007850",
            "battery" to "00007805", "door" to "00007856", "rain-sensor" to "000078F5",
            "pressure-sensor" to "000078F4", "electronic-valve" to "0000789E", "pump" to "00007929",
            "charging-pile" to "00007932", "foot-bath" to "00007858", "phone-holder" to "000078E4",
            "jump-rope" to "000078B1", "treadmill" to "00007851", "safety-seat" to "000078FA",
        )
        val STANDARD_PROPERTY_TYPES = mapOf(
            "insecticide-self-delivery" to "urn:miot-spec-v2:property:insecticide-self-delivery:00000516",
            "heat-level" to "urn:miot-spec-v2:property:heat-level:00000047",
            "seating-state" to "urn:miot-spec-v2:property:seating-state:000000B8",
            "water-pump" to "urn:miot-spec-v2:property:water-pump:000000F2",
            "guard-mode" to "urn:miot-spec-v2:property:guard-mode:000000B6",
            "access-mode" to "urn:miot-spec-v2:property:access-mode:000000DD",
            "fault" to "urn:miot-spec-v2:property:fault:00000009",
            "ble-battery-level" to "urn:miot-spec-v2:property:ble-battery-level:000000BD",
            "night-shot" to "urn:miot-spec-v2:property:night-shot:00000057",
            "motion-detection" to "urn:miot-spec-v2:property:motion-detection:00000056",
            "sleep-state" to "urn:miot-spec-v2:property:sleep-state:000000C9",
            "mode" to "urn:miot-spec-v2:property:mode:00000008",
            "tds-out" to "urn:miot-spec-v2:property:tds-out:0000002D",
            "left-time" to "urn:miot-spec-v2:property:left-time:0000003C",
            "exercise-time" to "urn:miot-spec-v2:property:exercise-time:00000121",
            "working-time" to "urn:miot-spec-v2:property:working-time:00000079",
            "current-step-count" to "urn:miot-spec-v2:property:current-step-count:0000007B",
            "jump-count" to "urn:miot-spec-v2:property:jump-count:00000122",
            "valve-switch" to "urn:miot-spec-v2:property:valve-switch:000000FE",
            "door-state" to "urn:miot-spec-v2:property:door-state:0000006B",
            "rain-status" to "urn:miot-spec-v2:property:rain-status:0000034F",
            "pressure-present-state" to "urn:miot-spec-v2:property:pressure-present-state:0000033D",
            "battery-level" to "urn:miot-spec-v2:property:battery-level:00000014",
            "charging-state" to "urn:miot-spec-v2:property:charging-state:00000015",
            "temperature" to "urn:miot-spec-v2:property:temperature:00000020",
            "target-temperature" to "urn:miot-spec-v2:property:target-temperature:00000021",
            "relative-humidity" to "urn:miot-spec-v2:property:relative-humidity:0000000C",
            "illumination" to "urn:miot-spec-v2:property:illumination:0000004E",
            "soil-ec" to "urn:miot-spec-v2:property:soil-ec:00000084",
            "status" to "urn:miot-spec-v2:property:status:00000007",
            "card-insertion-state" to "urn:miot-spec-v2:property:card-insertion-state:00000106",
            "water-shortage-status" to "urn:miot-spec-v2:property:water-shortage-status:00000366",
            "on" to "urn:miot-spec-v2:property:on:00000006",
            "volume" to "urn:miot-spec-v2:property:volume:00000013",
            "ride-status" to "urn:miot-spec-v2:property:ride-status:00000387",
        )
    }
}
