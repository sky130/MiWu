package miwu.android.wrapper.common

import android.content.Context
import miwu.android.databinding.MiotWidgetSeekbarBinding
import miwu.android.wrapper.base.SeekbarWrapper
import miwu.annotation.Wrapper
import miwu.support.MiwuWidget
import miwu.widget.IntSeekbar

@Wrapper(IntSeekbar::class)
class IntSeekbarWrapper(context: Context, widget: MiwuWidget<Int>) : SeekbarWrapper(context, widget) {
    private val binding by viewBinding(MiotWidgetSeekbarBinding::inflate)
    override val view get() = binding.root
    override val seekbar get() = binding.seekbar

    override fun initWrapper() {
        super.initWrapper()
        binding.icon.setIcon(icon)
    }
}
