package miwu.android.wrapper.common

import android.content.Context
import miwu.android.wrapper.base.MiwuLayoutWrapper
import miwu.annotation.Wrapper
import miwu.layout.ChargerLayout

@Wrapper(ChargerLayout::class)
class ChargerLayoutWrapper(context: Context, layout: ChargerLayout) :
    MiwuLayoutWrapper<Unit>(context, layout)
