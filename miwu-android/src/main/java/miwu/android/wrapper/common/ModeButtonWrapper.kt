package miwu.android.wrapper.common

import android.content.Context
import miwu.android.databinding.MiotWidgetListButtonBinding
import miwu.android.view.binding.updateState
import miwu.android.wrapper.base.MiwuWrapper
import miwu.annotation.Wrapper
import miwu.support.MiwuWidget
import miwu.widget.ModeButton

@Wrapper(ModeButton::class)
class ModeButtonWrapper(context: Context, widget: MiwuWidget<Int>) : MiwuWrapper<Int>(context, widget) {

    private val binding by viewBinding(MiotWidgetListButtonBinding::inflate)
    private val button = widget as ModeButton
    override val view get() = binding.root
    override val onClickView get() = binding.on

    override fun onUpdateValue(value: Int) {
        binding.updateState(value == button.defaultValueOrNull)
    }

    override fun initWrapper() {
        binding.on.setIcon(icon)
        binding.on.isEnabled = button.allowWrite && button.defaultValueOrNull != null
        binding.desc.text = descriptionTranslation
    }

    override fun onClick() = button.select()
}
