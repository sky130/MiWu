package miwu.mock

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.spec.SpecAtt
import miwu.miot.model.spec.SpecProperty
import miwu.support.mock.MockMiotDeviceClient
import miwu.support.mock.MockStore

private const val DEHUMIDIFIER = "dehumidifier"
private const val HUMIDIFIER = "humidifier"
private const val AIR_CONDITIONER = "air-conditioner"
private const val LIGHT = "light"
private const val SWITCH = "switch"
private const val MAGNET_SENSOR = "magnet-sensor"
private const val SPEAKER = "speaker"
private const val PLAY_CONTROL = "play-control"
private const val WASHER = "washer"
private const val VACUUM = "vacuum"
private const val BATTERY = "battery"

private fun SpecProperty.value(description: String): Any? = valueList
    ?.firstOrNull { it.description.equals(description, ignoreCase = true) }
    ?.value

private fun SpecProperty.value(vararg descriptions: String): Any? = descriptions
    .asSequence()
    .mapNotNull(::value)
    .firstOrNull()
    ?: valueList?.firstOrNull()?.value

private fun MockMiotDeviceClient.setValue(service: String, property: String, value: Any?) {
    update(service with property, value)
}

private fun MockMiotDeviceClient.setValue(service: SpecAtt.Service, property: SpecProperty, value: Any?) {
    update(service.iid to property.iid, value)
}

private fun MockMiotDeviceClient.setDescription(
    service: SpecAtt.Service,
    propertyName: String,
    vararg descriptions: String,
) {
    service.properties.orEmpty().firstOrNull { it.name == propertyName }?.let { property ->
        setValue(service, property, property.value(*descriptions))
    }
}

private fun MockMiotDeviceClient.setFirst(serviceName: String, propertyName: String, value: Any?) {
    services(serviceName).forEach { service ->
        service.property(propertyName)?.let { property ->
            setValue(service.spec, property, value?.let(property::normalizeValue))
        }
    }
}

private fun MockMiotDeviceClient.setDescription(
    serviceName: String,
    propertyName: String,
    vararg descriptions: String,
) {
    services(serviceName).forEach { service ->
        setDescription(service.spec, propertyName, *descriptions)
    }
}

private fun MockMiotDeviceClient.numberValue(
    store: MockStore,
    service: SpecAtt.Service,
    property: SpecProperty,
    delta: Double,
): Any {
    val key = service.iid to property.iid
    val current = (store[key] as? Number)?.toDouble() ?: property.getDefaultValue().asNumber()
    val range = property.parsedValueRange
    val value = if (range == null) current + delta else {
        val next = (current + delta).coerceIn(range.min.toDouble(), range.max.toDouble())
        next
    }
    return property.normalizeValue(value)
}

private fun Any?.asNumber() = (this as? Number)?.toDouble() ?: 0.0

private fun MockMiotDeviceClient.statusProperty(service: SpecAtt.Service): SpecProperty? =
    service.properties.orEmpty().firstOrNull {
        it.name in setOf("status", "playing-state") && "read" in it.access && !it.valueList.isNullOrEmpty()
    } ?: service.properties.orEmpty().firstOrNull {
        it.name == "mode" && "read" in it.access && !it.valueList.isNullOrEmpty()
    }

private fun MockMiotDeviceClient.statusValue(
    service: SpecAtt.Service,
    vararg descriptions: String,
): Any? = statusProperty(service)?.value(*descriptions)

private fun MockMiotDeviceClient.updateStatus(
    store: MockStore,
    service: SpecAtt.Service,
    vararg descriptions: String,
) {
    statusProperty(service)?.let { property ->
        val value = property.value(*descriptions) ?: return
        store[service.iid to property.iid] = value
    }
}

