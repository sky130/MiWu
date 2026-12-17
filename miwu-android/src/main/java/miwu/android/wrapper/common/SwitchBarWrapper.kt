package miwu.android.wrapper.common

import android.content.Context
import androidx.core.view.isVisible
import miwu.android.R
import miwu.android.databinding.MiotWidgetSwitchBarBinding
import miwu.android.wrapper.base.MiwuWrapper
import miwu.annotation.Wrapper
import miwu.support.MiwuWidget
import miwu.widget.SwitchBar

@Wrapper(SwitchBar::class)
class SwitchBarWrapper(context: Context, widget: MiwuWidget<Boolean>) :
    MiwuWrapper<Boolean>(context, widget) {
    override val view get() = binding.root
    private val binding by viewBinding(MiotWidgetSwitchBarBinding::inflate)
    private val control = widget as SwitchBar

    override fun onUpdateValue(value: Boolean) {
        binding.img.setBackgroundResource(if (value) R.drawable.bg_switch_button_on else R.drawable.bg_switch_button_off)
        binding.title.text = if (value) "关闭" else "开启"
        onClickView.isEnabled = control.canToggle
    }

    override fun initWrapper() {
        if (deviceType != "light") {
            with(binding.subTitle) {
                text = descriptionTranslation
                isVisible = true
            }
        }
        binding.img.setIcon(icon)
        onClickView.isEnabled = false
    }

    override fun onClick() = control.toggle()
}
