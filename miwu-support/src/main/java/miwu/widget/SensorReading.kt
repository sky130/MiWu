package miwu.widget

import miwu.annotation.Bind
import miwu.annotation.Property
import miwu.annotation.Widget
import miwu.annotation.widget.Header
import miwu.miot.model.spec.SpecProperty
import miwu.support.MiwuWidget
import miwu.support.unit.ValueUnit

@Widget
@Header
@Bind<Property>("smoke-sensor", "status")
@Bind<Property>("smoke-sensor", "fire-alarm")
@Bind<Property>("smoke-sensor", "smoke-concentration")
@Bind<Property>("smoke-sensor", "temperature")
@Bind<Property>("magnet-sensor", "contact-state")
@Bind<Property>("magnet-sensor", "status")
@Bind<Property>("magnet-sensor", "not-closed-duration")
@Bind<Property>("customized-service-for-ble", "customized-property-2")
@Bind<Property>("motion-sensor", "motion-state")
@Bind<Property>("motion-sensor", "status")
@Bind<Property>("motion-sensor", "no-motion-duration")
@Bind<Property>("motion-sensor", "illumination")
@Bind<Property>("motion-sensor", "illumination-degree")
@Bind<Property>("occupancy-sensor", "occupancy-status")
@Bind<Property>("occupancy-sensor", "illumination")
@Bind<Property>("submersion-sensor", "submersion-state")
@Bind<Property>("submersion-sensor", "submersion-state-top")
@Bind<Property>("submersion-sensor", "status")
@Bind<Property>("illumination-sensor", "illumination")
@Bind<Property>("environment", "hcho-density")
@Bind<Property>("environment", "co2-density")
class SensorReading : MiwuWidget<String>() {
    override val isMultiAttribute = true
    override val allowWrite get() = false
    override val descriptionTranslation by lazy {
        if (propertyName == "customized-property-2") "布防模式" else super.descriptionTranslation
    }
    private var occupied: Boolean? = null
    private val durations = mutableMapOf<Boolean, String>()
    val occupancyDuration get() = occupied?.let(durations::get)

    internal override fun accepts(property: SpecProperty): Boolean {
        if ("read" !in property.access || !property.type.startsWith("urn:miot-spec-v2:property:")) return false
        if (property.format == "bool" && property.name == "status") {
            // 同一服务还以 status 上报蓝牙在线和靠近状态，只有 21 表示移动。
            return property.iid == 21 && property.valueList.isNullOrEmpty() &&
                property.type == "urn:miot-spec-v2:property:status:00000007:ainice-bt:1"
        }
        if (property.format == "bool") return booleanLabel(property.name, true) != null
        if (property.name == "temperature") {
            return (property.type == TEMPERATURE || property.type.startsWith("$TEMPERATURE:")) &&
                property.valueList.isNullOrEmpty() && (property.isInteger() || property.format == "float") &&
                (property.unit == "celsius" || property.unit == "fahrenheit")
        }
        if (property.name == "customized-property-2") {
            val modes = property.valueList ?: return false
            return property.iid == 1019 && property.format == "uint8" && property.source == 4 &&
                property.type == "urn:miot-spec-v2:property:customized-property-2:0000012C:shuse-ss20:1" &&
                modes.size == armingModes.size && modes.associate { it.value to it.description } == armingModes
        }
        if (!property.valueList.isNullOrEmpty()) return property.isInteger()
        return when (property.name) {
            "smoke-concentration", "not-closed-duration", "no-motion-duration", "illumination",
            "pm2.5-density", "hcho-density", "co2-density" -> property.isInteger() || property.format == "float"
            else -> false
        }
    }

    // 多分区机型的首个 occupancy-sensor 服务提供全局状态，不重复展示和轮询分区。
    internal override val isAvailable: Boolean get() = when {
        // 温湿度和 PM2.5 已由 Text 展示，缺少 PM2.5 时才补充一个污染物读数。
        deviceType == "air-monitor" -> serviceName == "environment" &&
            isPreferred("pm2.5-density", "hcho-density", "co2-density")
        deviceType == "temperature-humidity-sensor" -> serviceName == "environment" &&
            propertyName == "co2-density" &&
            isPreferred("pm2.5-density", "co2-density")
        propertyName == "customized-property-2" ->
            miotSpecAtt.type == "urn:miot-spec-v2:device:motion-sensor:0000A014:shuse-ss20:1:0000D013" &&
                siid == 4 && getService(serviceName)?.type == ARMING_SERVICE
        serviceName != deviceType -> false
        deviceType == "motion-sensor" && propertyName == "status" ->
            this.field.boundProperty?.format == "bool" && siid == 2 &&
                getService(serviceName)?.type == "urn:miot-spec-v2:service:motion-sensor:00007825:ainice-bt:1" &&
                (miotSpecAtt.type == "urn:miot-spec-v2:device:motion-sensor:0000A014:ainice-bt:1" ||
                    miotSpecAtt.type == "urn:miot-spec-v2:device:motion-sensor:0000A014:ainice-bt:2") &&
                isPreferred("motion-state", "status")
        propertyName == "status" && this.field.boundProperty?.format == "bool" -> false
        deviceType == "submersion-sensor" && propertyName == "status" ->
            isPreferred("submersion-state", "submersion-state-top", "status")
        serviceName == "magnet-sensor" && propertyName == "status" -> isPreferred("contact-state", "status")
        propertyName == "illumination-degree" -> isPreferred("illumination", "illumination-degree")
        else -> isPreferred(propertyName)
    }