class DehumidifierMockClient(
    mockScope: CoroutineScope,
    specAtt: SpecAtt,
    device: MiotDevice,
) : MockMiotDeviceClient(mockScope, specAtt, device) {
    override fun onInit() {
        setValue(DEHUMIDIFIER, "on", false)
        setDescription(DEHUMIDIFIER, "mode", "Manual", "Smart", "Auto")
        setValue(DEHUMIDIFIER, "target-humidity", 50)
        setValue(DEHUMIDIFIER, "fan-level", getProperty(DEHUMIDIFIER, "fan-level")?.getDefaultValue())
        setDescription(DEHUMIDIFIER, "fault", "No Faults")
        setValue("environment", "relative-humidity", 55)
        setValue("environment", "temperature", 22f)

        services(DEHUMIDIFIER).forEach { service ->
            val on = service.property("on") ?: return@forEach
            service.registerProperty("on") { _, store, origin ->
                val enabled = origin as? Boolean ?: return@registerProperty
                store[service.iid to on.iid] = enabled
                if (enabled) {
                    delay(500)
                    val target = service.property("target-humidity")
                    val environment = services("environment").firstOrNull()
                    val current = environment?.property("relative-humidity")
                    if (target != null && environment != null && current != null) {
                        store[environment.iid to current.iid] = store[service.iid to target.iid] ?: 50
                    }
                }
            }
            service.action("toggle")?.let {
                service.registerAction("toggle") { _, store, _ ->
                    store[service.iid to on.iid] = !(store[service.iid to on.iid] as? Boolean ?: false)
                }
            }
        }
    }
}

class HumidifierMockClient(
    mockScope: CoroutineScope,
    specAtt: SpecAtt,
    device: MiotDevice,
) : MockMiotDeviceClient(mockScope, specAtt, device) {
    override fun onInit() {
        setValue(HUMIDIFIER, "on", false)
        setDescription(HUMIDIFIER, "mode", "Mist", "Constant Humidity")
        setDescription(HUMIDIFIER, "fan-level", "Level2", "Level1")
        setValue(HUMIDIFIER, "target-humidity", 55)
        setDescription(HUMIDIFIER, "fault", "No Faults")
        setValue("environment", "relative-humidity", 45)
        setValue("environment", "temperature", 22f)

        services(HUMIDIFIER).forEach { service ->
            val on = service.property("on") ?: return@forEach
            service.registerProperty("on") { _, store, origin ->
                val enabled = origin as? Boolean ?: return@registerProperty
                store[service.iid to on.iid] = enabled
                if (enabled) {
                    delay(500)
                    val target = service.property("target-humidity")
                    val environment = services("environment").firstOrNull()
                    val current = environment?.property("relative-humidity")
                    if (target != null && environment != null && current != null) {
                        store[environment.iid to current.iid] = store[service.iid to target.iid] ?: 55
                    }
                }
            }
            service.action("toggle")?.let {
                service.registerAction("toggle") { _, store, _ ->
                    store[service.iid to on.iid] = !(store[service.iid to on.iid] as? Boolean ?: false)
                }
            }
        }
    }
}

class AirFlowMockClient(
    mockScope: CoroutineScope,
    specAtt: SpecAtt,
    device: MiotDevice,
) : MockMiotDeviceClient(mockScope, specAtt, device) {
    override fun onInit() {
        setFirst("environment", "relative-humidity", 48)
        setFirst("environment", "temperature", 24f)
        setFirst("environment", "pm2.5-density", 16)
        setFirst("filter", "filter-life-level", 75)
        setFirst("fan", "speed-level", 60)
        setDescription("air-fresh", "fan-level", "Level3")
        setDescription("air-purifier", "fan-level", "Level2")
        setDescription("air-purifier", "mode", "Manual", "None")
    }
}

class AirConditionerMockClient(
    mockScope: CoroutineScope,
    specAtt: SpecAtt,
    device: MiotDevice,
) : MockMiotDeviceClient(mockScope, specAtt, device) {
    override fun onInit() {
        setValue(AIR_CONDITIONER, "on", false)
        setDescription(AIR_CONDITIONER, "mode", "Cool", "Auto", "Fan")
        setValue(AIR_CONDITIONER, "target-temperature", 24f)
        setValue("environment", "temperature", 22f)

        services(AIR_CONDITIONER).forEach { service ->
            val on = service.property("on") ?: return@forEach
            service.registerProperty("on") { _, store, origin ->
                val enabled = origin as? Boolean ?: return@registerProperty
                store[service.iid to on.iid] = enabled
                val mode = service.property("mode") ?: return@registerProperty
                val modeKey = service.iid to mode.iid
                if (!enabled) {
                    mode.value("Off")?.let { store[modeKey] = it }
                } else if (mode.value("Off") == store[modeKey]) {
                    mode.value("Cool", "Auto", "Fan")?.let { store[modeKey] = it }
                }
            }
            service.action("favorite-toggle")?.let { action ->
                service.registerAction("favorite-toggle") { _, store, _ ->
                    service.property("favorite-on")?.let { property ->
                        val key = service.iid to property.iid
                        store[key] = !(store[key] as? Boolean ?: false)
                    }
                }
            }
        }
    }
}

