package miwu.android.wrapper.fan

import android.content.Context
import miwu.android.databinding.MiotWidgetFanLevelBinding
import miwu.android.wrapper.base.ViewMiwuWrapper
import miwu.annotation.Wrapper
import miwu.widget.FanLevelController

@Wrapper(FanLevelController::class)
class FanLevelControllerWrapper(context: Context, private val controller: FanLevelController) :
    ViewMiwuWrapper<Int>(context, controller) {

    private val binding by viewBinding(MiotWidgetFanLevelBinding::inflate)
    override val view get() = binding.root

    override fun initWrapper() {
        binding.num.text = "-"
        binding.numLarge.text = controller.maxLevel?.toString() ?: "-"
        binding.plus.isEnabled = false
        binding.minus.isEnabled = false
        binding.plus.onClick { controller.increase() }
        binding.minus.onClick { controller.decrease() }
    }

    override fun onUpdateValue(value: Int) {
        binding.num.text = value.toString()
        binding.plus.isEnabled = controller.canIncrease
        binding.minus.isEnabled = controller.canDecrease
    }
}
