package miwu.mock

import kotlinx.coroutines.CoroutineScope
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.spec.SpecAtt
import miwu.support.mock.MockMiotDeviceClient
import miwu.support.mock.MockService

class SensorMockClient(
    mockScope: CoroutineScope,
    specAtt: SpecAtt,
    device: MiotDevice,
) : MockMiotDeviceClient(mockScope, specAtt, device) {
    override fun onInit() {
        // 部分燃气传感器的首项是泄漏报警，正常监测的枚举值也不一定是 0。
        for (service in services("gas-sensor")) {
            val normal = service.property("status")?.firstValueOrNull { it.equals("Normal Monitoring", true) }
            service.update("status", normal?.value)
        }
        for (service in services("occupancy-sensor")) {
            if (service.property("occupancy-status")?.format == "bool") {
                service.sample("no-one-duration", "minutes", 12)
            }
        }
        for (service in services("temperature-humidity-sensor") + services("environment")) {
            service.sample("temperature", "celsius", 23.5f)
            service.sample("relative-humidity", "percentage", 48)
        }
        for (service in services("environment")) {
            service.sample("co2-density", "ppm", 650)
            service.sample("hcho-density", "mg/m3", 0.017f)
        }
    }

    private fun MockService.sample(name: String, unit: String, value: Number) {
        val property = property(name) ?: return
        if (property.unit != unit || "read" !in property.access || !property.valueList.isNullOrEmpty()) return
        val range = property.parsedValueRange ?: return
        if (value.toDouble() in range.min.toDouble()..range.max.toDouble()) {
            update(name, property.normalizeValue(value))
        }
    }
}
