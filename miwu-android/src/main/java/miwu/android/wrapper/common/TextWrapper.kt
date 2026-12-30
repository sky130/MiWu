package miwu.android.wrapper.common

import android.content.Context
import android.view.LayoutInflater
import android.widget.TextView
import androidx.core.view.isVisible
import miwu.android.R
import miwu.android.wrapper.base.ViewMiwuWrapper
import miwu.annotation.Wrapper
import miwu.support.MiwuWidget
import miwu.support.unit.ValueUnit
import miwu.widget.Text

@Wrapper(Text::class)
open class TextWrapper(context: Context, widget: MiwuWidget<String>) :
    ViewMiwuWrapper<String>(context, widget) {

    // 传感器以读数为主。带控制的设备先显示操作，再用单行补充环境和电量。
    open val secondary: Boolean get() = when (deviceType) {
        "air-purifier", "air-fresh" -> serviceName == "environment"
        "vacuum", "vacuum-cleaner" -> serviceName == "battery"
        "outlet" -> serviceName == "power-consumption"
        "curtain", "window-opener" -> propertyName == "current-position"
        else -> false
    }
    override val view by lazy {
        val layout = if (secondary) R.layout.miot_widget_reading_row else R.layout.miot_widget_text
        LayoutInflater.from(context).inflate(layout, null)
    }
    private val valueView by lazy { view.findViewById<TextView>(R.id.value) }
    protected open val label get() = descriptionTranslation.ifBlank { description }

    override fun onUpdateValue(value: String) {
        valueView.text = value
    }

    override fun initWrapper() {
        valueView.text = "--"
        view.findViewById<TextView>(R.id.unit).apply {
            text = if (valueList.isEmpty()) valueUnit.ifBlank { ValueUnit.fromProperty(propertyName) } else ""
            isVisible = text.isNotBlank()
        }
        view.findViewById<TextView>(R.id.desc).text = label
    }
}