class LightMockClient(
    mockScope: CoroutineScope,
    specAtt: SpecAtt,
    device: MiotDevice,
) : MockMiotDeviceClient(mockScope, specAtt, device) {
    override fun onInit() {
        setValue(LIGHT, "on", false)
        setValue(LIGHT, "brightness", 60)
        setValue(LIGHT, "color-temperature", 4000)
        setDescription(LIGHT, "mode", "None", "Relax", "Richang")

        services(LIGHT).forEach { service ->
            val on = service.property("on")
            service.action("toggle")?.let {
                service.registerAction("toggle") { _, store, _ ->
                    on?.let { property ->
                        val key = service.iid to property.iid
                        store[key] = !(store[key] as? Boolean ?: false)
                    }
                }
            }
            service.action("toggle-light-mode")?.let {
                service.registerAction("toggle-light-mode") { _, store, _ ->
                    val property = service.property("mode")
                    val values = property?.valueList.orEmpty()
                    if (property != null && values.isNotEmpty()) {
                        val key = service.iid to property.iid
                        val current = values.indexOfFirst { it.value == store[key] }.coerceAtLeast(0)
                        store[key] = values[(current + 1) % values.size].value
                    }
                }
            }
            listOf("brightness-up" to 1.0, "brightness-down" to -1.0).forEach { (actionName, delta) ->
                service.action(actionName)?.let {
                    service.registerAction(actionName) { _, store, _ ->
                        service.property("brightness")?.let { property ->
                            store[service.iid to property.iid] = numberValue(store, service.spec, property, delta)
                        }
                    }
                }
            }
            listOf("color-temperature-up" to 100.0, "color-temperature-down" to -100.0).forEach { (actionName, delta) ->
                service.action(actionName)?.let {
                    service.registerAction(actionName) { _, store, _ ->
                        service.property("color-temperature")?.let { property ->
                            store[service.iid to property.iid] = numberValue(store, service.spec, property, delta)
                        }
                    }
                }
            }
        }
    }
}

class SwitchMockClient(
    mockScope: CoroutineScope,
    specAtt: SpecAtt,
    device: MiotDevice,
) : MockMiotDeviceClient(mockScope, specAtt, device) {
    override fun onInit() {
        services(SWITCH).forEach { service ->
            val on = service.property("on") ?: return@forEach
            setValue(service.spec, on, false)
            service.action("toggle")?.let {
                service.registerAction("toggle") { _, store, _ ->
                    val key = service.iid to on.iid
                    store[key] = !(store[key] as? Boolean ?: false)
                }
            }
        }
    }
}

class MagnetSensorMockClient(
    mockScope: CoroutineScope,
    specAtt: SpecAtt,
    device: MiotDevice,
) : MockMiotDeviceClient(mockScope, specAtt, device) {
    override fun onInit() {
        setValue(MAGNET_SENSOR, "contact-state", false)
        setDescription(BATTERY, "battery-level", "Fully")
    }
}

