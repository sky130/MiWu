package miwu.widget

import miwu.annotation.Bind
import miwu.annotation.Property
import miwu.annotation.Widget
import miwu.annotation.widget.Body
import miwu.miot.model.spec.SpecProperty

@Widget
@Body
@Bind<Property>("switch", "on")
@Bind<Property>("card-switch", "on")
class PowerSwitchButton : SwitchButton() {
    override val isMultiAttribute = true

    internal override fun accepts(property: SpecProperty) =
        super.accepts(property) && "write" in property.access &&
            property.type.startsWith("urn:miot-spec-v2:property:on:")

    // 注册表只匹配名称。部分排插的私有服务也叫 switch/on，绑定后还需核对服务命名空间。
    private val channels by lazy {
        val expectedService = if (deviceType == "card-switch") "card-switch" else "switch"
        miotSpecAtt.services.filter { service ->
            service.type.startsWith("urn:miot-spec-v2:service:$expectedService:") &&
                service.properties.orEmpty().any(::accepts)
        }.associate { it.iid to it.descriptionTranslation.ifBlank { it.description }.trim() }
    }

    internal override val isAvailable get() = siid in channels

    override val title: String
        get() {
            if (channels.size < 2) return super.title
            val channel = channels[siid] ?: return super.title
            val name = serviceDescriptionTranslation.ifBlank { channel }.trim()
            if (name.isNotBlank() && channels.values.count { it == channel } == 1) return name
            return "${name.ifBlank { super.title }} ${channels.keys.indexOf(siid) + 1}".trim()
        }
}
