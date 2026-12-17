package miwu.support

import miwu.support.manager.MiotDeviceManager
import java.util.Collections

/** 绑定并协调一组子 Widget。 */
abstract class MiwuLayout<T> : MiwuWidget<T>() {
    final override val isMultiAttribute = true

    private val childWidgets = linkedMapOf<String, MiwuWidget<*>>()
    val children: Map<String, MiwuWidget<*>> = Collections.unmodifiableMap(childWidgets)

    fun child(name: String): MiwuWidget<*>? = children[name]

    inline fun <reified W : MiwuWidget<*>> childAs(name: String): W? = child(name) as? W

    internal override val isActiveControl get() = children.values.any { it.isActiveControl }

    internal fun attachChild(name: String, widget: MiwuWidget<*>) {
        require(name !in childWidgets) { "子组件名称重复：$name" }
        childWidgets[name] = widget
    }

    final override fun bind(manager: MiotDeviceManager) {
        super.bind(manager)
        children.values.forEach { it.bind(manager) }
    }

    internal final override fun initialize() {
        super.initialize()
        children.values.forEach { it.initialize() }
    }

    final override fun recycler() {
        super.recycler()
        children.values.forEach { it.recycler() }
    }

    internal final override fun propertyKeys(): Set<Pair<Int, Int>> = buildSet {
        addAll(super.propertyKeys())
        children.values.forEach { addAll(it.propertyKeys()) }
    }

    internal final override fun dispatchProperty(siid: Int, piid: Int, value: Any) {
        super.dispatchProperty(siid, piid, value)
        children.values.forEach { it.dispatchProperty(siid, piid, value) }
    }

    internal final override fun dispatchAction(siid: Int, aiid: Int, output: Any?) {
        super.dispatchAction(siid, aiid, output)
        children.values.forEach { it.dispatchAction(siid, aiid, output) }
    }
}