class MediaMockClient(
    mockScope: CoroutineScope,
    specAtt: SpecAtt,
    device: MiotDevice,
) : MockMiotDeviceClient(mockScope, specAtt, device) {
    override fun onInit() {
        setFirst(SPEAKER, "volume", 40)
        setFirst(SPEAKER, "mute", false)
        setDescription(PLAY_CONTROL, "playing-state", "Stop", "Pause")
        setValue("microphone", "mute", false)

        services(PLAY_CONTROL).forEach { service ->
            fun setPlaying(store: MockStore, vararg descriptions: String) =
                updateStatus(store, service.spec, *descriptions)
            listOf("play" to arrayOf("Playing"), "pause" to arrayOf("Pause", "Paused")).forEach { (name, state) ->
                service.action(name)?.let {
                    service.registerAction(name) { _, store, _ -> setPlaying(store, *state) }
                }
            }
            listOf("next", "previous").forEach { name ->
                service.action(name)?.let {
                    service.registerAction(name) { _, store, _ -> setPlaying(store, "Playing") }
                }
            }
            listOf("volume-up" to 1.0, "volume-down" to -1.0).forEach { (name, delta) ->
                service.action(name)?.let {
                    service.registerAction(name) { _, store, _ ->
                        services(SPEAKER).forEach { speaker ->
                            speaker.property("volume")?.let { property ->
                                store[speaker.iid to property.iid] = numberValue(store, speaker.spec, property, delta)
                            }
                        }
                    }
                }
            }
        }
    }
}

class ProgramApplianceMockClient(
    mockScope: CoroutineScope,
    specAtt: SpecAtt,
    device: MiotDevice,
) : MockMiotDeviceClient(mockScope, specAtt, device) {
    override fun onInit() {
        services(WASHER).forEach { service -> initialize(service) }
        specAtt.services.filter { it.name in setOf("dryer", "dishwasher", "air-fryer", "cooker", "oven") }
            .map { this@ProgramApplianceMockClient.service(it.iid) }
            .filterNotNull()
            .forEach(::initialize)
    }

    private fun initialize(service: miwu.support.mock.MockService) {
        setDescription(service.spec, "status", "Off", "Idle")
        setDescription(service.spec, "run-status", "Not Run", "Idle")
        setDescription(service.spec, "fault", "No Faults")
        service.property("on")?.let { setValue(service.spec, it, false) }
        service.property("left-time")?.let { setValue(service.spec, it, 0) }
        service.property("door-state")?.let { setValue(service.spec, it, it.valueList?.firstOrNull()?.value) }

        service.registerProperty("on") { _, store, origin ->
            val enabled = origin as? Boolean ?: return@registerProperty
            service.property("on")?.let { store[service.iid to it.iid] = enabled }
            if (enabled) start(service, store) else stop(service, store)
        }
        listOf("start-wash", "start-dry", "start", "one-click-wash").forEach { name ->
            service.action(name)?.let {
                service.registerAction(name) { _, store, _ ->
                    delay(250)
                    start(service, store)
                }
            }
        }
        listOf("pause").forEach { name ->
            service.action(name)?.let {
                service.registerAction(name) { _, store, _ -> pause(service, store) }
            }
        }
        listOf("stop-washing", "stop", "cancel").forEach { name ->
            service.action(name)?.let {
                service.registerAction(name) { _, store, _ -> stop(service, store) }
            }
        }
    }

    private fun start(service: miwu.support.mock.MockService, store: MockStore) {
        service.property("on")?.let { store[service.iid to it.iid] = true }
        updateStatus(store, service.spec, "Busy", "Running", "Washing", "Performing Scheduled Task")
        service.property("run-status")?.let { property ->
            property.value("Washing", "Running", "Performing Scheduled Task")?.let { store[service.iid to property.iid] = it }
        }
        service.property("left-time")?.let { property -> store[service.iid to property.iid] = property.normalizeValue(45) }
    }

    private fun pause(service: miwu.support.mock.MockService, store: MockStore) {
        updateStatus(store, service.spec, "Paused", "Pause")
        service.property("run-status")?.let { property ->
            property.value("Paused", "Pause")?.let { store[service.iid to property.iid] = it }
        }
    }

    private fun stop(service: miwu.support.mock.MockService, store: MockStore) {
        service.property("on")?.let { store[service.iid to it.iid] = false }
        updateStatus(store, service.spec, "Off", "Idle", "Completed")
        service.property("run-status")?.let { property ->
            property.value("Not Run", "Idle")?.let { store[service.iid to property.iid] = it }
        }
        service.property("left-time")?.let { property -> store[service.iid to property.iid] = property.normalizeValue(0) }
    }
}

