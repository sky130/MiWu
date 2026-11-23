package miwu.miot.model.spec

import kotlin.test.Test
import kotlin.test.assertEquals

class SpecAttTest {
    @Test
    fun defaultValueUsesFormatAndValidatedRange() {
        assertEquals(5, property("int32", listOf(5L, 10L, 1L)).getDefaultValue())
        assertEquals(5f, property("float", listOf(5, 10, 1)).getDefaultValue())
        assertEquals(0, property("int32", listOf("bad")).getDefaultValue())
        assertEquals(false, property("bool", null).getDefaultValue())
    }

    @Test
    fun parsedValueRangeRequiresExactlyThreeNumbers() {
        val parsed = property("int32", listOf(5L, 10L, 1L)).parsedValueRange

        assertEquals(5L, parsed?.min)
        assertEquals(10L, parsed?.max)
        assertEquals(1L, parsed?.step)
        assertEquals(null, property("int32", listOf(5, 10)).parsedValueRange)
        assertEquals(null, property("int32", listOf(5, 10, "1")).parsedValueRange)
    }

    @Test
    fun normalizeValueUsesRangeStepAndFormat() {
        val integer = property("int32", listOf(5, 10, 2))
        val decimal = property("float", listOf(0.0, 1.0, 0.1))

        assertEquals(7, integer.normalizeValue(6.4))
        assertEquals(9, integer.normalizeValue(9.1))
        assertEquals(0.3, decimal.normalizeValue(0.34))
        assertEquals(0.3f, decimal.normalizeValue(0.34f))
        assertEquals(1.234, property("float", null).normalizeValue(1.234))
    }

    private fun property(format: String, range: List<Any>?) = SpecAtt.Property(
        access = emptyList(),
        description = "test",
        format = format,
        iid = 1,
        type = "urn:miot-spec-v2:property:test:00000001",
        valueRange = range,
    )
}
