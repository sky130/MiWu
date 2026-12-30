package miwu.support.manager

import miwu.annotation.DeviceServices
import miwu.annotation.LayoutBindingKind
import miwu.annotation.ValueList
import miwu.annotation.Widgets
import miwu.annotation.widget.Body
import miwu.annotation.widget.ControlPanel
import miwu.annotation.widget.Footer
import miwu.annotation.widget.FooterPanel
import miwu.annotation.widget.Header
import miwu.annotation.widget.HeaderPanel
import miwu.icon.Icons
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.spec.SpecAtt
import miwu.support.MiwuLayout
import miwu.support.MiwuWidget
import miwu.support.generated.device.DeviceRegistry
import miwu.support.generated.widget.ActionRegistry
import miwu.support.generated.widget.LayoutRegistry
import miwu.support.generated.widget.PropertyRegistry
import miwu.support.layout.LayoutChildBinding
import miwu.support.layout.MiwuWidgetLayout
import miwu.support.layout.MiwuWidgetLayout.Region
import miwu.support.translate.TranslateHelper
import miwu.support.urn.Urn
import java.util.logging.Logger
import kotlin.reflect.KClass

class WidgetLoader(
    device: MiotDevice,
    private val manager: MiotDeviceManager,
    supportWidget: Set<MiwuWidgetClass>?,
    private val layout: MiwuWidgetLayout,
    private val icons: Icons,
    private val translateHelper: TranslateHelper,
) {
    constructor(
        device: MiotDevice,
        manager: MiotDeviceManager,
        layout: MiwuWidgetLayout,
        icons: Icons,
        translateHelper: TranslateHelper,
    ) : this(device, manager, null, layout, icons, translateHelper)

    private val deviceType = Urn.parseFrom(requireNotNull(device.specType)).name
    private val profile = DeviceRegistry.registry[deviceType]?.java
    private val supportWidget = supportWidget ?: profile?.getAnnotation(Widgets::class.java)?.widgets
        ?.mapTo(mutableSetOf()) { it.java.asSubclass(MiwuWidget::class.java) }.orEmpty()
    private val allowedServices = profile?.getAnnotation(DeviceServices::class.java)?.additional?.toSet()?.plus(deviceType)
    private val logger = Logger.getLogger(WidgetLoader::class.java.name)

    inner class WidgetHolder(val widget: MiwuWidget<*>) {
        fun bind() {
            widget.bind(manager)
            widget.initialize()
        }

        fun recycler() = widget.recycler()
    }

    private fun acceptsService(service: SpecAtt.Service) = allowedServices == null ||
        service.name in allowedServices && (
            service.type.startsWith(SERVICE_PREFIX) || service.isAp01Charger()
        )

    private fun acceptsProperty(service: SpecAtt.Service, property: SpecAtt.Property): Boolean =
        allowedServices == null || property.type.startsWith(PROPERTY_PREFIX) || service.isAp01Charger()

    private fun SpecAtt.Service.isAp01Charger(): Boolean =
        deviceType == "electric-power" &&
            type == "urn:njcuk-spec:service:charger:00007802:njcuk-ap01:1"

    fun loadWidgets(specAtt: SpecAtt): List<WidgetHolder> = buildList {
        val properties = mutableSetOf<Pair<Int, Int>>()
        val actions = mutableSetOf<Pair<Int, Int>>()
        for (service in specAtt.services) {
            if (!acceptsService(service)) continue
            // 空调和地暖可能共用温控器。缺少空调主服务时只取温度，不转发控制。
            val thermostat = deviceType == "air-conditioner" && service.name == "thermostat"
            if (thermostat && specAtt.services.any { it.name == deviceType }) continue
            for (property in service.properties.orEmpty()) {
                if (thermostat && property.name != "temperature") continue
                if (!acceptsProperty(service, property)) continue
                val type = PropertyRegistry.registry[service.name to property.name] ?: continue
                if (type.java !in supportWidget || !properties.add(service.iid to property.iid)) continue
                createPropertyWidgets(type, service, property, specAtt).forEach { widget ->
                    if (widget.isAvailable) add(createHolder(widget, service, specAtt))
                }
            }
            if (thermostat) continue
            for (action in service.actions.orEmpty()) {
                if (allowedServices != null && !action.type.startsWith(ACTION_PREFIX)) continue
                val type = ActionRegistry.registry[service.name to action.name] ?: continue
                if (type.java !in supportWidget || !actions.add(service.iid to action.iid)) continue
                val widget = type.java.getDeclaredConstructor().newInstance()
                configureAction(widget, service, action, specAtt)
                if (widget.isAvailable) add(createHolder(widget, service, specAtt))
            }
        }
    }

    private fun createPropertyWidgets(
        type: KClass<out MiwuWidget<*>>,
        service: SpecAtt.Service,
        property: SpecAtt.Property,
        specAtt: SpecAtt,
        visited: Set<KClass<*>> = emptySet(),
    ): List<MiwuWidget<*>> {
        check(type !in visited) { "@ValueList 的 pointTo 存在循环：${type.qualifiedName}" }
        val pointTo = type.java.getAnnotation(ValueList::class.java)?.pointTo
        if (pointTo == ValueList::class) {
            return property.valueList.orEmpty().distinctBy { property.normalizeValue(it.value) }.mapNotNull { item ->
                val widget = type.java.getDeclaredConstructor().newInstance()
                if (!configureProperty(widget, service, property, specAtt)) return@mapNotNull null
                widget.field.apply {
                    desc = item.description
                    descTranslation = item.descriptionTranslation
                    setDefaultValue(item.value)
                }
                widget
            }
        }
        if (pointTo != null) {
            val widgetType = pointTo.java.asSubclass(MiwuWidget::class.java).kotlin
            return createPropertyWidgets(widgetType, service, property, specAtt, visited + type)
        }
        val widget = type.java.getDeclaredConstructor().newInstance()
        if (!configureProperty(widget, service, property, specAtt)) return emptyList()
        return listOf(widget)
    }

    private fun createHolder(
        widget: MiwuWidget<*>,
        service: SpecAtt.Service,
        specAtt: SpecAtt,
    ): WidgetHolder {
        if (widget is MiwuLayout<*>) attachChildren(widget, service, specAtt)
        layout.add(widget.javaClass.getRegion(), widget)
        return WidgetHolder(widget)
    }

    internal fun attachChildren(
        parent: MiwuLayout<*>,
        anchor: SpecAtt.Service,
        specAtt: SpecAtt,
        bindings: Map<KClass<out MiwuLayout<*>>, List<LayoutChildBinding>> = LayoutRegistry.children,
        ancestors: Set<KClass<*>> = emptySet(),
    ) {
        check(parent::class !in ancestors) { "布局子组件循环引用：${parent::class.simpleName}" }
        for (binding in bindings[parent::class].orEmpty()) {
            // 同名服务跟随父级实例，跨服务绑定只接受唯一匹配。
            val services = if (anchor.name == binding.service) listOf(anchor)
                else specAtt.services.filter { acceptsService(it) && it.name == binding.service }
            val (service, child) = when (binding.kind) {
                LayoutBindingKind.PROPERTY -> {
                    val (service, property) = services.flatMap { service ->
                        service.properties.orEmpty().filter { it.name == binding.item }.map { service to it }
                    }.singleOrNull() ?: continue
                    if (!acceptsProperty(service, property)) continue
                    val widget = binding.create()
                    if (!configureProperty(widget, service, property, specAtt)) continue
                    service to widget
                }
                LayoutBindingKind.ACTION -> {
                    val (service, action) = services.flatMap { service ->
                        service.actions.orEmpty().filter { it.name == binding.item }.map { service to it }
                    }.singleOrNull() ?: continue
                    if (allowedServices != null && !action.type.startsWith(ACTION_PREFIX)) continue
                    service to binding.create().also { configureAction(it, service, action, specAtt) }
                }
            }
            if (child is MiwuLayout<*>) {
                attachChildren(child, service, specAtt, bindings, ancestors + parent::class)
            }
            parent.attachChild(binding.name, child)
        }
    }

    private fun configureProperty(
        widget: MiwuWidget<*>,
        service: SpecAtt.Service,
        property: SpecAtt.Property,
        specAtt: SpecAtt,
    ): Boolean {
        if (!widget.accepts(property)) return false
        configureWidget(widget, service, specAtt)
        widget.field.apply {
            boundProperty = property
            piid = property.iid
            propertyName = property.name
            desc = property.description
            descTranslation = property.descriptionTranslation
            valueOriginUnit = property.unit.orEmpty()
            allowWrite = "write" in property.access
            allowRead = "read" in property.access
            allowNotify = "notify" in property.access
            valueList.addAll(property.valueList.orEmpty())
            property.parsedValueRange?.let(widget::bindRange)
        }
        return true
    }

    private fun configureAction(
        widget: MiwuWidget<*>,
        service: SpecAtt.Service,
        action: SpecAtt.Action,
        specAtt: SpecAtt,
    ) {
        configureWidget(widget, service, specAtt)
        widget.field.apply {
            aiid = action.iid
            actionName = action.name
            desc = action.description
            descTranslation = action.descriptionTranslation
        }
    }

    private fun configureWidget(widget: MiwuWidget<*>, service: SpecAtt.Service, specAtt: SpecAtt) {
        widget.translateHelper = translateHelper
        widget.field.apply {
            siid = service.iid
            serviceName = service.name
            serviceDesc = service.description
            serviceDescTranslation = service.descriptionTranslation
            deviceType = this@WidgetLoader.deviceType
            this.icons = this@WidgetLoader.icons
            if (widget.isMultiAttribute) miotSpecAtt = specAtt
        }
    }

    private fun Class<out MiwuWidget<*>>.getRegion(): Region {
        val regions = annotations.mapNotNull {
            when (it) {
                is Header -> Region.HEADER
                is HeaderPanel -> Region.HEADER_PANEL
                is ControlPanel -> Region.CONTROL_PANEL
                is Body -> Region.BODY
                is FooterPanel -> Region.FOOTER_PANEL
                is Footer -> Region.FOOTER
                else -> null
            }
        }
        if (regions.size > 1) logger.warning("$name 声明了多个页面区域，归入未分类区域")
        return regions.singleOrNull() ?: Region.UNKNOWN
    }

    private companion object {
        const val SERVICE_PREFIX = "urn:miot-spec-v2:service:"
        const val PROPERTY_PREFIX = "urn:miot-spec-v2:property:"
        const val ACTION_PREFIX = "urn:miot-spec-v2:action:"
    }
}
