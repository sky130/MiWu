package miwu.support.manager

import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import miwu.miot.exception.MiotBusinessException
import miwu.support.manager.MiotDeviceManager.Connection
import miwu.support.manager.PropertyStore.ReadMode

internal class PropertyPoller(
    private val requests: DeviceRequests,
    private val report: (Connection) -> Unit,
) {
    private val refreshes = Channel<Unit>(Channel.CONFLATED)
    private var reading: Job? = null

    fun refresh(mode: Refresh) {
        // 点击后不等旧请求超时。定时到期只排一次刷新，避免同一时刻重复取到旧缓存。
        if (mode == Refresh.Immediate) reading?.cancel()
        refreshes.trySend(Unit)
    }

    suspend fun run(store: PropertyStore) = coroutineScope {
        val health = Health()
        var confirmationOnly = false
        while (true) {
            val read = launch {
                // 定时轮询和主动刷新同时到达时，只取一次完整快照。
                if (refreshes.tryReceive().isSuccess) confirmationOnly = false
                poll(store, confirmationOnly, health)
            }
            reading = read
            read.join()
            reading = null

            val confirming = store.needsFastRead(recovering = health.failures > 0)
            val interval = when {
                confirming -> 500L
                health.failures > 0 -> 1_000L shl health.failures
                health.unchanged >= 5 -> 5_000L
                else -> 1_000L
            }
            val requested = withTimeoutOrNull(interval) { refreshes.receive() } != null
            if (requested || confirming) health.unchanged = 0
            // 两次常规轮询之间只加读待确认属性。
            confirmationOnly = confirming && !confirmationOnly && !requested
        }
    }

    private suspend fun poll(store: PropertyStore, confirmationOnly: Boolean, health: Health) {
        val (reads, total) = store.snapshot(confirmationOnly)
        if (reads.isEmpty()) return
        val result = requests.read(reads.keys)
        val response = result.getOrNull().orEmpty()
        val errors = mutableMapOf<PropertyKey, Throwable>()
        var changed = false
        var currentReads = 0
        for ((key, read) in reads) {
            val property = response[key]
            val value = property?.takeIf { it.code == 0 }?.value
            val accepted = store.accept(key, read, value, property?.updateTime) ?: continue
            currentReads++
            // 命令传播期间暂缺目标值不计为连接失败，整批请求失败仍正常退避。
            if (value == null && (result.isFailure || read.mode == ReadMode.Normal)) {
                errors[key] = result.exceptionOrNull() ?: if (property != null && property.code != 0) {
                    MiotBusinessException(property.code, "读取属性 $key 失败")
                } else IllegalStateException("未返回属性 $key 的值")
            }
            if (accepted.value == null) continue
            if (confirmationOnly && health.failures > 0) refresh(Refresh.AfterRead)
            if (accepted.changed) changed = true
        }
        if (confirmationOnly || currentReads == 0) return
        // 写入时会跳过主属性，不能仅凭辅助属性判断整台设备离线。
        val unavailable = result.isFailure || errors.size == total
        val confirming = reads.values.any { it.mode != ReadMode.Normal }
        health.update(unavailable, errors, changed || store.hasActiveControl, confirming)
    }

    /** 仅依据连续的常规轮询判断连接状态，单项确认失败不代表整台设备离线。 */
    private inner class Health {
        var failures = 0
        var unchanged = 0
        private var previousErrors = emptySet<PropertyKey>()

        fun update(unavailable: Boolean, errors: Map<PropertyKey, Throwable>, changed: Boolean, confirming: Boolean) {
            // 快速确认期间没有实际等待退避间隔，不能把几秒的断网累加成 32 秒退避。
            val limit = if (confirming) 2 else 5
            failures = if (unavailable) (failures + 1).coerceAtMost(limit) else 0
            unchanged = if (unavailable || changed || confirming) 0 else unchanged + 1
            val persistent = errors.filterKeys { it in previousErrors }
            previousErrors = errors.keys
            when {
                failures >= 2 -> report(Connection.Unavailable(errors.values.first()))
                unavailable -> return
                persistent.isNotEmpty() -> report(Connection.Degraded(persistent))
                else -> report(Connection.Online)
            }
        }
    }
}
