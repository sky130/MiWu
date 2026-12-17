package miwu.layout

import miwu.miot.model.spec.SpecProperty
import miwu.spec.MiotSpec.Property
import miwu.support.MiwuLayout
import miwu.widget.MotorDirectionButton

abstract class MotorControlLayout internal constructor(
    private vararg val directions: Pair<String, MotorDirectionButton.Direction>
) : MiwuLayout<Int>() {
    private var status: SpecProperty? = null
    private var buttons = emptyList<MotorDirectionButton>()

    override val isActiveControl get() = buttons.any { it.isSelected }

    override fun init() {
        buttons = directions.mapNotNull { (name, direction) ->
            (child(name) as? MotorDirectionButton)?.apply { configure(direction) }
        }
        status = getService(serviceName)?.properties
            ?.firstOrNull { it.name == Property.Status && "read" in it.access }
        status?.let { registerProperty(siid, it.iid) }
    }

    override fun onPropertyChanged(siid: Int, piid: Int, value: Any) {
        val status = status ?: return
        if (siid != this.siid || piid != status.iid) return
        val rawValue = (value as? Number)?.toInt()
        val description = status.valueList?.firstOrNull { it.value == rawValue }?.description
        buttons.forEach { it.updateStatus(description) }
    }
}
