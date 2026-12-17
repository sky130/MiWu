package miwu.android.wrapper.common

import android.content.Context
import miwu.android.databinding.MiotWidgetListButtonBinding
import miwu.android.view.binding.updateState
import miwu.android.wrapper.base.MiwuWrapper
import miwu.annotation.Wrapper
import miwu.widget.SwitchButton

@Wrapper(SwitchButton::class)
class SwitchButtonWrapper(context: Context, private val control: SwitchButton) :
    MiwuWrapper<Boolean>(context, control) {

    private val binding by viewBinding(MiotWidgetListButtonBinding::inflate)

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
