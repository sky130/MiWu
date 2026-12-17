package miwu.android.wrapper.common

import android.content.Context
import miwu.android.databinding.MiotWidgetListButtonBinding
import miwu.android.view.binding.icon
import miwu.android.view.binding.title
import miwu.android.view.binding.updateState
import miwu.android.wrapper.base.MiwuWrapper
import miwu.annotation.Wrapper
import miwu.widget.MotorDirectionButton

@Wrapper(MotorDirectionButton::class)
class MotorDirectionButtonWrapper(context: Context, private val button: MotorDirectionButton) :
    MiwuWrapper<Boolean>(context, button) {

    private val binding by viewBinding(MiotWidgetListButtonBinding::inflate)
    override val view get() = binding.root
    override val onClickView get() = binding.on

    override fun initWrapper() {
        binding.title = button.title
        binding.icon(icon)
        binding.on.isEnabled = button.canControl
    }

    override fun onUpdateValue(value: Boolean) {
        binding.updateState(value)
        binding.on.isEnabled = button.canControl
    }

    override fun onClick() = button.click()
}
