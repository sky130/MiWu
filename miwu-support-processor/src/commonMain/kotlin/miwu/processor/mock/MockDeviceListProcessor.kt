package miwu.processor.mock

import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.symbol.KSAnnotated
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.MemberName
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.asClassName
import com.squareup.kotlinpoet.ksp.writeTo
import miwu.processor.MiwuProcessor
import java.io.File

internal data class MockDeviceConfig(
    val enabled: Boolean,
    val devices: List<MockDevice>,
)

internal data class MockDevice(
    val name: String,
    val did: String,
    val model: String,
    val specType: String,
    val category: String,
    val description: String?,
    val isOnline: Boolean,
    val mac: String,
    val uid: String,
    val roomName: String?,
)

private data class MockDeviceDraft(
    val line: Int,
    val fields: LinkedHashMap<String, String?> = linkedMapOf(),
)

private const val DEFAULT_CATEGORY = "other"
private const val DEFAULT_MAC = "00:00:00:00:00:00"
private const val DEFAULT_UID = "114514"
private const val ROOT_INDENT = 0
private const val DEVICE_INDENT = 2
private const val DEVICE_FIELD_INDENT = 4
private val DID_PATTERN = Regex("mock-[a-z0-9][a-z0-9-]*")
private val MODEL_PATTERN = Regex("[a-z0-9][a-z0-9._-]*")
private val TOKEN_PATTERN = Regex("[a-z][a-z0-9-]*")
private val MAC_PATTERN = Regex("[0-9A-Fa-f]{2}(:[0-9A-Fa-f]{2}){5}")
private val SPEC_TYPE_PATTERN = Regex(
    "urn:miot-spec-v2:device:[a-z0-9-]+:0000[A-Fa-f0-9]{4}:[a-z0-9._-]+:[0-9]+(?::[A-Fa-f0-9]{8})?"
)
private val DEVICE_KEYS = setOf(
    "name",
    "did",
    "model",
    "specType",
    "category",
    "description",
    "isOnline",
    "mac",
    "uid",
    "roomName",
)

internal fun parseMockDeviceConfig(lines: List<String>): MockDeviceConfig {
    var enabled = true
    var enabledSeen = false
    var devicesSeen = false
    var inDevices = false
    var currentDevice: MockDeviceDraft? = null
    val devices = mutableListOf<MockDeviceDraft>()

    lines.forEachIndexed { index, rawLine ->
        require('\t' !in rawLine) {
            yamlError(index, "tabs are not supported for indentation")
        }
        val line = rawLine.stripYamlComment(index).trimEnd()
        if (line.isBlank()) return@forEachIndexed

        val indent = line.takeWhile { it == ' ' }.length
        if (indent != line.takeWhile(Char::isWhitespace).length) {
            yamlError(index, "indentation must use spaces")
        }
        val content = line.trim()

        when {
            indent == ROOT_INDENT -> {
                currentDevice = null
                val (key, value) = content.parseField(index)
                when (key) {
                    "enabled" -> {
                        if (enabledSeen) yamlError(index, "duplicate root key: enabled")
                        enabledSeen = true
                        enabled = value?.toBooleanYaml()
                            ?: yamlError(index, "enabled must be true or false")
                    }

                    "devices" -> {
                        if (devicesSeen) yamlError(index, "duplicate root key: devices")
                        if (value != null) yamlError(index, "devices must not have an inline value")
                        devicesSeen = true
                        inDevices = true
                    }

                    else -> yamlError(index, "unsupported root key: $key")
                }
            }

            !inDevices -> yamlError(index, "mock device fields must be under devices")

            indent == DEVICE_INDENT && (content == "-" || content.startsWith("- ")) -> {
                val device = MockDeviceDraft(line = index + 1)
                devices += device
                currentDevice = device
                content.removePrefix("-").trim().takeIf(String::isNotEmpty)?.let { field ->
                    device.putField(index, field)
                }
            }

            indent == DEVICE_FIELD_INDENT -> {
                val device = currentDevice ?: yamlError(index, "device field must start with '-'")
                device.putField(index, content)
            }

            else -> yamlError(index, "expected a device at two spaces or a field at four spaces")
        }
    }

    if (!devicesSeen) yamlError(lines.size - 1, "missing root key: devices")

    val parsedDevices = devices.map(MockDeviceDraft::toMockDevice)
    parsedDevices.groupBy(MockDevice::did)
        .filterValues { it.size > 1 }
        .keys
        .firstOrNull()
        ?.let { duplicateDid ->
            error("mock-devices.yaml contains duplicate did: $duplicateDid")
        }

    return MockDeviceConfig(
        enabled = enabled,
        devices = parsedDevices,
    )
}

