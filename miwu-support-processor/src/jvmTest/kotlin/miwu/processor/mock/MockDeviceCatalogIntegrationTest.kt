package miwu.processor.mock

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MockDeviceCatalogIntegrationTest {
    @Test
    fun repositoryCatalogParsesAllRepresentativeCategories() {
        val file = File("../app/mock-devices.yaml")
        check(file.isFile) { "missing repository mock catalog: ${file.absolutePath}" }

        val config = parseMockDeviceConfig(file.readLines())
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
}
