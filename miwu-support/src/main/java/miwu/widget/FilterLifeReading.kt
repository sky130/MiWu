package miwu.widget

import miwu.annotation.Bind
import miwu.annotation.Property
import miwu.annotation.Widget
import miwu.annotation.widget.Footer
import miwu.miot.model.spec.SpecProperty
import miwu.support.MiwuWidget
import miwu.support.unit.ValueUnit

/** 每支滤芯单独订阅读数，主区域仍留给工作状态和出水 TDS。 */
@Widget
@Footer
@Bind<Property>("filter", "filter-life-level")
class FilterLifeReading : MiwuWidget<String>() {
    override val allowWrite get() = false
    override val isMultiAttribute = true

    internal override fun accepts(property: SpecProperty): Boolean {
        if ("read" !in property.access || property.source != null || !property.gattAccess.isNullOrEmpty()) return false
        if (property.type != PROPERTY && !property.type.startsWith("$PROPERTY:")) return false
        if (!property.isInteger() || property.unit != ValueUnit.Percentage || !property.valueList.isNullOrEmpty()) return false
        val range = property.parsedValueRange ?: return false
        return range.min.toDouble() == 0.0 && range.max.toDouble() == 100.0 && property.hasIntRange()
    }

    // 多支滤芯的描述可能都叫 Filter。没有可靠的名称时不能猜测哪一支需要更换。
    internal override val isAvailable: Boolean
        get() {
            val name = serviceDescriptionTranslation
            if (name.isBlank()) return false
            val service = miotSpecAtt.services.singleOrNull {
                (it.type == SERVICE || it.type.startsWith("$SERVICE:")) && serviceLabel(it).equals(name, ignoreCase = true)
            } ?: return false
            return service.iid == siid && service.properties.orEmpty().singleOrNull(::accepts)?.iid == piid
        }

    override fun onBoundValue(value: Any) {
        val level = (value as? Number)?.toDouble()?.takeIf { it in 0.0..100.0 && it % 1 == 0.0 }
        publishValue(level?.toInt()?.toString() ?: "--")
    }

    private companion object {
        const val SERVICE = "urn:miot-spec-v2:service:filter:0000780B"
        const val PROPERTY = "urn:miot-spec-v2:property:filter-life-level:0000001E"
    }
}
