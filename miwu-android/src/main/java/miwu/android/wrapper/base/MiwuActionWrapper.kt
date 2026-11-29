package miwu.android.wrapper.base

import android.content.Context
import android.view.View
import miwu.support.MiwuWidget

abstract class MiwuActionWrapper(context: Context, widget: MiwuWidget<Unit>) :
    ViewMiwuWrapper<Unit>(context, widget) {

    open val onClickView: View get() = view

    override fun onInitialized() {
        onClickView.setOnClickListener {
            onClick()
        }
    }

    override fun onRecycler() {
        onClickView.setOnClickListener(null)
        super.onRecycler()
    }

    open fun onClick() {}

    override fun onUpdateValue(siid: Int, piid: Int, value: Any) {
        propertyListenerList[siid to piid]?.apply { second.invoke(first, value) }
    }

    override fun onUpdateValue(value: Unit) = Unit

}
