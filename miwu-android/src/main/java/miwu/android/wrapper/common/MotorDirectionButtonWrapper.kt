package miwu.android.wrapper.common

import android.content.Context
import miwu.android.databinding.MiotWidgetListButtonBinding
import miwu.android.view.binding.icon
import miwu.android.view.binding.title
import miwu.android.view.binding.updateState
import miwu.android.wrapper.base.MiwuWrapper
import miwu.annotation.Wrapper
import miwu.support.MiwuWidget
import miwu.widget.MotorDirectionButton

@Wrapper(MotorDirectionButton::class)
class MotorDirectionButtonWrapper(context: Context, widget: MiwuWidget<Boolean>) :
    MiwuWrapper<Boolean>(context, widget) {

    private val button = widget as MotorDirectionButton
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
