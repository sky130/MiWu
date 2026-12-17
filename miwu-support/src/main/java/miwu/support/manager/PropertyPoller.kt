package miwu.support.manager

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import miwu.miot.client.MiotDeviceClient
import miwu.miot.exception.MiotBusinessException
import miwu.miot.model.miot.MiotDevice
import miwu.support.manager.MiotDeviceManager.Connection

internal class PropertyPoller(
    private val dispatcher: CoroutineDispatcher,
    private val client: MiotDeviceClient,
    private val device: MiotDevice,
    private val store: PropertyStore,
    private val report: (Connection) -> Unit,
) {
    private val refresh = Channel<Unit>(Channel.CONFLATED)

    fun refresh() {
        refresh.trySend(Unit)
    }

    suspend fun run() {
        var unchanged = 0
        var failures = 0
        refresh.tryReceive()
        while (true) {
            currentCoroutineContext().ensureActive()
            val outcome = poll()
            failures = if (outcome == Outcome.Failed) (failures + 1).coerceAtMost(5) else 0
            unchanged = if (outcome == Outcome.Unchanged) unchanged + 1 else 0
            val interval = when {
                failures > 0 -> 1_000L shl failures
                unchanged >= 5 -> 5_000L
                else -> 1_000L
            }
            if (withTimeoutOrNull(interval) { refresh.receive() } != null) {
                failures = 0
                unchanged = 0
            }
        }
    }

    private enum class Outcome { Changed, Unchanged, Failed }

    private suspend fun poll(): Outcome {
        val reads = store.snapshot()
        if (reads.isEmpty()) return Outcome.Unchanged
        val response = deviceRequest {
            client.get(device, reads.keys.toTypedArray()).getOrThrow().result
        }.getOrElse {
            report(Connection.Unavailable(it))
            return Outcome.Failed
        }.associateBy { it.siid to it.piid }
        return withContext(dispatcher) {
            val errors = mutableMapOf<PropertyKey, Throwable>()
            var changed = false
            for ((key, read) in reads) {
                ensureActive()
                val property = response[key]
                if (property == null || property.code != 0 || property.value == null) {
                    errors[key] = if (property != null && property.code != 0) {
                        MiotBusinessException(property.code, "读取属性 $key 失败")
                    } else IllegalStateException("未返回属性 $key 的值")
                    continue
                }
                val accepted = store.accept(key, read, requireNotNull(property.value)) ?: continue
                if (accepted.changed) changed = true
                read.subscribers.forEach { it.dispatchProperty(key.first, key.second, accepted.value) }
            }
            report(if (errors.isEmpty()) Connection.Online else Connection.Degraded(errors))
            when {
                errors.size == reads.size -> Outcome.Failed
                changed || store.hasActiveControl() -> Outcome.Changed
                else -> Outcome.Unchanged
            }
        }
    }
}
