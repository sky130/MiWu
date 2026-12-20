package miwu.mock

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import miwu.miot.model.spec.SpecAtt
import miwu.miot.model.miot.MiotDevice
import miwu.support.mock.MockMiotDeviceClient
import miwu.support.mock.MockStore

private fun SpecAtt.Property.value(vararg descriptions: String): Any? = descriptions
    .asSequence()
    .mapNotNull { description -> valueList?.firstOrNull { it.description.equals(description, ignoreCase = true) }?.value }
    .firstOrNull()
    ?: valueList?.firstOrNull()?.value

/** 窗帘和开窗器共用的电机状态机。 */
class CurtainMockClient(
    mockScope: CoroutineScope,
    specAtt: SpecAtt,
    device: MiotDevice,
) : MockMiotDeviceClient(mockScope, specAtt, device) {

    override fun onInit() {
        val service = services("curtain").firstOrNull() ?: services("window-opener").firstOrNull() ?: return
        val motor = service.property("motor-control") ?: return
        val status = service.property("status")
        val stop = status?.value("Stop", "Pause", "Idle")
        val currentPosition = service.property("current-position")
        val targetPosition = service.property("target-position")

        update(service.iid to motor.iid, motor.valueList?.firstOrNull()?.value)
        status?.let { property -> stop?.let { update(service.iid to property.iid, it) } }
        currentPosition?.let { update(service.iid to it.iid, it.getDefaultValue()) }
        targetPosition?.let { update(service.iid to it.iid, it.getDefaultValue()) }

        service.registerProperty("motor-control") { property, store, input ->
            val command = property.valueList.orEmpty().firstOrNull { it.value == input }
                ?.description
                ?.lowercase()
                ?: return@registerProperty
            val movement = when {
                command.contains("open") -> Movement.Open
                command.contains("close") -> Movement.Close
                command.contains("pause") || command.contains("stop") -> Movement.Stop
                command.contains("toggle") -> when {
                    status == null -> Movement.Stop
                    store[service.iid to status.iid] == status.value("Opening") -> Movement.Close
                    else -> Movement.Open
                }
                else -> Movement.Stop
            }
            applyMovement(service.spec, store, movement, status, currentPosition, targetPosition)
            if (movement != Movement.Stop) {
                delay(3_000)
                status?.let { propertyStatus ->
                    stop?.let { store[service.iid to propertyStatus.iid] = it }
                }
                val destination = when (movement) {
                    Movement.Open -> 100
                    Movement.Close -> 0
                    Movement.Stop -> null
                }
                if (destination != null) {
                    currentPosition?.let { store[service.iid to it.iid] = it.normalizeValue(destination) }
                    targetPosition?.let { store[service.iid to it.iid] = it.normalizeValue(destination) }
                }
            }
        }

        targetPosition?.let { property ->
            service.registerProperty("target-position") { _, store, origin ->
                val target = (origin as? Number)?.toInt() ?: return@registerProperty
                store[service.iid to property.iid] = property.normalizeValue(target)
                val current = (currentPosition?.let { store[service.iid to it.iid] } as? Number)?.toInt() ?: 0
                val movement = if (target > current) Movement.Open else if (target < current) Movement.Close else Movement.Stop
                applyMovement(service.spec, store, movement, status, currentPosition, property)
                if (movement != Movement.Stop) {
                    delay(3_000)
                    currentPosition?.let { store[service.iid to it.iid] = property.normalizeValue(target) }
                    status?.let { propertyStatus -> stop?.let { store[service.iid to propertyStatus.iid] = it } }
                }
            }
        }
    }

    private fun applyMovement(
        service: SpecAtt.Service,
        store: MockStore,
        movement: Movement,
        status: SpecAtt.Property?,
        currentPosition: SpecAtt.Property?,
        targetPosition: SpecAtt.Property?,
    ) {
        val statusDescription = when (movement) {
            Movement.Open -> "Opening"
            Movement.Close -> "Closing"
            Movement.Stop -> "Stop"
        }
        status?.value(statusDescription, "Pause", "Idle")?.let { store[service.iid to status.iid] = it }
        val target = when (movement) {
            Movement.Open -> 100
            Movement.Close -> 0
            Movement.Stop -> null
        }
        if (target != null) targetPosition?.let { store[service.iid to it.iid] = it.normalizeValue(target) }
    }

    private enum class Movement { Open, Close, Stop }
}
