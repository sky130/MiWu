package miwu.widget

import miwu.annotation.Action
import miwu.annotation.Bind
import miwu.annotation.Widget
import miwu.annotation.widget.Body
import miwu.miot.model.spec.SpecProperty
import miwu.support.MiwuWidget

@Widget
@Body
@Bind<Action>("vacuum-cleaner", "start-dust-arrest")
class DustCollectionButton : MiwuWidget<Boolean>() {
    override val isMultiAttribute = true
    override val icon get() = Icons.Clean

    private var status: SpecProperty? = null
    private var collecting = false

    internal override val isAvailable: Boolean
        get() {
            val service = getService(serviceName) ?: return false
            if (!service.type.startsWith("urn:miot-spec-v2:service:vacuum-cleaner:")) return false
            val start = service.actions.orEmpty().singleOrNull {
                it.name == "start-dust-arrest" && it.type.startsWith("urn:miot-spec-v2:action:") && it.`in`.isEmpty()
            }
            val stop = service.actions.orEmpty().singleOrNull {
                it.name == "stop-dust-arrest" && it.type.startsWith("urn:miot-spec-v2:action:") && it.`in`.isEmpty()
            }
            val readableStatus = service.properties.orEmpty().any {
                it.name == "status" && it.type.startsWith("urn:miot-spec-v2:property:") &&
                    "read" in it.access && it.isInteger() &&
                    it.valueList.orEmpty().any { value -> value.description == "DustCollection" }
            }
            return service.iid == siid && start?.iid == aiid && stop != null && readableStatus
        }

    val title get() = if (collecting) "停止集尘" else "自动集尘"
    val canPress get() = isAvailable

    override fun init() {
        val service = getService("vacuum-cleaner") ?: return
        status = service.properties.orEmpty().firstOrNull {
            it.name == "status" && it.type.startsWith("urn:miot-spec-v2:property:") &&
                "read" in it.access && it.isInteger() &&
                it.valueList.orEmpty().any { value -> value.description == "DustCollection" }
        }
        status?.let { registerProperty(service.iid, it.iid) }
    }

    override fun onPropertyChanged(siid: Int, piid: Int, value: Any) {
        val property = status ?: return
        if (siid != this.siid || piid != property.iid) return
        collecting = (value as? Number)?.let { raw ->
            property.valueList.orEmpty().any { it.value.toDouble() == raw.toDouble() && it.description == "DustCollection" }
        } == true
        publishValue(collecting)
    }

    fun press() {
        if (!canPress) return
        val action = getAction(serviceName, if (collecting) "stop-dust-arrest" else "start-dust-arrest") ?: return
        if (action.`in`.isEmpty()) action(siid, action.iid)
    }
}
