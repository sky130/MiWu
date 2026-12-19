package miwu.widget

import miwu.annotation.Bind
import miwu.annotation.Property
import miwu.annotation.Widget
import miwu.annotation.widget.Header
import miwu.miot.model.spec.SpecProperty
import miwu.support.MiwuWidget

@Widget
@Header
@Bind<Property>("gesture", "hand-gesture-detection-switch")
@Bind<Property>("scale", "body-weight")
class PortableReading : MiwuWidget<String>() {
    override val allowWrite get() = false

    internal override fun accepts(property: SpecProperty): Boolean =
        "read" in property.access && when (property.name) {
            "hand-gesture-detection-switch" -> property.format == "bool"
            "body-weight" -> property.format == "float" && property.valueList.isNullOrEmpty()
            else -> false
        }

    override fun onBoundValue(value: Any) {
        val text = when (field.boundProperty?.format) {
            "bool" -> when (value) {
                true -> "已开启"
                false -> "已关闭"
                else -> null
            }
            "float" -> (value as? Number)?.takeIf { it.toDouble().isFinite() }
                ?.toString()?.removeSuffix(".0")
            else -> null
        }
        publishValue(text ?: "--")
    }
}
