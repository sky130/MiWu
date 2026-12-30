package miwu.layout

import miwu.miot.model.spec.SpecProperty
import miwu.spec.MiotSpec.Property
import miwu.support.MiwuLayout
import miwu.widget.MotorDirectionButton
import miwu.widget.MotorDirectionButton.Direction

abstract class MotorControlLayout internal constructor(
    private vararg val directions: Pair<String, Direction>
) : MiwuLayout<Int>() {
    private var status: SpecProperty? = null
    private var buttons = emptyList<MotorDirectionButton>()

    override fun init() {
        val status = getService(serviceName)?.properties
            ?.firstOrNull { it.name == Property.Status && "read" in it.access }
        initControls(status, *directions)
    }

    protected fun initControls(status: SpecProperty?, vararg directions: Pair<String, Direction>) {
        buttons = directions.mapNotNull { (name, direction) ->
            childAs<MotorDirectionButton>(name)?.apply { configure(direction) }
        }
        this.status = status
        status?.let { registerProperty(siid, it.iid) }
    }

    override fun onPropertyChanged(siid: Int, piid: Int, value: Any) {
        val status = status ?: return
        if (siid != this.siid || piid != status.iid) return
        val rawValue = (value as? Number)?.toDouble()
        val description = status.valueList?.singleOrNull { it.value.toDouble() == rawValue }?.description
        buttons.forEach { it.updateStatus(description) }
    }
}