    private fun isPreferred(vararg names: String): Boolean {
        for (name in names) {
            for (service in miotSpecAtt.services) {
                if (service.name != serviceName || !service.type.startsWith("urn:miot-spec-v2:service:")) continue
                val property = service.properties.orEmpty().firstOrNull { it.name == name && canDisplay(it) } ?: continue
                return service.iid == siid && property.iid == piid
            }
        }
        return false
    }

    private fun canDisplay(property: SpecProperty): Boolean {
        if (!accepts(property)) return false
        if (serviceName == "motion-sensor" && property.name == "status") return property.format == "bool"
        return when {
            property.name == "pm2.5-density" -> property.valueList.isNullOrEmpty()
            property.name == "co2-density" && deviceType == "temperature-humidity-sensor" ->
                property.unit == "ppm" && property.valueList.isNullOrEmpty()
            else -> true
        }
    }

    override fun init() {
        if (propertyName != "occupancy-status" || field.boundProperty?.format != "bool") return
        occupied = null
        durations.clear()
        // 只订阅全局状态同一服务的时长，分区和无人判定阈值都不能代表当前状态。
        for (property in getService(serviceName)?.properties.orEmpty()) {
            if (property.name != "has-someone-duration" && property.name != "no-one-duration") continue
            if (!property.type.startsWith("urn:miot-spec-v2:property:") || "read" !in property.access) continue
            if (!property.isInteger() || !property.valueList.isNullOrEmpty()) continue
            if (property.unit == ValueUnit.Minutes || property.unit == ValueUnit.Second) {
                registerProperty(siid, property.iid)
            }
        }
    }

    override fun onPropertyChanged(siid: Int, piid: Int, value: Any) {
        if (piid == this.piid) return
        val property = getService(serviceName)?.properties?.firstOrNull { it.iid == piid } ?: return
        val present = property.name == "has-someone-duration"
        val elapsed = (value as? Number)?.toDouble()
        if (elapsed == null || elapsed <= 0 || elapsed % 1 != 0.0) {
            durations.remove(present)
        } else {
            durations[present] = translateHelper.translate("${elapsed.toLong()} ${property.unit}")
        }
    }

    override fun onBoundValue(value: Any) {
        val property = checkNotNull(field.boundProperty)
        val text = when {
            property.format == "bool" -> {
                val state = property.normalizeValue(value) as? Boolean
                if (propertyName == "occupancy-status" && state != occupied) {
                    occupied?.let(durations::remove)
                    occupied = state
                }
                state?.let { booleanLabel(propertyName, it) }
            }
            value !is Number || !value.toDouble().isFinite() -> null
            propertyName == "customized-property-2" -> when (value.toDouble()) {
                0.0 -> "已布防"
                1.0 -> "静音布防"
                2.0 -> "已撤防"
                else -> null
            }
            valueList.isNotEmpty() -> valueList.singleOrNull { it.value.toDouble() == value.toDouble() }
                ?.let { it.descriptionTranslation.ifBlank { it.description } }
            property.isInteger() && value.toDouble() % 1 != 0.0 -> null
            else -> value.toString()
        }
        publishValue(text?.takeIf { it.isNotBlank() } ?: "--")
    }

    private fun booleanLabel(name: String, state: Boolean): String? = when (name) {
        "contact-state" -> if (state) "已关闭" else "已打开"
        "status" -> if (deviceType == "motion-sensor") {
            if (state) "有移动" else "无移动"
        } else null
        "motion-state" -> if (state) "有移动" else "无移动"
        "occupancy-status" -> if (state) "有人" else "无人"
        "submersion-state" -> if (state) "浸水" else "未浸水"
        "submersion-state-top" -> if (state) "淋水" else "未淋水"
        "fire-alarm" -> if (state) "报警" else "未报警"
        else -> null
    }

    private companion object {
        const val ARMING_SERVICE = "urn:miot-spec-v2:service:customized-service-for-ble:000078B4:shuse-ss20:1"
        const val TEMPERATURE = "urn:miot-spec-v2:property:temperature:00000020"
        val armingModes = mapOf(0 to "Deployment", 1 to "Deployment-Mute", 2 to "Retreat")
    }
}
