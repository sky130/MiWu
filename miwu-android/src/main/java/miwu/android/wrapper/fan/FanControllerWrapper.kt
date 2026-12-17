package miwu.android.wrapper.fan

import android.content.Context
import miwu.android.databinding.MiotWidgetSeekbarBinding
import miwu.android.wrapper.base.SeekbarWrapper
import miwu.annotation.Wrapper
import miwu.support.MiwuWidget
import miwu.widget.FanController

@Wrapper(FanController::class)
class FanControllerWrapper(context: Context, widget: MiwuWidget<Int>) : SeekbarWrapper(context, widget) {
    private val binding by viewBinding(MiotWidgetSeekbarBinding::inflate)
    override val view get() = binding.root
    override val seekbar get() = binding.seekbar

    override fun initWrapper() {
        super.initWrapper()
        binding.icon.setIcon(icon)
    }
}
