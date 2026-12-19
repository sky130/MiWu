package miwu.processor.mock

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MockDeviceCatalogIntegrationTest {
    private fun repositoryCatalog(): MockDeviceConfig {
        val file = File("../app/mock-devices.yaml")
        check(file.isFile) { "missing repository mock catalog: ${file.absolutePath}" }
        return parseMockDeviceConfig(file.readLines())
    }

    @Test
    fun repositoryCatalogParsesAllRepresentativeCategories() {
        val config = repositoryCatalog()
        val categories = config.devices.groupingBy(MockDevice::category).eachCount()

        assertTrue(config.enabled)
        assertEquals(36, config.devices.size)
        assertEquals(7, categories.size)
        assertEquals(5, categories.getValue("control"))
        assertEquals(7, categories.getValue("environment"))
        assertEquals(5, categories.getValue("media"))
        assertEquals(9, categories.getValue("sensor"))
        assertEquals(6, categories.getValue("appliance"))
        assertEquals(2, categories.getValue("motor"))
        assertEquals(2, categories.getValue("cleaning"))
        assertEquals(config.devices.size, config.devices.map(MockDevice::did).toSet().size)
        assertTrue(config.devices.all { it.description?.isNotBlank() == true })
    }

    @Test
    fun mijiaAcPartner2UsesItsReleasedAirConditionerSpec() {
        val partner = repositoryCatalog().devices.single { it.model == "lumi.acpartner.mcn02" }

        assertEquals("Mock 米家空调伴侣 2", partner.name)
        assertEquals("environment", partner.category)
        assertEquals("urn:miot-spec-v2:device:air-conditioner:0000A004:lumi-mcn02:1", partner.specType)
    }
}
