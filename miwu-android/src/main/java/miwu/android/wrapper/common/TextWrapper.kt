package miwu.android.wrapper.common

import android.content.Context
import miwu.android.databinding.MiotWidgetTextBinding
import miwu.android.wrapper.base.ViewMiwuWrapper
import miwu.annotation.Wrapper
import miwu.support.MiwuWidget
import miwu.support.unit.ValueUnit
import miwu.widget.Text

@Wrapper(Text::class)
open class TextWrapper(context: Context, widget: MiwuWidget<String>) :
    ViewMiwuWrapper<String>(context, widget) {

    private val binding by viewBinding(MiotWidgetTextBinding::inflate)
    override val view get() = binding.root
    protected open val label get() = descriptionTranslation.ifBlank { description }

    override fun onUpdateValue(value: String) {
        binding.value.text = value
    }

    override fun initWrapper() {
        binding.value.text = "--"
        binding.unit.text = if (valueList.isEmpty()) valueUnit.ifBlank { ValueUnit.fromProperty(propertyName) } else ""
        binding.desc.text = label
    }
}
