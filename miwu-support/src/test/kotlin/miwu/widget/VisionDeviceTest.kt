package miwu.widget

import kotlinx.serialization.json.Json
import miwu.miot.model.spec.SpecAtt
import miwu.support.MiwuWidget
import miwu.support.api.WidgetObserver
import miwu.support.generated.device.DeviceRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisionDeviceTest {
    @Test
    fun intercomReadsStandardDetectionStatesWithoutEnablingWrites() {
        val widgets = load(
            "intercom:0000A05F:miot-23:2",
            service(
                2,
                "ai-detection:000078C8:miot-23:1",
                property(1, "face-detection-switch:000001AC:miot-23:1", "bool", readWrite),
                property(2, "human-detection:000001B0:miot-23:1", "bool", readWrite),
                property(3, "move-detection:000001B1:miot-23:1", "bool", readWrite),
            ),
        )

        assertEquals(
            setOf(2 to 1, 2 to 2, 2 to 3),
            widgets.flatMap { it.propertyKeys() }.toSet(),
        )
        assertTrue(widgets.all { it is VisionReading && !it.allowWrite && it.aiid < 0 })
        assertEquals("已开启", widgets.reading("human-detection").display(true))
        assertEquals("已关闭", widgets.reading("move-detection").display(false))
    }

    @Test
    fun dimmerReadsIndicatorValuesAndReusesVideoDoorbellStatus() {
        val widgets = load(
            "dimmer:0000A03C:miot-hhh:1",
            service(
                2,
                "indicator-light:00007803:miot-hhh:1",
                property(1, "on:00000006:miot-hhh:1", "bool", readWrite),
                property(
                    2,
                    "mode:00000008:miot-hhh:1",
                    "uint8",
                    readWrite,
                    valueList = listOf(SpecAtt.Property.Value("AutoBJQWE", 0)),
                ),
                property(
                    3,
                    "brightness:0000000D:miot-hhh:1",
                    "uint8",
                    readWrite,
                    unit = "percentage",
                    valueRange = listOf(1, 100, 1),
                ),
                property(
                    4,
                    "color:0000000E:miot-hhh:1",
                    "uint32",
                    readWrite,
                    unit = "rgb",
                    valueRange = listOf(0, 16777215, 1),
                ),
                property(
                    5,
                    "color-temperature:0000000F:miot-hhh:1",
                    "uint32",
                    readWrite,
                    unit = "kelvin",
                    valueRange = listOf(1000, 10000, 1),
                ),
                property(
                    6,
                    "flow:00000010:miot-hhh:1",
                    "uint8",
                    readWrite,
                    valueList = listOf(SpecAtt.Property.Value("Auto", 0)),
                ),
                property(
                    7,
                    "saturability:00000011:miot-hhh:1",
                    "uint8",
                    readWrite,
                    unit = "percentage",
                    valueRange = listOf(0, 100, 1),
                ),
            ),
            service(
                3,
                "video-doorbell:00007863:miot-hhh:1",
                property(
                    1,
                    "status:00000007:miot-hhh:1",
                    "uint8",
                    readNotify,
                    valueList = listOf(
                        SpecAtt.Property.Value("Idle", 1),
                        SpecAtt.Property.Value("Busy", 2),
                    ),
                ),
            ),
        )

        assertEquals(
            setOf(2 to 1, 2 to 2, 2 to 3, 2 to 4, 2 to 5, 2 to 6, 2 to 7, 3 to 1),
            widgets.flatMap { it.propertyKeys() }.toSet(),
        )
        assertTrue(widgets.all { !it.allowWrite && it.aiid < 0 })
        assertEquals("50", widgets.reading("brightness").display(50))
        assertEquals("Auto", widgets.reading("flow").display(0))
        assertEquals("Idle", widgets.filterIsInstance<ApplianceReading>().single().display(1))
    }

    @Test
    fun devicesWithoutSafeStandardReadingsRemainUnregistered() {
        assertNull(DeviceRegistry.registry["photography-video"])
        assertNull(DeviceRegistry.registry["ir-remote-control"])
        assertTrue(
            loadDeviceWidgets(
                SpecAtt(
                    "photography-video",
                    listOf(
                        service(
                            1,
                            "device-information:00007801:miot-savr1:1",
                            property(1, "manufacturer:00000001:miot-savr1:1", "string"),
                        ),
                    ),
                    "urn:miot-spec-v2:device:photography-video:0000A0B9:miot-savr1:1",
                ).apply { initVariable() },
            ).isEmpty(),
        )
    }

    @Test
    fun privateGattAndEventsDoNotCreateVisionReadings() {
        val spec = Json { ignoreUnknownKeys = true }.decodeFromString(
            SpecAtt.serializer(),
            """
            {
              "description": "Intercom",
              "type": "urn:miot-spec-v2:device:intercom:0000A05F:miot-23:2",
              "services": [
                {
                  "iid": 2,
                  "type": "urn:miot-spec-v2:service:ai-detection:000078C8:miot-23:1",
                  "description": "Ai Detection",
                  "properties": [
                    {
                      "iid": 1,
                      "type": "urn:miot-spec-v2:property:face-detection-switch:000001AC:miot-23:1",
                      "description": "Face Detection Switch",
                      "format": "bool",
                      "access": ["read"]
                    },
                    {
                      "iid": 2,
                      "type": "urn:miot-spec-v2:property:human-detection:000001B0:miot-23:1",
                      "description": "Human Detection",
                      "format": "bool",
                      "access": ["read"],
                      "gatt-access": ["read"]
                    }
                  ],
                  "events": [
                    {
                      "iid": 1,
                      "type": "urn:miot-spec-v2:event:someone-at-the-door:0000502D:miot-23:1",
                      "description": "Someone At The Door",
                      "arguments": []
                    }
                  ]
                },
                {
                  "iid": 3,
                  "type": "urn:miwu-private:service:ai-detection:000078C8:sample:1",
                  "description": "Private Detection",
                  "properties": [
                    {
                      "iid": 1,
                      "type": "urn:miwu-private:property:face-detection-switch:000001AC:sample:1",
                      "description": "Private Face Detection Switch",
                      "format": "bool",
                      "access": ["read"]
                    }
                  ]
                }
              ]
            }
            """.trimIndent(),
        ).apply { initVariable() }

        val widgets = loadDeviceWidgets(spec)

        assertEquals(setOf(2 to 1), widgets.flatMap { it.propertyKeys() }.toSet())
        assertEquals("已关闭", widgets.filterIsInstance<VisionReading>().single().display(false))
        assertFalse(widgets.any { it.siid == 2 && it.piid == 2 })
        assertFalse(widgets.any { it.siid == 3 })
    }

    private fun load(type: String, vararg services: SpecAtt.Service) = loadDeviceWidgets(
        SpecAtt(type, services.toList(), "urn:miot-spec-v2:device:$type").apply { initVariable() },
    )

    private fun service(iid: Int, type: String, vararg properties: SpecAtt.Property) = SpecAtt.Service(
        description = type.substringBefore(':'),
        iid = iid,
        properties = properties.toList(),
        type = "urn:miot-spec-v2:service:$type",
    )

    private fun property(
        iid: Int,
        type: String,
        format: String,
        access: List<String> = readOnly,
        unit: String? = null,
        valueList: List<SpecAtt.Property.Value>? = null,
        valueRange: List<Any>? = null,
    ) = SpecAtt.Property(
        access = access,
        description = type.substringBefore(':'),
        format = format,
        iid = iid,
        type = "urn:miot-spec-v2:property:$type",
        unit = unit,
        valueList = valueList,
        valueRange = valueRange,
    )

    private fun List<MiwuWidget<*>>.reading(name: String) =
        filterIsInstance<VisionReading>().single { it.propertyName == name }

    private fun MiwuWidget<String>.display(raw: Any): String {
        dispatchProperty(siid, piid, raw)
        var text = ""
        replayValue(object : WidgetObserver<String> {
            override fun onUpdateValue(value: String) {
                text = value
            }
        })
        return text
    }

    private companion object {
        val readOnly = listOf("read")
        val readNotify = listOf("read", "notify")
        val readWrite = listOf("read", "write", "notify")
    }
}
