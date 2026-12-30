package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.*

@Widget
@HeaderPanel
@Bind<Property>("light", "on")
@Bind<Property>("fan", "on")
@Bind<Property>("camera", "on")
@Bind<Property>("camera-control", "on")
@Bind<Property>("hood", "on")
@Bind<Property>("mosquito-dispeller", "on")
@Bind<Property>("dehumidifier", "on")
@Bind<Property>("humidifier", "on")
@Bind<Property>("heater", "on")
@Bind<Property>("thermostat", "on")
@Bind<Property>("air-fresh", "on")
@Bind<Property>("ceiling-fan", "on")
@Bind<Property>("diffuser", "on")
@Bind<Property>("audio-video-amplifier", "on")
@Bind<Property>("charger", "port-one-switch")
@Bind<Property>("charger", "port-two-switch")
@Bind<Property>("charger", "port-three-switch")
@Bind<Property>("charger", "port-four-switch")
class SwitchBar : SwitchControl() {
    override val icon get() = Icons.Power
    override val isMultiAttribute = true

    // 主标题已显示「开启 / 关闭」，副标题只补充控制对象。
    val subtitle: String?
        get() = title.trim().takeUnless { it.isEmpty() || it.lowercase() in genericTitles }

    val title: String
        get() {
            if (serviceName == "light" && deviceType != "light") return serviceDescriptionTranslation
            if (serviceName == "charger") return when (propertyName) {
                "port-one-switch" -> "C1"
                "port-two-switch" -> "C2"
                "port-three-switch" -> "C3"
                "port-four-switch" -> "A"
                else -> descriptionTranslation
            }
            if (serviceName != "camera-control") return descriptionTranslation
            val cameras = miotSpecAtt.services.filter { it.name == serviceName }
            if (cameras.size <= 1) return descriptionTranslation
            val label = serviceDescriptionTranslation.ifBlank { serviceDescription }
            if (cameras.count { serviceLabel(it) == label } == 1) return label
            return "$label ${cameras.indexOfFirst { it.iid == siid } + 1}"
        }

    private companion object {
        val genericTitles = setOf(
            "开关", "电源", "电源开关", "开关状态", "开启", "关闭",
            "on", "on/off", "switch", "switch status", "power", "power switch",
        )
    }
}
