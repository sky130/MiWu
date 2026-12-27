package miwu.miot.model.spec

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonTransformingSerializer
import kotlinx.serialization.builtins.ListSerializer
import miwu.miot.model.JsonAnySerializer
import miwu.support.urn.Urn
import kotlin.collections.iterator
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.round

typealias SpecService = SpecAtt.Service
typealias SpecAction = SpecAtt.Action
typealias SpecProperty = SpecAtt.Property

/** Some public specs encode an action without output as JSON null. */
private object ActionOutputSerializer : JsonTransformingSerializer<List<Any>>(
    ListSerializer(JsonAnySerializer),
) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        if (element is JsonNull) JsonArray(emptyList()) else element
}

@Serializable
data class SpecAtt(
    @SerialName("description") val description: String,
    @SerialName("services") val services: List<Service>,
    @SerialName("type") val type: String
) {
    @Transient
    var descriptionTranslation: String = ""

    @Serializable
    data class Service(
        @SerialName("actions") val actions: List<Action>? = null,
        @SerialName("description") val description: String,
        @SerialName("iid") val iid: Int,
        @SerialName("properties") val properties: List<Property>? = null,
        @SerialName("type") val type: String
    ) {
        @Transient
        var descriptionTranslation: String = ""

        val name: String by lazy { Urn.parseFrom(type).name }
    }


    /**
     * @param valueRange 0: min, 1: max, 2: step
     */
    @Serializable
    data class Property(
        @SerialName("access") val access: List<String>,
        @SerialName("description") val description: String,
        @SerialName("format") val format: String = "",
        @SerialName("gatt-access") val gattAccess: List<@Serializable(with = JsonAnySerializer::class) Any>? = null,
        @SerialName("iid") val iid: Int,
        @SerialName("source") val source: Int? = null,
        @SerialName("type") val type: String,
        @SerialName("unit") val unit: String? = null,
        @SerialName("value-list") val valueList: List<Value>? = null,
        @SerialName("value-range") val valueRange: List<@Serializable(with = JsonAnySerializer::class) Any>? = null
    ) {
        @Transient
        var descriptionTranslation: String = ""

        val name: String by lazy { Urn.parseFrom(type).name }

        /**
         * Parsed view of the literal `[min, max, step]` value-range.
         *
         * The raw list remains the serialized API shape for compatibility;
         * callers that need range semantics should use this validated view.
         */
        val parsedValueRange: ValueRange?
            get() = valueRange?.let(ValueRange::from)

        /**
         * bool	    布尔值: true/false
         * uint8	无符号8位整型
         * uint16	无符号16位整型
         * uint32	无符号32位整型
         * int8	    有符号8位整型
         * int16	有符号16位整型
         * int32	有符号32位整型
         * int64	有符号64位整型
         * float	浮点数
         * string	字符串
         */
        fun getDefaultValue(): Any {
            valueList?.firstOrNull()?.value?.let { return it }
            val rangeMin = parsedValueRange?.min
            return when (format) {
                "bool" -> false
                "string" -> ""
                "uint8", "uint16", "int8", "int16", "int32" -> rangeMin?.toInt() ?: 0
                "uint32", "int64" -> rangeMin?.toLong() ?: 0L
                "float" -> rangeMin?.toFloat() ?: 0f
                else -> rangeMin ?: 0
            }
        }

        /**
         * Formats a value and aligns it to the MIoT value-range step, following
         * the normalization used by Xiaomi Home before a property write/read.
         */
        fun normalizeValue(value: Any): Any = when (format) {
            "bool" -> value.toMiotBoolean()
            "uint8", "uint16", "int8", "int16", "int32" ->
                value.toMiotNumber()?.let { normalizeInteger(it).toInt() } ?: value
            "uint32", "uint64", "int64" ->
                value.toMiotNumber()?.let { normalizeInteger(it).toLong() } ?: value
            "float" -> value.toMiotNumber()?.let { normalizeFloat(it, value) } ?: value
            else -> value
        }

        private fun normalizeInteger(value: Double): Double = parsedValueRange?.align(value) ?: value

        private fun normalizeFloat(value: Double, original: Any): Any {
            val range = parsedValueRange
                ?: return if (original is Float) value.toFloat() else value
            val aligned = range.align(value)
            val precision = maxOf(range.min.decimalPlaces(), range.step.decimalPlaces())
            val factor = 10.0.pow(precision.toDouble())
            val normalized = if (factor.isFinite() && factor > 0.0) {
                round(aligned * factor) / factor
            } else {
                aligned
            }
            return if (original is Float) normalized.toFloat() else normalized
        }

        private fun Any.toMiotNumber(): Double? = when (this) {
            is Number -> toDouble()
            is String -> toDoubleOrNull()
            else -> null
        }

        private fun Any.toMiotBoolean(): Any = when (this) {
            true, 1, 1L, "True", "true", "1" -> true
            false, 0, 0L, "False", "false", "0" -> false
            else -> this
        }

        private fun Number.decimalPlaces(): Int {
            val value = toDouble()
            if (!value.isFinite() || value == 0.0) return 0
            var scaled = abs(value)
            var places = 0
            while (places < MAX_DECIMAL_PLACES &&
                abs(scaled - round(scaled)) > DECIMAL_TOLERANCE
            ) {
                scaled *= 10.0
                places++
            }
            return places
        }

        private companion object {
            const val MAX_DECIMAL_PLACES = 10
            const val DECIMAL_TOLERANCE = 1e-9
        }

        fun firstValueOrNull(predicate: (String) -> Boolean): Value? {
            return valueList?.firstOrNull { predicate(it.description) }
        }

        /** A validated MIoT literal value-range. */
        data class ValueRange(
            val min: Number,
            val max: Number,
            val step: Number,
        ) {
            internal fun align(value: Double): Double {
                val start = min.toDouble()
                val end = max.toDouble()
                val increment = step.toDouble()
                val count = round((value.coerceIn(start, end) - start) / increment)
                val aligned = start + count * increment
                // 上限不一定正好落在步长上。
                return if (aligned > end + DECIMAL_TOLERANCE) start + (count - 1) * increment else aligned
            }

            companion object {
                /** Returns null for malformed or non-numeric range literals. */
                fun from(raw: List<Any>): ValueRange? {
                    if (raw.size != COMPONENT_COUNT) return null
                    val min = raw[MIN_INDEX] as? Number ?: return null
                    val max = raw[MAX_INDEX] as? Number ?: return null
                    val step = raw[STEP_INDEX] as? Number ?: return null
                    if (!min.toDouble().isFinite() || !max.toDouble().isFinite() || !step.toDouble().isFinite()) return null
                    if (min.toDouble() > max.toDouble() || step.toDouble() <= 0.0) return null
                    return ValueRange(min, max, step)
                }

                private const val COMPONENT_COUNT = 3
                private const val MIN_INDEX = 0
                private const val MAX_INDEX = 1
                private const val STEP_INDEX = 2
            }
        }

        @Serializable
        data class Value(
            @SerialName("description") val description: String,
            @SerialName("value") val value: Int
        ) {
            @Transient
            var descriptionTranslation: String = ""
        }
    }

    @Serializable
    data class Action(
        @SerialName("description") val description: String,
        @SerialName("iid") val iid: Int,
        @SerialName("in") val `in`: List<@Serializable(with = JsonAnySerializer::class) Any>,
        @SerialName("out")
        @Serializable(with = ActionOutputSerializer::class)
        val `out`: List<Any> = emptyList(),
        @SerialName("type") val type: String
    ) {
        @Transient
        var descriptionTranslation: String = ""

        val name: String by lazy { Urn.parseFrom(type).name }
    }

    fun initVariable() {
        // 这一段用于处理 Kotlin 中变量无法正常赋值的问题. 重新手动赋值才不会 null
        descriptionTranslation = description
        services.forEach { service ->
            service.properties?.forEach { property ->
                property.valueList?.forEach { value ->
                    value.descriptionTranslation = value.description
                }
                property.descriptionTranslation = property.description
            }

            service.actions?.forEach { action ->
                action.descriptionTranslation = action.description
            }

            service.descriptionTranslation = service.description
        }
    }

    fun convertLanguage(language: Map<String, String>): SpecAtt {
        // 云端语言包可能混入其他版本的属性和枚举，逐项匹配以保留本版本的有效译文。
        for ((key, value) in language) {
            val text = value.trim()
            if (text.isEmpty() || text.equals("null", ignoreCase = true)) continue

            val parts = key.split(':')
            if (parts[0] != "service") continue
            val siid = parts.getOrNull(1)?.toIntOrNull() ?: continue
            val service = services.firstOrNull { it.iid == siid } ?: continue
            if (parts.size == 2) {
                service.descriptionTranslation = text
                continue
            }

            val iid = parts.getOrNull(3)?.toIntOrNull() ?: continue
            when {
                parts.size == 4 && parts[2] == "action" ->
                    service.actions?.firstOrNull { it.iid == iid }?.descriptionTranslation = text

                parts.size == 4 && parts[2] == "property" ->
                    service.properties?.firstOrNull { it.iid == iid }?.descriptionTranslation = text

                parts.size == 6 && parts[2] == "property" && parts[4] == "valuelist" -> {
                    val index = parts[5].toIntOrNull() ?: continue
                    service.properties?.firstOrNull { it.iid == iid }
                        ?.valueList?.getOrNull(index)?.descriptionTranslation = text
                }
            }
        }
        return this
    }
}
