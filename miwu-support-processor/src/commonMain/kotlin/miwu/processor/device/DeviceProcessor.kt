package miwu.processor.device

import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.ksp.toClassName
import com.squareup.kotlinpoet.ksp.writeTo
import miwu.annotation.Device
import miwu.processor.MiwuProcessor
import kotlin.reflect.KClass

internal class DeviceProcessor(
    private val options: Map<String, String>,
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
) : MiwuProcessor() {


    override fun onProcess(resolver: Resolver): List<KSAnnotated> {
        val deviceMap = collectDeviceClasses(resolver)
        if (deviceMap.isNotEmpty()) {
            generateDeviceRegistry(deviceMap)
        }
        return emptyList()
    }

    private fun collectDeviceClasses(resolver: Resolver): Map<String, ClassName> {
        val devices = sortedMapOf<String, ClassName>()
        resolver.getSymbolsWithAnnotation(Device::class.qualifiedName!!)
            .filterIsInstance<KSClassDeclaration>()
            .forEach { declaration ->
                for (model in declaration.deviceNames()) {
                    val previous = devices.put(model, declaration.toClassName())
                    if (model.isBlank() || previous != null) {
                        logger.error("设备类型为空或重复注册：$model ($previous)", declaration)
                    }
                }
            }
        return devices
    }

    private fun generateDeviceRegistry(deviceMap: Map<String, ClassName>) {
        val mapType = createMapType()
        val registryCodeBlock = createRegistryCodeBlock(deviceMap)
        val registry = TypeSpec.objectBuilder(OBJECT_NAME)
            .addProperty(
                PropertySpec.builder("registry", mapType)
                    .initializer(registryCodeBlock)
                    .build()
            )
            .build()
        FileSpec.builder(PACKAGE_NAME, OBJECT_NAME)
            .addType(registry)
            .build()
            .writeTo(codeGenerator = codeGenerator, aggregating = true)
    }

    private fun createMapType(): ParameterizedTypeName {
        return Map::class.asClassName()
            .parameterizedBy(
                String::class.asTypeName(),
                KClass::class.asTypeName()
                    .parameterizedBy(WildcardTypeName.producerOf(MiwuDevice))
            )
    }

    private fun createRegistryCodeBlock(deviceMap: Map<String, ClassName>): CodeBlock {
        return CodeBlock.builder()
            .add("mapOf(\n")
            .indent()
            .apply {
                deviceMap.forEach { (model, className) ->
                    add("%S to %T::class,\n", model, className)
                }
            }
            .unindent()
            .add(")")
            .build()
    }

    companion object {
        private const val OBJECT_NAME = "DeviceRegistry"
        private const val PACKAGE_NAME = "miwu.support.generated.device"
    }
}

// 同一套组件可供多个设备类型复用，Mock 与正式注册必须使用相同的键。
internal fun KSClassDeclaration.deviceNames(): List<String> = annotations
    .filter { it.annotationType.resolve().declaration.qualifiedName?.asString() == Device::class.qualifiedName }
    .mapNotNull { it.arguments.firstOrNull { arg -> arg.name?.asString() == "model" }?.value as? String }
    .toList()
