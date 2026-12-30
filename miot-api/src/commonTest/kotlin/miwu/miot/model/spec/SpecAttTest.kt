package miwu.miot.model.spec

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SpecAttTest {
    @Test
    fun publicSpecsAllowNullActionOutputAndMissingFormatButRequireActionInput() {
        val spec = Json.decodeFromString<SpecAtt>("""
            {
              "description": "Device",
              "type": "urn:miot-spec-v2:device:vacuum:0000A006:test:1",
              "services": [{
                "iid": 2,
                "type": "urn:miot-spec-v2:service:vacuum:00007808",
                "description": "Vacuum",
                "properties": [{
                  "iid": 1,
                  "type": "urn:miot-spec-v2:property:vendor-state:00000001",
                  "description": "Vendor State",
                  "access": []
                }],
                "actions": [{
                  "iid": 3,
                  "type": "urn:miot-spec-v2:action:start:00002801",
                  "description": "Start",
                  "in": [9],
                  "out": null
                }]
              }]
            }
        """)
        val property = spec.services.single().properties!!.single()
        val action = spec.services.single().actions!!.single()
        assertEquals("", property.format)
        assertEquals(emptyList(), action.out)
        assertFailsWith<SerializationException> {
            Json.decodeFromString<SpecAtt>("""{
                "description":"Device",
                "type":"urn:miot-spec-v2:device:vacuum:0000A006:test:1",
                "services":[{"iid":2,"type":"urn:miot-spec-v2:service:vacuum:00007808",
                "description":"Vacuum","actions":[{"iid":3,"type":"urn:miot-spec-v2:action:start:00002801",
                "description":"Start","out":null}]}]
            }""")
        }
    }

    @Test
    fun staleEnumIndicesAndInvalidKeysDoNotDiscardOtherTranslations() {
        val mode = property("uint8", null).copy(valueList = listOf(
            SpecAtt.Property.Value("Auto", 7), SpecAtt.Property.Value("Cool", 11),
        ))
        val action = SpecAtt.Action("Start", 1, emptyList(), emptyList(), "urn:miot-spec-v2:action:start:00002801")
        val service = SpecAtt.Service(listOf(action), "Fan", 2, listOf(mode), "urn:miot-spec-v2:service:fan:00007808")
        val spec = SpecAtt("Fan", listOf(service), "urn:miot-spec-v2:device:fan:0000A005:test-1:1")
        spec.initVariable()
        val key = "service:002:property:001"
        spec.convertLanguage(mapOf(
            "service:002" to "风扇",
            "$key:valuelist:007" to "不存在的下标",
            "$key:valuelist:-1" to "无效下标",
            "$key:valuelist:bad" to "错误",
            "service:xxx" to "错误",
            "service:002:event:001:valuelist:000" to "事件",
            "$key:valuelist:000" to " null ",
            "$key:valuelist:001" to " 制冷 ",
            key to "模式",
            "service:002:action:001" to "启动",
        ))
        spec.convertLanguage(mapOf(key to "  ", "service:002:action:001" to "NULL"))
        assertEquals("风扇", service.descriptionTranslation)
        assertEquals("模式", mode.descriptionTranslation)
        assertEquals(listOf("Auto", "制冷"), mode.valueList?.map { it.descriptionTranslation })
        assertEquals("启动", action.descriptionTranslation)
    }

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
        assertEquals(null, property("int32", listOf(5, 1, 1)).parsedValueRange)
        assertEquals(null, property("int32", listOf(5, 10, 0)).parsedValueRange)
        assertEquals(null, property("float", listOf(0, 10, Double.NaN)).parsedValueRange)
    }

    @Test
    fun normalizeValueUsesRangeStepAndFormat() {
        val integer = property("int32", listOf(5, 10, 2))
        val decimal = property("float", listOf(0.0, 1.0, 0.1))

        assertEquals(7, integer.normalizeValue(6.4))
        assertEquals(9, integer.normalizeValue(9.1))
        assertEquals(5, integer.normalizeValue(0))
        assertEquals(9, integer.normalizeValue(11))
        assertEquals(0.3, decimal.normalizeValue(0.34))
        assertEquals(0.3f, decimal.normalizeValue(0.34f))
        assertEquals(1.234, property("float", null).normalizeValue(1.234))
        assertEquals(17.25, property("float", listOf(16.25, 30, 0.5)).normalizeValue(17.1))
        assertEquals("unknown", property("bool", null).normalizeValue("unknown"))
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
