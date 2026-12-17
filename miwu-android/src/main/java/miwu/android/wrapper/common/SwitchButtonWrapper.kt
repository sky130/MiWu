package miwu.android.wrapper.common

import android.content.Context
import miwu.android.databinding.MiotWidgetListButtonBinding
import miwu.android.view.binding.updateState
import miwu.android.wrapper.base.MiwuWrapper
import miwu.annotation.Wrapper
import miwu.support.MiwuWidget
import miwu.widget.SwitchButton

@Wrapper(SwitchButton::class)
class SwitchButtonWrapper(context: Context, widget: MiwuWidget<Boolean>) :
    MiwuWrapper<Boolean>(context, widget) {

    private val binding by viewBinding(MiotWidgetListButtonBinding::inflate)
    private val control = widget as SwitchButton

    override val view get() = binding.root
    override val onClickView get() = binding.on

    override fun onUpdateValue(value: Boolean) {
        binding.updateState(value)
        binding.on.isEnabled = control.canToggle
    }

    override fun initWrapper() {
        binding.desc.text = descriptionTranslation.ifBlank { "开关" }
        binding.on.isEnabled = false
    }

    override fun onClick() = control.toggle()
}
