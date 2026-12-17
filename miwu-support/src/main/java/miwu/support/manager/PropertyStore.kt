package miwu.support.manager

import kotlinx.coroutines.Job
import miwu.miot.model.spec.SpecAtt
import miwu.support.MiwuWidget

internal typealias PropertyKey = Pair<Int, Int>

internal class PropertyStore(spec: SpecAtt, private val widgets: List<MiwuWidget<*>>) {
    private val properties = buildMap {
        for (service in spec.services) {
            service.properties.orEmpty().forEach { put(service.iid to it.iid, it) }
        }
    }
    private val states = mutableMapOf<PropertyKey, State>()

    private class State {
        var revision = 0L
        var confirmed: Any? = null
        var expected: Any? = null
        var pending: Any? = null
        var published: Any? = null
        var write: Job? = null
    }

    data class Write(val key: PropertyKey, val value: Any, val revision: Long)
    data class Read(val revision: Long, val subscribers: List<MiwuWidget<*>>)
    data class Accepted(val value: Any, val changed: Boolean)

    fun hasActiveControl() = widgets.any { it.isActiveControl }

    @Synchronized
    fun enqueue(key: PropertyKey, transform: (Any?) -> Any?, create: (Write, Job?) -> Job): Job? {
        val property = requireNotNull(properties[key]) { "未找到属性 $key" }
        require("write" in property.access) { "属性 $key 不可写入" }
        val state = states.getOrPut(key, ::State)
        val value = transform(state.pending) ?: return null
        val normalized = property.normalizeValue(value)
        if (state.pending == normalized) return null
        val write = Write(key, normalized, ++state.revision)
        state.pending = write.value
        state.expected = null
        return create(write, state.write).also { state.write = it }
    }

    @Synchronized
    fun preview(write: Write): Any? {
        val state = states.getValue(write.key)
        if (state.revision != write.revision || state.confirmed == null) return null
        return state.change(write.value)
    }

    @Synchronized
    fun complete(write: Write, success: Boolean): Any? {
        val state = states.getValue(write.key)
        if (success) state.confirmed = write.value
        if (state.revision != write.revision) return null
        state.write = null
        state.pending = null
        if (success) state.expected = write.value
        return state.confirmed?.let { state.change(it) }
    }

    @Synchronized
    fun expire(write: Write): Boolean {
        val state = states.getValue(write.key)
        if (state.revision != write.revision || state.expected == null) return false
        state.expected = null
        return true
    }

    fun snapshot(): Map<PropertyKey, Read> {
        // Wrapper 也能补充订阅，每轮只遍历一次组件树。
        val index = mutableMapOf<PropertyKey, MutableList<MiwuWidget<*>>>()
        widgets.forEach { widget ->
            widget.propertyKeys().forEach { key -> index.getOrPut(key, ::mutableListOf).add(widget) }
        }
        return synchronized(this) {
            index.filterKeys { states[it]?.write == null }.mapValues { (key, subscribers) ->
                Read(states[key]?.revision ?: 0, subscribers)
            }
        }
    }

    @Synchronized
    fun accept(key: PropertyKey, read: Read, raw: Any): Accepted? {
        val state = states.getOrPut(key, ::State)
        if (read.revision != state.revision) return null
        val value = properties[key]?.normalizeValue(raw) ?: raw
        if (state.expected != null && state.expected != value) return null
        state.expected = null
        state.confirmed = value
        return Accepted(value, state.change(value) != null)
    }

    private fun State.change(value: Any): Any? {
        if (published == value) return null
        published = value
        return value
    }
}
