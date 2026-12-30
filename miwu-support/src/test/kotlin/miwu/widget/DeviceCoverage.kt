package miwu.widget

import java.io.File
import kotlinx.serialization.json.Json
import miwu.miot.model.spec.SpecAtt
import miwu.support.generated.device.DeviceRegistry
import miwu.support.urn.Urn

/** 读取目录内已下载的公开实例，按实际装载结果输出可回放的清单。 */
fun main(args: Array<String>) {
    val directory = File(args[0])
    val json = Json { ignoreUnknownKeys = true }
    val specs = directory.listFiles().orEmpty().filter { it.extension == "json" }.sortedBy { it.name }
    require(specs.isNotEmpty()) { "找不到实例 JSON 文件：$directory" }
    val output = File(args[1])
    output.parentFile.mkdirs()
    output.bufferedWriter().use { report ->
        for (file in specs) {
            val spec = try {
                json.decodeFromString(SpecAtt.serializer(), file.readText()).apply { initVariable() }
            } catch (error: Exception) {
                report.appendLine("${file.nameWithoutExtension}\tfalse\t!parse:${error::class.simpleName}")
                continue
            }
            val type = try {
                Urn.parseFrom(spec.type).name
            } catch (error: Exception) {
                report.appendLine("${spec.type}\tfalse\t!urn:${error::class.simpleName}")
                continue
            }
            val widgets = try {
                loadDeviceWidgets(spec)
            } catch (error: Exception) {
                report.appendLine("${spec.type}\t${type in DeviceRegistry.registry}\t!load:${error::class.simpleName}")
                continue
            }
            val keys = widgets.map { widget ->
                val service = spec.services.single { it.iid == widget.siid }
                val key = if (widget.aiid >= 0) {
                    val action = service.actions.orEmpty().single { it.iid == widget.aiid }
                    "a${action.iid}:${action.name}"
                } else {
                    val property = service.properties.orEmpty().single { it.iid == widget.piid }
                    val raw = property.getDefaultValue()
                    widget.dispatchProperty(service.iid, property.iid, raw)
                    if (widget is ApplianceReading) check(widget.label.isNotBlank()) { spec.type }
                    "p${property.iid}:${property.name}"
                }
                val writable = widget.aiid >= 0 || widget.allowWrite && widget !is Text && widget !is StatusText &&
                    widget !is MotorReading && widget !is MediaPlayingState
                "${widget.siid}.$key@${service.name}${if (writable) "+" else ""}"
            }
            widgets.forEach { it.recycler() }
            report.appendLine("${spec.type}\t${type in DeviceRegistry.registry}\t${keys.distinct().joinToString(",")}")
        }
    }
}
