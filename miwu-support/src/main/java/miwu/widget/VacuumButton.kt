package miwu.widget

import miwu.annotation.Action
import miwu.annotation.Bind
import miwu.annotation.Widget
import miwu.annotation.widget.Body
import miwu.miot.model.spec.SpecAtt
import miwu.support.MiwuWidget

@Widget
@Body
@Bind<Action>("battery", "start-charge")
@Bind<Action>("vacuum", "start-sweep")
@Bind<Action>("vacuum", "pause-sweeping")
@Bind<Action>("vacuum", "stop-sweeping")
@Bind<Action>("vacuum", "stop-and-gocharge")
class VacuumButton : MiwuWidget<Boolean>() {
    override val isMultiAttribute = true
    override val icon get() = when (actionName) {
        "pause-sweeping" -> Icons.Pause
        "stop-sweeping" -> Icons.Close
        "start-charge", "stop-and-gocharge" -> Icons.Charge
        else -> Icons.Clean
    }

    internal override val isAvailable: Boolean
        get() {
            val service = getService(serviceName) ?: return false
            if (service.iid != siid || service.command(actionName)?.iid != aiid) return false
            return when (actionName) {
                "stop-sweeping" -> service.command("pause-sweeping") == null
                "stop-and-gocharge" -> miotSpecAtt.services.none { battery ->
                    battery.type.startsWith("urn:miot-spec-v2:service:battery:") &&
                        battery.command("start-charge") != null
                }
                else -> true
            }
        }

    private var activeValues = emptySet<Int>()

    override fun init() {
        val service = getService("vacuum") ?: return
        val active = when (actionName) {
            "start-sweep" -> sweepStates
            "pause-sweeping" -> pauseStates
            "start-charge", "stop-and-gocharge" -> chargeStates
            else -> return
        }
        val status = service.vacuumStatus() ?: return
        activeValues = status.valueList.orEmpty().filter { it.description in active }.map { it.value }.toSet()
        if (activeValues.isNotEmpty()) registerProperty(service.iid, status.iid)
    }

    override fun onPropertyChanged(siid: Int, piid: Int, value: Any) {
        if (value !is Number) return
        publishValue(activeValues.any { it.toDouble() == value.toDouble() })
    }

    fun click() {
        if (isAvailable) action()
    }
}

private fun SpecAtt.Service.command(name: String) = actions.orEmpty().singleOrNull {
    it.name == name && it.type.startsWith("urn:miot-spec-v2:action:") && it.`in`.isEmpty()
}

private val sweepStates = setOf("Sweeping", "Sweeping and Mopping", "Mopping")
private val pauseStates = setOf("Paused", "Pause")
private val chargeStates = setOf("Charging", "Go Charging")
private val vacuumActivityStates = sweepStates + pauseStates + chargeStates

internal fun SpecAtt.Service.vacuumStatus(): SpecAtt.Property? {
    val readableEnums = properties.orEmpty().filter {
        it.type.startsWith("urn:miot-spec-v2:property:") && "read" in it.access &&
            it.isInteger() && !it.valueList.isNullOrEmpty()
    }
    return readableEnums.firstOrNull { it.name == "status" }
        ?: readableEnums.firstOrNull { property ->
            property.name == "mode" && property.valueList.orEmpty().any { it.description in vacuumActivityStates }
        }
}
