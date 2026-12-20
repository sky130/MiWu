package miwu.android.wrapper.common

import android.content.Context
import android.graphics.Rect
import android.widget.TextView
import androidx.core.view.doOnLayout
import androidx.core.view.isGone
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
        binding.showValue(value.toString().removeSuffix(".0") + unit)
        binding.up.isEnabled = controller.canIncrease
        binding.down.isEnabled = controller.canDecrease
    }

    override fun initWrapper() {
        binding.apply {
            desc.text = controller.controlLabel
            desc.isGone = propertyName == "target-temperature" && unit.isNotEmpty() &&
                controller.controlLabel == translateHelper.translate("temperature")
            showValue("--")
            down.isEnabled = false
            up.isEnabled = false
            down.contentDescription = context.getString(R.string.decrease_value, descriptionTranslation)
            up.contentDescription = context.getString(R.string.increase_value, descriptionTranslation)
            down.onClick { controller.decrease() }
            up.onClick { controller.increase() }
        }
    }

    fun Double.plus() = controller.offset(this, 1)?.toDouble() ?: this

    fun Double.subtract() = controller.offset(this, -1)?.toDouble() ?: this
}

private fun Binding.showValue(value: String) {
    num.text = value
    if (desc.isGone) num.contentDescription = "${desc.text} $value"
    root.doOnLayout {
        // 数字与中文的字体留白不同，按实际字形居中并控制行间距。
        val number = num.textBounds()
        if (desc.isGone) {
            num.translationY = root.height / 2f - number.exactCenterY()
            return@doOnLayout
        }
        val label = desc.textBounds()
        val gap = root.resources.getDimensionPixelSize(R.dimen.miot_numeric_label_gap)
        val offset = root.resources.getDimensionPixelSize(R.dimen.miot_numeric_content_offset)
        val top = (root.height - number.height() - gap - label.height()) / 2 + offset
        num.translationY = (top - number.top).toFloat()
        desc.translationY = (top + number.height() + gap - label.top).toFloat()
    }
}

private fun TextView.textBounds() = Rect().also {
    paint.getTextBounds(text.toString(), 0, text.length, it)
    it.offset(0, top + baseline)
}
