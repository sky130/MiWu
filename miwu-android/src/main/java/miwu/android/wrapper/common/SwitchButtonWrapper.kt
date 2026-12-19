package miwu.android.wrapper.common

import android.content.Context
import miwu.android.databinding.MiotWidgetListButtonBinding
import miwu.android.view.binding.updateState
import miwu.android.wrapper.base.MiwuWrapper
import miwu.annotation.Wrapper
import miwu.widget.PowerSwitchButton
import miwu.widget.SwitchButton

@Wrapper(SwitchButton::class)
open class SwitchButtonWrapper(context: Context, private val control: SwitchButton) :
    MiwuWrapper<Boolean>(context, control) {

    protected val binding by viewBinding(MiotWidgetListButtonBinding::inflate)

    override val view get() = binding.root
    override val onClickView get() = binding.on

    override fun onUpdateValue(value: Boolean) {
        binding.updateState(value)
        binding.on.isEnabled = control.canToggle
    }

    override fun initWrapper() {
        binding.desc.text = control.title.ifBlank { "开关" }
        binding.on.isEnabled = false
    }

    override fun onClick() = control.toggle()
}

@Wrapper(PowerSwitchButton::class)
class PowerSwitchButtonWrapper(context: Context, control: PowerSwitchButton) :
    SwitchButtonWrapper(context, control) {
    override fun initWrapper() {
        super.initWrapper()
        binding.on.setIcon(icon)
        binding.on.contentDescription = binding.desc.text
    }
}
