package miwu.support.manager

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import miwu.miot.model.spec.SpecAtt
import miwu.support.MiwuWidget
import miwu.support.manager.MiotDeviceManager.CommandFailure
import miwu.support.manager.MiotDeviceManager.CommandFailure.Reason

internal typealias PropertyKey = Pair<Int, Int>
internal enum class Refresh { Immediate, AfterRead }

/** 每个属性独立排队。状态和 Widget 在同一个串行调度器上更新，网络请求由 DeviceRequests 切到后台。 */
internal class PropertyStore(
    spec: SpecAtt,
    private val widgets: List<MiwuWidget<*>>,
    private val scope: CoroutineScope,
    private val requests: DeviceRequests,
    private val requestRefresh: (Refresh) -> Unit,
    private val onFailure: (CommandFailure) -> Unit,
) {
    private val properties = buildMap {
        for (service in spec.services) {
            for (property in service.properties.orEmpty()) {
                val key = service.iid to property.iid
                put(key, Property(key, property))
            }
        }
    }
    val hasActiveControl get() = widgets.any { it.isActiveControl }

    fun update(key: PropertyKey, transform: (Any?) -> Any?) {
        scope.launch {
            try {
                requireNotNull(properties[key]) { "未找到属性 $key" }.enqueue(transform)
            } catch (error: IllegalArgumentException) {
                onFailure(CommandFailure.Write(key.first, key.second, error))
            }
        }
    }

    fun needsFastRead(recovering: Boolean) = properties.values.any {
        it.mode == ReadMode.Confirming && (recovering || it.history.needsFastRead)
    }

    enum class ReadMode { Normal, Probing, Confirming, Protected, Expired }
    class Read(val revision: Long, val mode: ReadMode, val subscribers: List<MiwuWidget<*>>)
    data class Snapshot(val reads: Map<PropertyKey, Read>, val total: Int)

    fun snapshot(confirmationOnly: Boolean): Snapshot {
        // Wrapper 可以在初始化之后补充订阅。
        val index = mutableMapOf<PropertyKey, MutableList<MiwuWidget<*>>>()
        for (widget in widgets) {
            for (key in widget.propertyKeys()) {
                if (properties[key]?.readable == true) index.getOrPut(key, ::mutableListOf).add(widget)
            }
        }
        for ((key, property) in properties) {
            if (property.history.expected != null || property.mode == ReadMode.Probing) {
                index.getOrPut(key, ::mutableListOf)
            }
        }
        val reads = buildMap {
            for ((key, subscribers) in index) {
                val property = properties.getValue(key)
                val mode = property.mode ?: continue
                if (confirmationOnly && mode != ReadMode.Confirming) continue
                put(key, Read(property.revision, mode, subscribers))
            }
        }
        return Snapshot(reads, index.size)
    }

    /** 过期请求不参与属性更新，也不计入连接质量。 */
    fun accept(key: PropertyKey, read: Read, raw: Any?, updateTime: Long?): Reading? {
        val property = properties.getValue(key)
        if (property.revision != read.revision) return null
        if (read.mode == ReadMode.Probing) {
            property.checkPower(raw, updateTime)
            return Reading.Pending
        }
        val reading = property.history.accept(raw, updateTime, read.mode)
        reading.uncertainty?.let {
            onFailure(CommandFailure.Write(key.first, key.second, it, Reason.Unconfirmed))
        }
        reading.value?.let { value ->
            read.subscribers.forEach { it.dispatchProperty(key.first, key.second, value) }
        }
        return reading
    }

    private class Write(val value: Any) {
        lateinit var request: Job
        var probing = false
        var observedAt: Long? = null
    }

    private inner class Property(val key: PropertyKey, val spec: SpecAtt.Property) {
        val readable = "read" in spec.access
        val history = PropertyReadback(spec)
        var revision = 0L
        private val queue = ArrayDeque<Any>()
        private var active: Write? = null
        private var timer: Job? = null
        private var scheduled = false
        val mode: ReadMode? get() = when {
            active?.probing == true -> ReadMode.Probing
            active != null || queue.isNotEmpty() -> null
            else -> history.mode
        }

        fun enqueue(transform: (Any?) -> Any?) {
            require("write" in spec.access) { "属性 $key 不可写入" }
            val pending = queue.lastOrNull() ?: active?.value
            val value = transform(pending ?: history.expected)?.let(spec::normalizeValue) ?: return
            require(spec.format != "bool" || value is Boolean) { "开关值无效" }
            if (value == pending) return

            revision++
            if (history.isPower) queue.clear()
            queue.addLast(value)
            // 同一轮尚未分发的点击只预览最后的目标。
            if (scheduled) return
            scheduled = true
            scope.launch {
                scheduled = false
                val target = queue.lastOrNull() ?: return@launch
                history.preview(target)?.let(::publish)
                val write = active ?: return@launch sendNext()
                if (write.probing && write.value != target) requestRefresh(Refresh.Immediate)
            }
        }

        private fun sendNext() {
            timer?.cancel()
            val write = Write(queue.removeFirst())
            active = write
            if (history.canProbe(write.value)) {
                timer = scope.launch {
                    delay(PROBE_DELAY)
                    write.probing = true
                    requestRefresh(Refresh.Immediate)
                }
            }
            write.request = scope.launch {
                val result = requests.write(key, write.value)
                if (active === write) complete(write, result)
            }
        }

        /** 慢回执时，只有反向操作正在排队才提前结束等待，避免漏掉明确拒绝。 */
        fun checkPower(raw: Any?, time: Long?) {
            val write = active ?: return
            val reversing = queue.isNotEmpty() && queue.last() != write.value
            if (!history.matchesPower(write.value, raw, time, reversing)) return
            if (time != null && time > (write.observedAt ?: 0)) write.observedAt = time
            if (!reversing) return
            write.request.cancel()
            history.confirmPower(write.value, write.observedAt)
            sendNext()
        }

        private fun complete(write: Write, result: WriteResult) {
            timer?.cancel()
            active = null
            revision++
            if (result !is WriteResult.Rejected) {
                when {
                    write.observedAt != null -> history.confirmPower(write.value, write.observedAt)
                    readable -> history.expect(write.value, (result as? WriteResult.Unknown)?.cause)
                }
                if (history.isPower && queue.lastOrNull() == write.value) queue.clear()
            }
            // 旧命令只能推进队列，不能撤销新目标或发出过期的错误。
            if (queue.isNotEmpty()) {
                if (!scheduled) sendNext()
                return
            }

            when (result) {
                is WriteResult.Rejected -> {
                    history.rollback()?.let(::publish)
                    onFailure(CommandFailure.Write(key.first, key.second, result.cause))
                }
                is WriteResult.Unknown -> if (!readable) {
                    onFailure(CommandFailure.Write(key.first, key.second, result.cause, Reason.Unconfirmed))
                }
                WriteResult.Accepted -> Unit
            }
            if (history.needsProtection || history.expected != null) scheduleConfirmation()
            requestRefresh(Refresh.Immediate)
        }

        private fun scheduleConfirmation() {
            timer = scope.launch {
                delay(CONFIRMATION_TIMEOUT)
                if (history.needsProtection) {
                    history.advance(ReadMode.Protected)
                    requestRefresh(Refresh.AfterRead)
                    delay(POWER_PROTECTION - CONFIRMATION_TIMEOUT)
                }
                if (!history.advance(ReadMode.Expired)) return@launch
                revision++
                requestRefresh(Refresh.AfterRead)
            }
        }

        private fun publish(value: Any) {
            widgets.forEach { it.dispatchProperty(key.first, key.second, value) }
        }
    }

    private companion object {
        const val PROBE_DELAY = 500L
        const val CONFIRMATION_TIMEOUT = 5_000L
        const val POWER_PROTECTION = 30_000L
    }
}
