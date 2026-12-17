package miwu.widget

import miwu.annotation.Action
import miwu.annotation.Bind
import miwu.annotation.Widget
import miwu.annotation.widget.Body
import miwu.spec.MiotSpec
import miwu.support.MiwuWidget

@Widget
@Body
@Bind<Action>("battery", "start-charge")
@Bind<Action>("vacuum", "start-sweep")
class VacuumButton : MiwuWidget<Boolean>() {
    override val isMultiAttribute = true
    override val icon get() = Icons.mapTo(actionName)

    private var activeValues = emptySet<Int>()

    override fun init() {
        val service = getService(MiotSpec.Service.Vacuum) ?: return
        val active = when (actionName) {
            MiotSpec.Action.StartSweep -> setOf("Sweeping", "Sweeping and Mopping", "Mopping")
            MiotSpec.Action.StartCharge -> setOf("Charging", "Go Charging")
            else -> return
        }
        // 部分机型的 mode 表示吸力，只接受包含运行状态的枚举。
        val status = listOf(MiotSpec.Property.Status, MiotSpec.Property.Mode).firstNotNullOfOrNull { name ->
            service.properties?.firstOrNull { property ->
                property.name == name && "read" in property.access &&
                    property.valueList.orEmpty().any { it.description in active }
            }
        } ?: return
        activeValues = status.valueList.orEmpty().filter { it.description in active }.map { it.value }.toSet()
        registerProperty(service.iid, status.iid)
    }

    override fun onPropertyChanged(siid: Int, piid: Int, value: Any) {
        val status = (value as? Number)?.toInt() ?: return
        publishValue(status in activeValues)
    }

    fun click() = action()
}
