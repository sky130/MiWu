package miwu.android.wrapper.base

import android.content.Context
import miwu.support.MiwuWidget

abstract class MiwuActionWrapper(context: Context, widget: MiwuWidget<Unit>) :
    MiwuWrapper<Unit>(context, widget) {

    override fun onUpdateValue(value: Unit) = Unit

}
