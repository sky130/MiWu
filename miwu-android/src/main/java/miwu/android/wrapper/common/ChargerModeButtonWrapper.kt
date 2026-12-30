package miwu.android.wrapper.common

import android.content.Context
import miwu.android.databinding.MiotWidgetListButtonBinding
import miwu.android.view.binding.updateState
import miwu.android.wrapper.base.MiwuWrapper
import miwu.annotation.Wrapper
import miwu.widget.ChargerModeButton

@Wrapper(ChargerModeButton::class)
class ChargerModeButtonWrapper(context: Context, private val button: ChargerModeButton) :
    MiwuWrapper<Int>(context, button) {

    private val binding by viewBinding(MiotWidgetListButtonBinding::inflate)
    override val view get() = binding.root
    override val onClickView get() = binding.on

    override fun onUpdateValue(value: Int) {
        binding.on.isSelected = value == button.defaultValueOrNull
        binding.updateState(binding.on.isSelected)
    }

    override fun initWrapper() {
        binding.on.setIcon(icon)
        binding.on.isEnabled = button.allowWrite && button.defaultValueOrNull != null
        binding.desc.text = descriptionTranslation
        binding.on.contentDescription = descriptionTranslation
    }

    override fun onClick() = button.select()
}
