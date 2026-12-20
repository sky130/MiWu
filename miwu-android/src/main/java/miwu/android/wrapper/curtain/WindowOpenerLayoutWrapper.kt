package miwu.android.wrapper.curtain

import android.content.Context
import miwu.android.R
import miwu.android.databinding.MiotWidgetListButtonBinding
import miwu.android.view.binding.title
import miwu.android.wrapper.base.MiwuLayoutWrapper
import miwu.annotation.Wrapper
import miwu.layout.WindowOpenerLayout

@Wrapper(WindowOpenerLayout::class)
class WindowOpenerLayoutWrapper(context: Context, private val controls: WindowOpenerLayout) :
    MiwuLayoutWrapper<Int>(context, controls) {

    override fun initWrapper() {
        val pause = controls.pauseTitle ?: return
        controls.hangingOpenTitle?.let { button(it, R.drawable.ic_curtain_open, controls::openHanging) }
        super.initWrapper()
        button(pause, R.drawable.ic_pause_round, controls::pause)
    }

    private fun button(label: String, icon: Int, click: () -> Unit) {
        view(MiotWidgetListButtonBinding::inflate) {
            title = label
            on.contentDescription = label
            on.setImageResource(icon)
            on.onClick { click() }
        }
    }
}
