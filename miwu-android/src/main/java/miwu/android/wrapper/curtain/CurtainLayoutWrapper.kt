package miwu.android.wrapper.curtain

import android.content.Context
import miwu.android.wrapper.base.MiwuLayoutWrapper
import miwu.annotation.Wrapper
import miwu.layout.CurtainLayout
import miwu.support.MiwuWidget

@Wrapper(CurtainLayout::class)
class CurtainLayoutWrapper(context: Context, widget: MiwuWidget<Int>) :
    MiwuLayoutWrapper<Int>(context, widget)
