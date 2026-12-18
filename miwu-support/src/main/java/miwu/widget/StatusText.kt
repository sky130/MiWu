package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.*
import miwu.miot.model.spec.SpecProperty

@Widget
@Header
@Bind<Property>("environment", "status")
@Bind<Property>("vacuum", "status")
@Bind<Property>("vacuum", "mode")
@Bind<Property>("curtain", "status")
@Bind<Property>("gas-sensor", "status")
class StatusText : IntegerControl() {
    override val isMultiAttribute = true
    override val allowWrite get() = false

    internal override fun accepts(property: SpecProperty) = super.accepts(property) &&
        "read" in property.access && !property.valueList.isNullOrEmpty()

    internal override val isAvailable get() = serviceName != "vacuum" ||
        getService(serviceName)?.vacuumStatus()?.iid == piid
}