internal class MockDeviceListProcessor(
    private val options: Map<String, String>,
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
) : MiwuProcessor() {

    override fun onProcess(resolver: Resolver): List<KSAnnotated> {
        val filePath = options[OPTION_FILE_PATH] ?: return emptyList()
        val gradleEnabled = options[OPTION_ENABLED] != "false"
        val config = if (gradleEnabled) {
            loadConfig(filePath)
        } else {
            MockDeviceConfig(enabled = false, devices = emptyList())
        }

        generate(config.copy(enabled = gradleEnabled && config.enabled))
        return emptyList()
    }

    private fun loadConfig(filePath: String): MockDeviceConfig {
        val file = File(filePath)
        if (!file.isFile) {
            logger.error("$filePath not found")
            return MockDeviceConfig(enabled = false, devices = emptyList())
        }

        return parseMockDeviceConfig(file.readLines())
    }

    private fun generate(config: MockDeviceConfig) {
        FileSpec.builder(GENERATED_PACKAGE, OBJECT_NAME)
            .addType(
                TypeSpec.objectBuilder(OBJECT_NAME)
                    .addProperty(
                        PropertySpec.builder("enabled", Boolean::class, KModifier.CONST)
                            .initializer("%L", config.enabled)
                            .build()
                    )
                    .addProperty(
                        PropertySpec.builder(
                            "devices",
                            List::class.asClassName().parameterizedBy(MiotDevice),
                        )
                            .initializer(createDevicesCode(config.devices))
                            .build()
                    )
                    .addProperty(
                        PropertySpec.builder(
                            "rooms",
                            Map::class.asClassName().parameterizedBy(
                                String::class.asClassName(),
                                String::class.asClassName(),
                            ),
                        )
                            .initializer(createRoomsCode(config.devices))
                            .build()
                    )
                    .addProperty(
                        PropertySpec.builder(
                            "categories",
                            Map::class.asClassName().parameterizedBy(
                                String::class.asClassName(),
                                String::class.asClassName(),
                            ),
                        )
                            .initializer(createCategoriesCode(config.devices))
                            .build()
                    )
                    .addProperty(
                        PropertySpec.builder(
                            "descriptions",
                            Map::class.asClassName().parameterizedBy(
                                String::class.asClassName(),
                                String::class.asClassName(),
                            ),
                        )
                            .initializer(createDescriptionsCode(config.devices))
                            .build()
                    )
                    .build()
            )
            .build()
            .writeTo(codeGenerator = codeGenerator, aggregating = false)
    }

    private fun createDevicesCode(devices: List<MockDevice>): CodeBlock {
        if (devices.isEmpty()) return CodeBlock.of("emptyList()")

        return CodeBlock.builder()
            .add("listOf(\n")
            .indent()
            .apply {
                devices.forEach { device ->
                    add("%M(\n", MockMiotDevice)
                    indent()
                    add("name = %S,\n", device.name)
                    add("did = %S,\n", device.did)
                    add("model = %S,\n", device.model)
                    add("specType = %S,\n", device.specType)
                    add("isOnline = %L,\n", device.isOnline)
                    add("mac = %S,\n", device.mac)
                    add("uid = %S,\n", device.uid)
                    unindent()
                    add("),\n")
                }
            }
            .unindent()
            .add(")")
            .build()
    }

    private fun createRoomsCode(devices: List<MockDevice>): CodeBlock {
        val rooms = devices.mapNotNull { device ->
            device.roomName?.let { roomName -> device.did to roomName }
        }
        return createStringMapCode(rooms)
    }

    private fun createCategoriesCode(devices: List<MockDevice>): CodeBlock {
        return createStringMapCode(devices.map { it.did to it.category })
    }

    private fun createDescriptionsCode(devices: List<MockDevice>): CodeBlock {
        return createStringMapCode(devices.mapNotNull { device ->
            device.description?.let { description -> device.did to description }
        })
    }

    private fun createStringMapCode(entries: List<Pair<String, String>>): CodeBlock {
        if (entries.isEmpty()) return CodeBlock.of("emptyMap()")

        return CodeBlock.builder()
            .add("mapOf(\n")
            .indent()
            .apply {
                entries.forEach { (key, value) ->
                    add("%S to %S,\n", key, value)
                }
            }
            .unindent()
            .add(")")
            .build()
    }

    private companion object {
        private const val OPTION_ENABLED = "miwu.mock.enabled"
        private const val OPTION_FILE_PATH = "miwu.mock.filePath"
        private const val GENERATED_PACKAGE = "com.github.miwu.mock"
        private const val OBJECT_NAME = "GeneratedMockDevices"
        private val MiotDevice = ClassName("miwu.miot.model.miot", "MiotDevice")
        private val MockMiotDevice = MemberName("miwu.support.mock", "MockMiotDevice")
    }
}