class VacuumMockClient(
    mockScope: CoroutineScope,
    specAtt: SpecAtt,
    device: MiotDevice,
) : MockMiotDeviceClient(mockScope, specAtt, device) {
    override fun onInit() {
        services("vacuum-cleaner").forEach { service ->
            val status = service.property("status") ?: return@forEach
            val idle = status.value("Idle") ?: return@forEach
            val collecting = status.value("DustCollection") ?: return@forEach
            service.update("status", idle)
            service.registerAction("start-dust-arrest") { _, store, _ ->
                store[service.iid to status.iid] = collecting
            }
            service.registerAction("stop-dust-arrest") { _, store, _ ->
                store[service.iid to status.iid] = idle
            }
        }
        setFirst("filter", "filter-life-level", 75)
        services(VACUUM).forEach { service ->
            statusProperty(service.spec)?.let { property ->
                property.value("Idle", "Stop", "Standby")?.let { update(service.iid to property.iid, it) }
            }
            listOf("start-sweep", "start-sweep-mop", "start-only-sweep", "continue-sweep").forEach { name ->
                service.action(name)?.let {
                    service.registerAction(name) { _, store, _ ->
                        delay(250)
                        updateStatus(store, service.spec, "Sweeping", "Sweeping and Mopping", "Mopping")
                    }
                }
            }
            listOf("pause-sweeping", "pause").forEach { name ->
                service.action(name)?.let {
                    service.registerAction(name) { _, store, _ -> updateStatus(store, service.spec, "Paused", "Pause") }
                }
            }
            listOf("stop-sweeping", "stop-working").forEach { name ->
                service.action(name)?.let {
                    service.registerAction(name) { _, store, _ -> updateStatus(store, service.spec, "Idle", "Stop") }
                }
            }
            listOf("stop-and-gocharge", "start-charge").forEach { name ->
                service.action(name)?.let {
                    service.registerAction(name) { _, store, _ -> updateStatus(store, service.spec, "Go Charging", "Charging") }
                }
            }
        }
        services(BATTERY).forEach { service ->
            service.property("battery-level")?.let { update(service.iid to it.iid, 80) }
            service.property("charging-state")?.let { property ->
                property.value("Not Charging", "Not Chargeable")?.let { update(service.iid to property.iid, it) }
            }
        }
    }
}

class ChargerMockClient(
    mockScope: CoroutineScope,
    specAtt: SpecAtt,
    device: MiotDevice,
) : MockMiotDeviceClient(mockScope, specAtt, device) {
    override fun onInit() {
        if (specAtt.type !in AP01_TYPES) return

        services("charger").forEach { service ->
            setDescription(service.spec, "scene-mode", "AI")
            CHARGER_PORTS.forEachIndexed { index, (propertyName, watts) ->
                val property = service.property(propertyName) ?: return@forEachIndexed
                setValue(service.spec, property, index == 0)
                service.registerProperty(propertyName) { _, store, origin ->
                    store[service.iid to property.iid] = origin
                    val total = CHARGER_PORTS.sumOf { (name, value) ->
                        val port = service.property(name)
                        if (port != null && store[service.iid to port.iid] == true) value else 0
                    }
                    service.property("total-power")?.let { totalPower ->
                        store[service.iid to totalPower.iid] = totalPower.normalizeValue(total)
                    }
                }
            }
            service.property("total-power")?.let { totalPower ->
                val initial = CHARGER_PORTS.first().second
                setValue(service.spec, totalPower, totalPower.normalizeValue(initial))
            }
        }
    }

    private companion object {
        val AP01_TYPES = setOf(
            "urn:miot-spec-v2:device:electric-power:0000A0BA:njcuk-ap01:1",
            "urn:miot-spec-v2:device:electric-power:0000A0BA:njcuk-ap01:2",
            "urn:miot-spec-v2:device:electric-power:0000A0BA:njcuk-ap01:3",
        )
        val CHARGER_PORTS = listOf(
            "port-one-switch" to 65,
            "port-two-switch" to 45,
            "port-three-switch" to 30,
            "port-four-switch" to 18,
        )
    }
}
