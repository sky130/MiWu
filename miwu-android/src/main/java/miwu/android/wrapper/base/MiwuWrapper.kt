package miwu.android.wrapper.base

import android.content.Context
import android.view.View
import miwu.support.MiwuWidget

abstract class MiwuWrapper<T>(context: Context, widget: MiwuWidget<T>) :
    ViewMiwuWrapper<T>(context, widget) {

    open val onClickView: View get() = view

    override fun onInitialized() {
        onClickView.onClick { this@MiwuWrapper.onClick() }
    }

    open fun onClick() {}
}
