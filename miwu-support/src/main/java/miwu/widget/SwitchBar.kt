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
class SwitchBar : SwitchControl() {
    override val icon get() = Icons.Power
    override val isMultiAttribute = true

    // 多摄像头型号会分别上报每个镜头的开关。
    val title: String
        get() {
            if (serviceName == "light" && deviceType != "light") return serviceDescriptionTranslation
            if (serviceName != "camera-control") return descriptionTranslation
            val cameras = miotSpecAtt.services.filter { it.name == serviceName }
            if (cameras.size <= 1) return descriptionTranslation
            val label = serviceDescriptionTranslation.ifBlank { serviceDescription }
            if (cameras.count { it.descriptionTranslation == serviceDescriptionTranslation } == 1) return label
            return "$label ${cameras.indexOfFirst { it.iid == siid } + 1}"
        }
}
