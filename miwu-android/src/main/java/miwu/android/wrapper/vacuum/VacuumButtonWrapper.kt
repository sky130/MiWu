package miwu.android.wrapper.vacuum

import android.content.Context
import miwu.android.R
import miwu.android.databinding.MiotWidgetListButtonBinding
import miwu.android.view.binding.icon
import miwu.android.view.binding.title
import miwu.android.view.binding.updateState
import miwu.android.wrapper.base.MiwuWrapper
import miwu.annotation.Wrapper
import miwu.widget.VacuumButton

@Wrapper(VacuumButton::class)
class VacuumButtonWrapper(context: Context, private val button: VacuumButton) :
    MiwuWrapper<Boolean>(context, button) {

    private val binding by viewBinding(MiotWidgetListButtonBinding::inflate)
    override val view get() = binding.root
    override val onClickView get() = binding.on

    override fun initWrapper() {
        binding.icon(icon)
        binding.title = context.getString(when (actionName) {
            "pause-sweeping" -> R.string.vacuum_pause_sweeping
            "stop-sweeping" -> R.string.vacuum_stop_sweeping
            "start-charge", "stop-and-gocharge" -> R.string.vacuum_return_to_dock
            else -> R.string.vacuum_start_sweeping
        })
        binding.on.contentDescription = binding.title
    }

    override fun onUpdateValue(value: Boolean) = binding.updateState(value)

    override fun onClick() = button.click()
}
