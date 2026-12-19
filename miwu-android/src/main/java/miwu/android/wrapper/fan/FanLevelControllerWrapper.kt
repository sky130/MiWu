package miwu.android.wrapper.fan

import android.content.Context
import miwu.android.databinding.MiotWidgetIntValueControllerBinding
import miwu.android.wrapper.base.ViewMiwuWrapper
import miwu.android.wrapper.common.showLabel
import miwu.annotation.Wrapper
import miwu.widget.FanLevelController

@Wrapper(FanLevelController::class)
class FanLevelControllerWrapper(context: Context, private val controller: FanLevelController) :
    ViewMiwuWrapper<Int>(context, controller) {

    private val binding by viewBinding(MiotWidgetIntValueControllerBinding::inflate)
    override val view get() = binding.root

    override fun initWrapper() {
        binding.showLabel(descriptionTranslation)
        binding.up.onClick { controller.increase() }
        binding.down.onClick { controller.decrease() }
    }

    override fun onUpdateValue(value: Int) {
        binding.num.text = valueListOfOrNull(value)?.descriptionTranslation
            ?.takeIf { it.isNotBlank() } ?: value.toString()
        binding.up.isEnabled = controller.canIncrease
        binding.down.isEnabled = controller.canDecrease
    }
}
