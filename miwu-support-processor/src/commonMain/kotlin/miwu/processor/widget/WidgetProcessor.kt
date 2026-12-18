package miwu.processor.widget

import com.google.devtools.ksp.getAllSuperTypes
import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSAnnotation
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSType
import com.squareup.kotlinpoet.*
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.ksp.toClassName
import com.squareup.kotlinpoet.ksp.writeTo
import miwu.annotation.Widget
import miwu.annotation.LayoutBindingKind
import miwu.annotation.LayoutChild
import miwu.annotation.ValueList
import miwu.processor.MiwuProcessor
import kotlin.reflect.KClass

internal class WidgetProcessor(
    private val options: Map<String, String>,
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger
) : MiwuProcessor() {

    override fun onProcess(resolver: Resolver): List<KSAnnotated> {
        val widgetMappings = collectWidgetMappings(resolver)
        generateRegistries(widgetMappings)
        generateLayoutRegistry(resolver)
        return emptyList()
    }

    private fun generateLayoutRegistry(resolver: Resolver) {
        val widgets = resolver.getSymbolsWithAnnotation(Widget::class.qualifiedName!!)
            .filterIsInstance<KSClassDeclaration>()
            .filter { it.hasSupertype(MIWU_LAYOUT) }
            .sortedBy { it.qualifiedName?.asString() }
            .toList()
        val layoutNames = widgets.mapTo(mutableSetOf()) { it.qualifiedName?.asString() }
        resolver.getSymbolsWithAnnotation(LayoutChild::class.qualifiedName!!)
            .filterIsInstance<KSClassDeclaration>()
            .filter { it.qualifiedName?.asString() !in layoutNames }
            .forEach { logger.error("@LayoutChild 只能用于标记了 @Widget 的 MiwuLayout", it) }
        if (widgets.isEmpty()) return

        val nested = mutableMapOf<ClassName, MutableSet<ClassName>>()
        val bindings = CodeBlock.builder().add("mapOf(\n").indent()
        for (layout in widgets) {
            val annotations = layout.annotations.toList()
            val children = annotations.filter { it.isAnnotation(LayoutChild::class) }
            val anchor = annotations.asSequence().extractBindings(ANNOTATION_BIND).singleOrNull()
            if (anchor == null || anchor.type == BindingType.UNKNOWN ||
                anchor.service.isBlank() || anchor.item.isBlank() ||
                anchor.service == "*" || anchor.item == "*"
            ) {
                logger.error("MiwuLayout 必须声明一个明确的 Property 或 Action 主绑定", layout)
                continue
            }
            if (annotations.any { it.isAnnotation(ValueList::class) }) {
                logger.error("MiwuLayout 只创建一个实例，不能声明 @ValueList", layout)
                continue
            }
            if (children.isEmpty()) continue

            bindings.add("%T::class to listOf(\n", layout.toClassName()).indent()
            val names = mutableSetOf<String>()
            for (child in children) {
                val name = child.getArgumentValue("name") as? String
                val service = child.getArgumentValue("service") as? String
                val item = child.getArgumentValue("item") as? String
                val widget = (child.getArgumentValue("widget") as? KSType)?.declaration as? KSClassDeclaration
                val kind = when (val value = child.getArgumentValue("kind")) {
                    is KSType -> value.declaration.simpleName.asString()
                    is KSClassDeclaration -> value.simpleName.asString()
                    else -> null
                }
                if (name.isNullOrBlank() || service.isNullOrBlank() || item.isNullOrBlank() ||
                    service == "*" || item == "*" || LayoutBindingKind.entries.none { it.name == kind }
                ) {
                    logger.error("子组件必须声明名称和明确的 Property 或 Action 绑定", child)
                    continue
                }
                if (!names.add(name)) {
                    logger.error("子组件名称重复：$name", child)
                    continue
                }
                if (widget == null || !widget.hasSupertype(MiwuWidget) ||
                    widget.qualifiedName?.asString() == MiwuWidget.canonicalName ||
                    widget.qualifiedName?.asString() == MIWU_LAYOUT.canonicalName ||
                    widget.annotations.none { it.isAnnotation(Widget::class) } ||
                    widget.annotations.any { it.isAnnotation(ValueList::class) }
                ) {
                    logger.error("子组件必须是单实例 @Widget，不能使用 @ValueList", child)
                    continue
                }
                if (widget.hasSupertype(MIWU_LAYOUT)) {
                    val childAnchor = widget.annotations.extractBindings(ANNOTATION_BIND).singleOrNull()
                    if (childAnchor == null || childAnchor.type.name != kind ||
                        childAnchor.service != service || childAnchor.item != item
                    ) {
                        logger.error("子布局 $name 的主绑定与 @LayoutChild 不一致", child)
                        continue
                    }
                    nested.getOrPut(layout.toClassName(), ::mutableSetOf).add(widget.toClassName())
                }
                bindings.add(
                    "%T(%S, %S, %S, %T.%L, ::%T),\n",
                    CHILD_BINDING, name, service, item, LayoutBindingKind::class, kind, widget.toClassName()
                )
            }
            bindings.unindent().add("),\n")
        }
        bindings.unindent().add(")")

        val checked = mutableSetOf<ClassName>()
        val path = linkedSetOf<ClassName>()
        fun checkLayout(layout: ClassName) {
            if (layout in checked) return
            if (!path.add(layout)) {
                logger.error("布局子组件循环引用：${(path.toList() + layout).joinToString(" → ") { it.simpleName }}")
                return
            }
            nested[layout].orEmpty().forEach(::checkLayout)
            path.remove(layout)
            checked.add(layout)
        }
        nested.keys.forEach(::checkLayout)

        val parent = KClass::class.asTypeName().parameterizedBy(
            WildcardTypeName.producerOf(MIWU_LAYOUT.parameterizedBy(STAR))
        )
        val type = Map::class.asClassName().parameterizedBy(
            parent, List::class.asClassName().parameterizedBy(CHILD_BINDING)
        )
        FileSpec.builder(PACKAGE_NAME, "LayoutRegistry")
            .addType(
                TypeSpec.objectBuilder("LayoutRegistry")
                    .addModifiers(KModifier.INTERNAL)
                    .addProperty(PropertySpec.builder("children", type).initializer(bindings.build()).build())
                    .build()
            )
            .build()
            .writeTo(codeGenerator = codeGenerator, aggregating = true)
    }

    private fun KSClassDeclaration.hasSupertype(type: ClassName) =
        getAllSuperTypes().any { it.declaration.qualifiedName?.asString() == type.canonicalName }

    private fun KSAnnotation.isAnnotation(type: KClass<*>) =
        annotationType.resolve().declaration.qualifiedName?.asString() == type.qualifiedName

    private fun collectWidgetMappings(resolver: Resolver): WidgetMappings {
        val propertyMappings = mutableMapOf<ServiceItem, ClassName>()
        val actionMappings = mutableMapOf<ServiceItem, ClassName>()
        resolver.getSymbolsWithAnnotation(Widget::class.qualifiedName!!)
            .filterIsInstance<KSClassDeclaration>()
            .forEach { declaration ->
                try {
                    processWidgetDeclaration(declaration, propertyMappings, actionMappings)
                } catch (e: Exception) {
                    logger.error(
                        "Failed to process widget: ${declaration.qualifiedName?.asString()}",
                        declaration
                    )
                }
            }
        return WidgetMappings(propertyMappings, actionMappings)
    }

    private fun processWidgetDeclaration(
        declaration: KSClassDeclaration,
        propertyMappings: MutableMap<ServiceItem, ClassName>,
        actionMappings: MutableMap<ServiceItem, ClassName>
    ) {
        val annotations = declaration.annotations
        if (annotations.count { it.annotationType.resolve().declaration.qualifiedName?.asString() in REGION_ANNOTATIONS } > 1) {
            logger.error("Widget 只能声明一个页面区域", declaration)
            return
        }
        val services = annotations.extractStringList(ANNOTATION_SERVICE)
        val properties = annotations.extractStringList(ANNOTATION_PROPERTY)
        val actions = annotations.extractStringList(ANNOTATION_ACTION)
        val bindings = annotations.extractBindings(ANNOTATION_BIND)
        if (services.isEmpty() && properties.isEmpty() && actions.isEmpty() && bindings.isEmpty()) {
            return
        }
        val className = declaration.toClassName()
        processBindings(bindings, className, propertyMappings, actionMappings)
        processLegacyAnnotations(
            services,
            properties,
            actions,
            className,
            propertyMappings,
            actionMappings,
            declaration
        )
    }

    private fun MutableMap<ServiceItem, ClassName>.register(key: ServiceItem, widget: ClassName) {
        val previous = put(key, widget)
        if (previous != null && previous != widget) {
            logger.error("重复绑定 ${key.service}/${key.item}：$previous 与 $widget")
        }
    }

    private fun processBindings(
        bindings: List<BindingInfo>,
        className: ClassName,
        propertyMappings: MutableMap<ServiceItem, ClassName>,
        actionMappings: MutableMap<ServiceItem, ClassName>
    ) {
        bindings.forEach { binding ->
            val serviceItem = ServiceItem(binding.service, binding.item)
            when (binding.type) {
                BindingType.PROPERTY -> propertyMappings.register(serviceItem, className)
                BindingType.ACTION -> actionMappings.register(serviceItem, className)
                BindingType.UNKNOWN -> {
                    logger.warn("Unknown binding type for service: ${binding.service}, item: ${binding.item}")
                }
            }
        }
    }

    private fun processLegacyAnnotations(
        services: List<String>,
        properties: List<String>,
        actions: List<String>,
        className: ClassName,
        propertyMappings: MutableMap<ServiceItem, ClassName>,
        actionMappings: MutableMap<ServiceItem, ClassName>,
        declaration: KSClassDeclaration
    ) {
        if (services.isEmpty()) return
        try {
            services.forEachIndexed { index, service ->
                if (index < properties.size && properties[index].isNotBlank()) {
                    propertyMappings.register(ServiceItem(service, properties[index]), className)
                }
                if (index < actions.size && actions[index].isNotBlank()) {
                    actionMappings.register(ServiceItem(service, actions[index]), className)
                }
            }
        } catch (e: Exception) {
            logger.error(
                "Service, Property, and Action annotations must have matching indices in ${className.canonicalName}",
                declaration
            )
        }
    }

    private fun generateRegistries(mappings: WidgetMappings) {
        generateRegistry("property", PROPERTY_REGISTRY_NAME, mappings.propertyMappings)
        generateRegistry("action", ACTION_REGISTRY_NAME, mappings.actionMappings)
    }

    private fun generateRegistry(
        type: String,
        objectName: String,
        classMap: Map<ServiceItem, ClassName>
    ) {
        if (classMap.isEmpty()) {
            logger.info("No mappings found for $objectName, skipping generation")
            return
        }

        val registryCodeBlock = createRegistryCodeBlock(classMap)
        val constructorCodeBlock = createConstructorCodeBlock(classMap)
        val registryObject = createRegistryObject(
            type,
            objectName,
            registryCodeBlock,
            constructorCodeBlock
        )

        FileSpec.builder(PACKAGE_NAME, objectName)
            .addType(registryObject)
            .build()
            .writeTo(codeGenerator = codeGenerator, aggregating = true)
    }

    private fun createRegistryCodeBlock(classMap: Map<ServiceItem, ClassName>): CodeBlock {
        return CodeBlock.builder()
            .add("mapOf(\n")
            .indent()
            .apply {
                classMap.forEach { (serviceItem, className) ->
                    add(
                        "(%S to %S) to %T::class,\n",
                        serviceItem.service,
                        serviceItem.item,
                        className
                    )
                }
            }
            .unindent()
            .add(")")
            .build()
    }

    private fun createConstructorCodeBlock(classMap: Map<ServiceItem, ClassName>): CodeBlock {
        return CodeBlock.builder()
            .add("mapOf(\n")
            .indent()
            .apply {
                classMap.forEach { (serviceItem, className) ->
                    add(
                        "(%S to %S) to ::%T,\n",
                        serviceItem.service,
                        serviceItem.item,
                        className
                    )
                }
            }
            .unindent()
            .add(")")
            .build()
    }

    private fun createRegistryObject(
        type: String,
        objectName: String,
        registryBlock: CodeBlock,
        constructorBlock: CodeBlock
    ): TypeSpec {
        return TypeSpec.objectBuilder(objectName)
            .addProperty(
                PropertySpec.builder("registry", REGISTRY_MAP_TYPE)
                    .initializer(registryBlock)
                    .build()
            )
            .addProperty(
                PropertySpec.builder("constructor", CONSTRUCTOR_MAP_TYPE)
                    .initializer(constructorBlock)
                    .build()
            )
            .addFunction(
                FunSpec.builder("create")
                    .returns(MiwuWidget.parameterizedBy(STAR).copy(nullable = true))
                    .addParameter("namePair", PAIR_TYPE)
                    .addCode("return constructor[namePair]?.invoke()")
                    .build()
            ).addFunction(
                FunSpec.builder("create")
                    .returns(MiwuWidget.parameterizedBy(STAR).copy(nullable = true))
                    .addParameter("service", String::class.asTypeName())
                    .addParameter(type, String::class.asTypeName())
                    .addCode($$"return constructor[service to $$type]?.invoke()")
                    .build()
            )
            .build()
    }

    private fun Sequence<KSAnnotation>.extractStringList(annotationName: String): List<String> {
        return filter { it.shortName.asString() == annotationName }
            .flatMap { annotation ->
                annotation.arguments
                    .filter { it.name?.asString() == "name" }
                    .mapNotNull { it.value as? List<*> }
                    .flatten()
                    .filterIsInstance<String>()
            }
            .toList()
    }

    private fun Sequence<KSAnnotation>.extractBindings(annotationName: String): List<BindingInfo> {
        return filter { it.shortName.asString() == annotationName }
            .mapNotNull { annotation ->
                try {
                    val service =
                        annotation.getArgumentValue("service") as? String ?: return@mapNotNull null
                    val item =
                        annotation.getArgumentValue("item") as? String ?: return@mapNotNull null
                    val typeName = annotation.annotationType.resolve().arguments
                        .firstOrNull()?.type?.resolve()?.declaration?.qualifiedName?.asString()
                        ?: return@mapNotNull null

                    val bindingType = when (typeName) {
                        PROPERTY_ANNOTATION_QUALIFIED_NAME -> BindingType.PROPERTY
                        ACTION_ANNOTATION_QUALIFIED_NAME -> BindingType.ACTION
                        else -> BindingType.UNKNOWN
                    }

                    BindingInfo(service, item, bindingType)
                } catch (e: Exception) {
                    logger.warn("Failed to extract binding info from annotation", annotation)
                    null
                }
            }
            .toList()
    }

    private fun KSAnnotation.getArgumentValue(name: String): Any? {
        return arguments.firstOrNull { it.name?.asString() == name }?.value
    }

    private data class ServiceItem(val service: String, val item: String)
    private data class BindingInfo(val service: String, val item: String, val type: BindingType)
    private data class WidgetMappings(
        val propertyMappings: Map<ServiceItem, ClassName>,
        val actionMappings: Map<ServiceItem, ClassName>
    )

    private enum class BindingType {
        PROPERTY, ACTION, UNKNOWN
    }

    companion object {
        private val MIWU_LAYOUT = ClassName("miwu.support", "MiwuLayout")
        private val CHILD_BINDING = ClassName("miwu.support.layout", "LayoutChildBinding")
        private val REGION_ANNOTATIONS = setOf(
            "miwu.annotation.widget.Header",
            "miwu.annotation.widget.HeaderPanel",
            "miwu.annotation.widget.ControlPanel",
            "miwu.annotation.widget.Body",
            "miwu.annotation.widget.FooterPanel",
            "miwu.annotation.widget.Footer",
        )
        private const val PACKAGE_NAME = "miwu.support.generated.widget"
        private const val PROPERTY_REGISTRY_NAME = "PropertyRegistry"
        private const val ACTION_REGISTRY_NAME = "ActionRegistry"

        private const val ANNOTATION_SERVICE = "Service"
        private const val ANNOTATION_PROPERTY = "Property"
        private const val ANNOTATION_ACTION = "Action"
        private const val ANNOTATION_BIND = "Bind"

        private const val PROPERTY_ANNOTATION_QUALIFIED_NAME = "miwu.annotation.Property"
        private const val ACTION_ANNOTATION_QUALIFIED_NAME = "miwu.annotation.Action"

        private val PAIR_TYPE = Pair::class.asClassName()
            .parameterizedBy(
                String::class.asTypeName(),
                String::class.asTypeName()
            )
        private val REGISTRY_MAP_TYPE = Map::class.asClassName()
            .parameterizedBy(
                PAIR_TYPE,
                KClass::class.asTypeName()
                    .parameterizedBy(
                        WildcardTypeName.producerOf(MiwuWidget.parameterizedBy(STAR))
                    )
            )
        private val CONSTRUCTOR_MAP_TYPE = Map::class.asClassName()
            .parameterizedBy(
                PAIR_TYPE,
                Function0::class.asTypeName()
                    .parameterizedBy(MiwuWidget.parameterizedBy(STAR))
            )
    }
}
