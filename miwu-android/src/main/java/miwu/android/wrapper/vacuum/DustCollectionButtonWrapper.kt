package miwu.android.wrapper.vacuum

import android.content.Context
import miwu.android.databinding.MiotWidgetListButtonBinding
import miwu.android.view.binding.icon
import miwu.android.view.binding.title
import miwu.android.view.binding.updateState
import miwu.android.wrapper.base.MiwuWrapper
import miwu.annotation.Wrapper
import miwu.widget.DustCollectionButton

@Wrapper(DustCollectionButton::class)
class DustCollectionButtonWrapper(context: Context, private val button: DustCollectionButton) :
    MiwuWrapper<Boolean>(context, button) {
    private val binding by viewBinding(MiotWidgetListButtonBinding::inflate)
    override val view get() = binding.root
    override val onClickView get() = binding.on

    override fun initWrapper() {
        binding.icon(icon)
        updateButton()
    }

    override fun onUpdateValue(value: Boolean) {
        binding.updateState(value)
        updateButton()
    }

    private fun updateButton() {
        binding.title = button.title
        binding.on.contentDescription = button.title
        binding.on.isEnabled = button.canPress
    }

    override fun onClick() = button.press()
}
