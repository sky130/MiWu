package miwu.mock

import kotlinx.coroutines.CoroutineScope
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.spec.SpecAtt
import miwu.support.mock.MockMiotDeviceClient

class FridgeMockClient(
    mockScope: CoroutineScope,
    specAtt: SpecAtt,
    device: MiotDevice,
) : MockMiotDeviceClient(mockScope, specAtt, device) {
    override fun onInit() {
        services("fridge-chamber").forEach { chamber ->
            val temperature = chamber.property("temperature") ?: return@forEach
            val celsius = when (chamber.spec.description) {
                "Freezing Chamber" -> -18
                "Change Chamber" -> 0
                else -> 4
            }
            val sample = if (temperature.unit == "fahrenheit") celsius * 1.8 + 32 else celsius
            chamber.update("temperature", temperature.normalizeValue(sample))
        }
    }
}

class WaterPurifierMockClient(
    mockScope: CoroutineScope,
    specAtt: SpecAtt,
    device: MiotDevice,
) : MockMiotDeviceClient(mockScope, specAtt, device) {
    override fun onInit() {
        services("tds-sensor").forEach { it.update("tds-out", 12) }
        services("filter").forEachIndexed { index, filter ->
            val life = filter.property("filter-life-level") ?: return@forEachIndexed
            filter.update("filter-life-level", life.normalizeValue(if (index == 0) 72 else 85))
        }
    }
}
