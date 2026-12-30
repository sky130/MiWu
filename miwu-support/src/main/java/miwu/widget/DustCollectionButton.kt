package miwu.widget

import miwu.annotation.Action
import miwu.annotation.Bind
import miwu.annotation.Widget
import miwu.annotation.widget.Body
import miwu.support.MiwuWidget

@Widget
@Body
@Bind<Action>("vacuum-cleaner", "start-dust-arrest")
class DustCollectionButton : MiwuWidget<Boolean>() {
    override val isMultiAttribute = true
    override val icon get() = Icons.Clean

    private val service by lazy {
        getService(serviceName)?.takeIf {
            it.iid == siid && it.type.startsWith("urn:miot-spec-v2:service:vacuum-cleaner:")
        }
    }

    private val status by lazy {
        service?.properties.orEmpty().singleOrNull {
            it.type.startsWith("urn:miot-spec-v2:property:status:") && "read" in it.access &&
                it.isInteger() && it.valueList.orEmpty().any { entry -> entry.description == "DustCollection" }
        }
    }

    private fun actionId(name: String) = service?.actions.orEmpty().singleOrNull {
        it.type.startsWith("urn:miot-spec-v2:action:$name:") && it.`in`.isEmpty()
    }?.iid

    private val stopId by lazy { actionId("stop-dust-arrest") }
    internal override val isAvailable by lazy {
        status != null && actionId("start-dust-arrest") == aiid && stopId != null && stopId != aiid
    }

    private var collecting: Boolean? = null
    val title get() = if (collecting == true) "停止集尘" else "开始集尘"
    val canPress get() = isAvailable && collecting != null

    override fun init() {
        status?.let { registerProperty(siid, it.iid) }
    }

    override fun onPropertyChanged(siid: Int, piid: Int, value: Any) {
        val property = status ?: return
        if (siid != this.siid || piid != property.iid) return
        val raw = (value as? Number)?.toDouble()
        val state = property.valueList.orEmpty().singleOrNull { it.value.toDouble() == raw }
        collecting = state?.let { it.description == "DustCollection" }
        publishValue(collecting == true)
    }

    fun press() {
        if (!canPress) return
        if (collecting == true) action(siid, stopId ?: return) else action(siid, aiid)
    }
}
