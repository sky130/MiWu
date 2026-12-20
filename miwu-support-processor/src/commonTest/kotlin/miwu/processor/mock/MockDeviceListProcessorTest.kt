package miwu.processor.mock

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MockDeviceListProcessorTest {
    @Test
    fun parsesCatalogFieldsAndKeepsLegacyDefaults() {
        val config = parseMockDeviceConfig(
            """
            enabled: true
            devices:
              - name: "Mock #1"
                did: mock-light-1
                model: bull.light.jld01
                specType: urn:miot-spec-v2:device:light:0000A001:bull-jld01:1:0000C802 # released
                category: control
                description: "开关: #1"
                isOnline: false
                mac: 00:00:00:00:00:00
                uid: "114514"
                roomName: "客厅"
              - name: Legacy
                did: mock-legacy
                model: legacy.device
                specType: urn:miot-spec-v2:device:washer:0000A01F:mibx5-f30vn:1
            """.trimIndent().lines(),
        )

        assertTrue(config.enabled)
        assertEquals(2, config.devices.size)
        assertEquals("Mock #1", config.devices[0].name)
        assertEquals("control", config.devices[0].category)
        assertEquals("开关: #1", config.devices[0].description)
        assertEquals("客厅", config.devices[0].roomName)
        assertEquals(false, config.devices[0].isOnline)
        assertEquals("other", config.devices[1].category)
        assertNull(config.devices[1].description)
        assertEquals("00:00:00:00:00:00", config.devices[1].mac)
        assertEquals("114514", config.devices[1].uid)
    }

    @Test
    fun rejectsDuplicateFieldsAndIds() {
        assertFailsWith<IllegalStateException> {
            parseMockDeviceConfig(
                """
                devices:
                  - name: First
                    name: Second
                    did: mock-duplicate
                    model: test.device
                    specType: urn:miot-spec-v2:device:light:0000A001:bull-jld01:1:0000C802
                """.trimIndent().lines(),
            )
        }

        assertFailsWith<IllegalStateException> {
            parseMockDeviceConfig(
                """
                devices:
                  - name: First
                    did: mock-duplicate
                    model: test.device
                    specType: urn:miot-spec-v2:device:light:0000A001:bull-jld01:1:0000C802
                  - name: Second
                    did: mock-duplicate
                    model: test.device
                    specType: urn:miot-spec-v2:device:washer:0000A01F:mibx5-f30vn:1
                """.trimIndent().lines(),
            )
        }
    }

    @Test
    fun rejectsMalformedStructureAndValues() {
        val samples = listOf(
            """
            enabled: maybe
            devices:
            """,
            """
            devices:
              - name: Missing URN
                did: mock-missing-urn
                model: test.device
            """,
            """
            devices:
              - name: Bad URN
                did: mock-bad-urn
                model: test.device
                specType: urn:miot-spec-v2:device:light:0000A001:unreleased
            """,
            """
            devices:
               - name: Bad indentation
                 did: mock-bad-indent
                 model: test.device
                 specType: urn:miot-spec-v2:device:light:0000A001:bull-jld01:1:0000C802
            """,
        )

        samples.forEach { yaml ->
            assertFailsWith<IllegalStateException> {
                parseMockDeviceConfig(yaml.trimIndent().lines())
            }
        }
    }
}
