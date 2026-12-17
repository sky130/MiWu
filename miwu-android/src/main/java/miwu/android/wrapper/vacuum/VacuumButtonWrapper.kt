package miwu.android.wrapper.vacuum

import android.content.Context
import miwu.android.databinding.MiotWidgetListButtonBinding
import miwu.android.view.binding.icon
import miwu.android.view.binding.title
import miwu.android.view.binding.updateState
import miwu.android.wrapper.base.MiwuWrapper
import miwu.annotation.Wrapper
import miwu.support.MiwuWidget
import miwu.widget.VacuumButton

@Wrapper(VacuumButton::class)
class VacuumButtonWrapper(context: Context, widget: MiwuWidget<Boolean>) :
    MiwuWrapper<Boolean>(context, widget) {

    private val button = widget as VacuumButton
    private val binding by viewBinding(MiotWidgetListButtonBinding::inflate)
    override val view get() = binding.root
    override val onClickView get() = binding.on

    override fun initWrapper() {
        binding.icon(icon)
        binding.title = descriptionTranslation
    }

    override fun onUpdateValue(value: Boolean) = binding.updateState(value)

    override fun onClick() = button.click()
}
