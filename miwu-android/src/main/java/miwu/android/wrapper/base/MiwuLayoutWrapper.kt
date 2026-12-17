package miwu.android.wrapper.base

import android.content.Context
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import androidx.viewbinding.ViewBinding
import miwu.android.databinding.MiotLayoutWrapperBinding
import miwu.support.MiwuLayout
import miwu.support.MiwuWidget
import miwu.support.generated.wrapper.WrapperRegistry

abstract class MiwuLayoutWrapper<T>(context: Context, widget: MiwuWidget<T>) :
    ViewMiwuWrapper<T>(context, widget) {
    private val binding by viewBinding(MiotLayoutWrapperBinding::inflate)
    private val layout = widget as MiwuLayout<T>
    private val childWrappers = mutableListOf<ViewMiwuWrapper<*>>()
    override val view get() = binding.root

    override fun initWrapper() {
        layout.children.forEach { (name, child) ->
            val wrapper = WrapperRegistry.create(context, child)
            if (wrapper == null) {
                Log.w("MiwuLayoutWrapper", "No wrapper for ${layout::class.simpleName} child $name (${child::class.simpleName})")
                return@forEach
            }
            childWrappers.add(wrapper)
            addView(wrapper.view)
            wrapper.init()
        }
    }

    override fun onUpdateValue(value: T) = Unit

    override fun onRecycler() {
        super.onRecycler()
        childWrappers.forEach { it.recycler() }
        childWrappers.clear()
        binding.root.clear()
    }

    @WrapperFun
    protected inline fun <reified VB : ViewBinding> view(
        crossinline inflate: (LayoutInflater) -> VB,
        block: VB.() -> Unit
    ): VB = inflate(LayoutInflater.from(context)).apply {
        block()
        addView(root)
    }

    @WrapperFun
    fun addView(content: View) {
        binding.root.add(content)
    }
}
