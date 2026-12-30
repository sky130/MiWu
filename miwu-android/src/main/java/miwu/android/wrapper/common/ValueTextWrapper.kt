package miwu.android.wrapper.common

import android.content.Context
import androidx.core.view.isVisible
import miwu.android.databinding.MiotWidgetTextBinding
import miwu.android.wrapper.base.ViewMiwuWrapper
import miwu.annotation.Wrapper
import miwu.support.MiwuWidget
import miwu.widget.StatusText

@Wrapper(StatusText::class)
class ValueTextWrapper(context: Context, widget: MiwuWidget<Int>) :
    ViewMiwuWrapper<Int>(context, widget) {

    private val binding by viewBinding(MiotWidgetTextBinding::inflate)
    override val view get() = binding.root

    override fun onUpdateValue(value: Int) {
        binding.value.text = valueList.firstOrNull { it.value == value }?.descriptionTranslation ?: "--"
    }

    override fun initWrapper() {
        binding.unit.text = valueUnit
        binding.unit.isVisible = valueUnit.isNotBlank()
        binding.desc.text = descriptionTranslation
    }
}