private fun MockDeviceDraft.putField(index: Int, content: String) {
    val (key, value) = content.parseField(index)
    if (key !in DEVICE_KEYS) {
        yamlError(index, "unsupported device key: $key")
    }
    if (fields.containsKey(key)) yamlError(index, "duplicate device key: $key")
    fields[key] = value
}

private fun MockDeviceDraft.toMockDevice(): MockDevice {
    fun required(key: String): String {
        return fields[key]?.takeIf(String::isNotBlank)
            ?: yamlError(line - 1, "device missing required key: $key")
    }

    val name = required("name")
    val did = required("did")
    val model = required("model")
    val specType = required("specType")
    val category = fields["category"]?.takeIf(String::isNotBlank) ?: DEFAULT_CATEGORY
    val description = fields["description"]?.takeIf(String::isNotBlank)
    val isOnline = fields["isOnline"]?.let {
        it.toBooleanYaml() ?: yamlError(line - 1, "isOnline must be true or false")
    } ?: true
    val mac = fields["mac"]?.takeIf(String::isNotBlank) ?: DEFAULT_MAC
    val uid = fields["uid"]?.takeIf(String::isNotBlank) ?: DEFAULT_UID
    val roomName = fields["roomName"]?.takeIf(String::isNotBlank)

    if (!DID_PATTERN.matches(did)) yamlError(line - 1, "did must start with mock- and use lowercase letters, digits, or '-'")
    if (!MODEL_PATTERN.matches(model)) yamlError(line - 1, "model contains unsupported characters")
    if (!SPEC_TYPE_PATTERN.matches(specType)) yamlError(line - 1, "specType is not a released MIoT device URN")
    if (!TOKEN_PATTERN.matches(category)) yamlError(line - 1, "category must use lowercase letters, digits, or '-'")
    if ('\n' in name || '\r' in name) yamlError(line - 1, "name must be a single line")
    if ('\n' in description.orEmpty() || '\r' in description.orEmpty()) {
        yamlError(line - 1, "description must be a single line")
    }
    if (!MAC_PATTERN.matches(mac)) yamlError(line - 1, "mac must use the form 00:00:00:00:00:00")
    if (uid.toLongOrNull() == null) yamlError(line - 1, "uid must be a decimal number")

    return MockDevice(
        name = name,
        did = did,
        model = model,
        specType = specType,
        category = category,
        description = description,
        isOnline = isOnline,
        mac = mac,
        uid = uid,
        roomName = roomName,
    )
}

private fun String.parseField(index: Int): Pair<String, String?> {
    val separator = indexOf(':')
    if (separator <= 0) yamlError(index, "expected key: value")
    val key = substring(0, separator).trim()
    val rawValue = substring(separator + 1).trim()
    return key to rawValue.takeIf(String::isNotEmpty)?.parseYamlScalar(index)
}

private fun String.parseYamlScalar(index: Int): String? {
    if (this == "null" || this == "~") return null
    if (firstOrNull() == '"' || firstOrNull() == '\'') {
        val quote = first()
        if (lastOrNull() != quote) yamlError(index, "quoted value is not closed")
        return when (quote) {
            '"' -> substring(1, lastIndex).replace("\\\"", "\"").replace("\\\\", "\\")
            '\'' -> substring(1, lastIndex).replace("''", "'")
            else -> this
        }
    }
    return this
}

private fun String.stripYamlComment(index: Int): String {
    var singleQuoted = false
    var doubleQuoted = false
    var escaped = false
    var cursor = 0

    while (cursor < length) {
        val char = this[cursor]
        when {
            char == '\'' && !doubleQuoted -> {
                if (singleQuoted && cursor + 1 < length && this[cursor + 1] == '\'') {
                    cursor++
                } else {
                    singleQuoted = !singleQuoted
                }
            }

            char == '"' && !singleQuoted && !escaped -> doubleQuoted = !doubleQuoted
            char == '\\' && doubleQuoted -> escaped = !escaped
            char == '#' && !singleQuoted && !doubleQuoted -> return substring(0, cursor)
            char != '\\' -> escaped = false
        }
        cursor++
    }

    if (singleQuoted || doubleQuoted) yamlError(index, "quoted value is not closed")
    return this
}

private fun String.toBooleanYaml(): Boolean? {
    return when (lowercase()) {
        "true" -> true
        "false" -> false
        else -> null
    }
}

private fun yamlError(index: Int, message: String): Nothing {
    error("mock-devices.yaml line ${index.coerceAtLeast(0) + 1}: $message")
}
