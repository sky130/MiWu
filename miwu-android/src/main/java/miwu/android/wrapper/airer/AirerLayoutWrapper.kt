package miwu.android.wrapper.airer

import android.content.Context
import miwu.android.wrapper.base.MiwuLayoutWrapper
import miwu.annotation.Wrapper
import miwu.layout.AirerLayout
import miwu.support.MiwuWidget

@Wrapper(AirerLayout::class)
class AirerLayoutWrapper(context: Context, widget: MiwuWidget<Int>) :
    MiwuLayoutWrapper<Int>(context, widget)
