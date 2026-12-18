package miwu.widget

import miwu.annotation.Bind
import miwu.annotation.Property
import miwu.annotation.Widget
import miwu.annotation.widget.Header
import miwu.miot.model.spec.SpecProperty
import miwu.support.MiwuWidget

@Widget
@Header
@Bind<Property>("smoke-sensor", "status")
@Bind<Property>("smoke-sensor", "fire-alarm")
@Bind<Property>("smoke-sensor", "smoke-concentration")
@Bind<Property>("magnet-sensor", "contact-state")
@Bind<Property>("magnet-sensor", "status")
@Bind<Property>("magnet-sensor", "not-closed-duration")
@Bind<Property>("motion-sensor", "motion-state")
@Bind<Property>("motion-sensor", "no-motion-duration")
@Bind<Property>("motion-sensor", "illumination")
@Bind<Property>("motion-sensor", "illumination-degree")
@Bind<Property>("occupancy-sensor", "occupancy-status")
@Bind<Property>("occupancy-sensor", "illumination")
@Bind<Property>("submersion-sensor", "submersion-state")
@Bind<Property>("submersion-sensor", "submersion-state-top")
@Bind<Property>("illumination-sensor", "illumination")
@Bind<Property>("environment", "hcho-density")
@Bind<Property>("environment", "co2-density")
class SensorReading : MiwuWidget<String>() {
    override val isMultiAttribute = true
    override val allowWrite get() = false

    internal override fun accepts(property: SpecProperty): Boolean {
        if ("read" !in property.access || !property.type.startsWith("urn:miot-spec-v2:property:")) return false
        if (property.format == "bool") return booleanLabel(property.name, true) != null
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
        serviceName != deviceType -> false
        serviceName == "magnet-sensor" && propertyName == "status" -> isPreferred("contact-state", "status")
        propertyName == "illumination-degree" -> isPreferred("illumination", "illumination-degree")
        else -> isPreferred(propertyName)
    }

    private fun isPreferred(vararg names: String): Boolean {
        for (name in names) {
            for (service in miotSpecAtt.services) {
                if (service.name != serviceName || !service.type.startsWith("urn:miot-spec-v2:service:")) continue
                val property = service.properties.orEmpty().firstOrNull { it.name == name && accepts(it) } ?: continue
                return service.iid == siid && property.iid == piid
            }
        }
        return false
    }

    override fun onBoundValue(value: Any) {
        val property = checkNotNull(field.boundProperty)
        val text = when {
            property.format == "bool" -> (property.normalizeValue(value) as? Boolean)?.let {
                booleanLabel(propertyName, it)
            }
            value !is Number || !value.toDouble().isFinite() -> null
            valueList.isNotEmpty() -> valueList.singleOrNull { it.value.toDouble() == value.toDouble() }
                ?.let { it.descriptionTranslation.ifBlank { it.description } }
            property.isInteger() && value.toDouble() % 1 != 0.0 -> null
            else -> value.toString()
        }
        publishValue(text?.takeIf { it.isNotBlank() } ?: "--")
    }

    private fun booleanLabel(name: String, state: Boolean): String? = when (name) {
        "contact-state" -> if (state) "已关闭" else "已打开"
        "motion-state" -> if (state) "有移动" else "无移动"
        "occupancy-status" -> if (state) "有人" else "无人"
        "submersion-state" -> if (state) "浸水" else "未浸水"
        "submersion-state-top" -> if (state) "淋水" else "未淋水"
        "fire-alarm" -> if (state) "报警" else "未报警"
        else -> null
    }
}
