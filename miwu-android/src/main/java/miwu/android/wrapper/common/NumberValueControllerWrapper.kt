package miwu.android.wrapper.common

import android.content.Context
import miwu.android.R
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
    private val unit by lazy { if (valueOriginUnit == ValueUnit.Celsius) "°" else valueUnit }

    override val view get() = binding.root

    override fun onUpdateValue(value: T) {
        binding.num.text = value.toString().removeSuffix(".0") + unit
        binding.up.isEnabled = controller.canIncrease
        binding.down.isEnabled = controller.canDecrease
    }

    override fun initWrapper() {
        binding.apply {
            showLabel(descriptionTranslation)
            down.onClick { controller.decrease() }
            up.onClick { controller.increase() }
        }
    }

    fun Double.plus() = controller.offset(this, 1)?.toDouble() ?: this

    fun Double.subtract() = controller.offset(this, -1)?.toDouble() ?: this
}

internal fun Binding.showLabel(label: String) {
    num.text = "--"
    desc.text = label
    down.isEnabled = false
    up.isEnabled = false
    down.contentDescription = root.context.getString(R.string.decrease_value, label)
    up.contentDescription = root.context.getString(R.string.increase_value, label)
}
