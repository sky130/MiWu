package miwu.android.wrapper.common

import android.content.Context
import miwu.android.wrapper.base.ViewMiwuWrapper
import miwu.annotation.Wrapper
import miwu.support.unit.ValueUnit
import miwu.widget.NumberValueController
import miwu.widget.NumericControl
import miwu.android.databinding.MiotWidgetIntValueControllerBinding as Binding

@Wrapper(NumberValueController::class)
class NumberValueControllerWrapper(context: Context, widget: NumberValueController) :
    NumericControlWrapper<Number>(context, widget)

abstract class NumericControlWrapper<T : Number>(context: Context, private val controller: NumericControl<T>) :
    ViewMiwuWrapper<T>(context, controller) {

    private val binding by viewBinding(Binding::inflate)

    override val view get() = binding.root

    override fun onUpdateValue(value: T) {
        binding.num.text = value.toString().removeSuffix(".0")
        binding.up.isEnabled = controller.canIncrease
        binding.down.isEnabled = controller.canDecrease
    }

    override fun initWrapper() {
        binding.apply {
            num.text = "-"
            down.isEnabled = false
            up.isEnabled = false
            down.onClick { controller.decrease() }
            up.onClick { controller.increase() }
            unit.text = when (valueOriginUnit) {
                ValueUnit.Celsius -> "°"
                else -> valueUnit
            }
        }
    }

    fun Double.plus() = controller.offset(this, 1)?.toDouble() ?: this

    fun Double.subtract() = controller.offset(this, -1)?.toDouble() ?: this
}
