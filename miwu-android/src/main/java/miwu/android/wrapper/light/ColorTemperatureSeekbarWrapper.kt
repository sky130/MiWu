package miwu.android.wrapper.light

import android.content.Context
import miwu.android.databinding.MiotWidgetColorTemperatureSeekbarBinding
import miwu.android.wrapper.base.SeekbarWrapper
import miwu.annotation.Wrapper
import miwu.support.MiwuWidget
import miwu.widget.ColorTemperatureSeekbar

@Wrapper(ColorTemperatureSeekbar::class)
class ColorTemperatureSeekbarWrapper(context: Context, widget: MiwuWidget<Int>) : SeekbarWrapper(context, widget) {
    private val binding by viewBinding(MiotWidgetColorTemperatureSeekbarBinding::inflate)
    override val view get() = binding.root
    override val seekbar get() = binding.seekbar
}
