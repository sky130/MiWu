package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.*
import miwu.miot.model.spec.SpecProperty
import miwu.spec.MiotSpec
import miwu.support.MiwuWidget
import miwu.support.unit.ValueUnit

@Widget
@Header
@Bind<Property>("temperature-humidity-sensor", "temperature")
@Bind<Property>("temperature-humidity-sensor", "relative-humidity")
@Bind<Property>("environment", "relative-humidity")
@Bind<Property>("environment", "pm2.5-density")
@Bind<Property>("environment", "temperature")
@Bind<Property>("gas-sensor", "gas-concentration")
@Bind<Property>("power-consumption", "power-consumption")
@Bind<Property>("power-consumption", "electric-current")
@Bind<Property>("power-consumption", "voltage")
@Bind<Property>("charger", "total-power")
class Text : MiwuWidget<String>() {
    // 只有规格明确写出爆炸下限时，才把百分比细化为 %LEL。
    override val valueUnit by lazy {
        val unit = super.valueUnit.ifBlank { ValueUnit.fromProperty(propertyName) }
        if (propertyName == MiotSpec.Property.GasConcentration && unit == "%" &&
            super.descriptionTranslation.endsWith("（%LEL）")
        ) "%LEL" else unit
    }

    override val descriptionTranslation by lazy {
        val label = super.descriptionTranslation
        // 只去掉读数旁已标明的单位，保留「今日」「累计」或其他换算说明。
        when (valueUnit) {
            "kWh" -> label
                .replace(energyUnitSuffix, "")
                .replace(parenthesizedEnergyUnitSuffix, "")
            "%LEL" -> label.removeSuffix("（%LEL）")
            else -> label
        }.ifBlank { label }
    }

    internal override fun accepts(property: SpecProperty) = "read" in property.access &&
        (property.isInteger() || property.format == "float") && property.valueList.isNullOrEmpty()

    override fun onBoundValue(value: Any) {
        publishValue(if (value is Number && value.toDouble().isFinite()) value.toString().removeSuffix(".0") else "--")
    }

    private companion object {
        val energyUnitSuffix = Regex("""\s*[,，]\s*单位\s*[:：]\s*1?\s*kwh$""", RegexOption.IGNORE_CASE)
        val parenthesizedEnergyUnitSuffix = Regex(
            """\s*[（(]\s*单位\s*[:：]\s*(?:\d+(?:[.,]\d+)?\s*)?kwh\s*[）)]\s*$""",
            RegexOption.IGNORE_CASE,
        )
    }
}
