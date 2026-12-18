package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.*
import miwu.miot.model.spec.SpecProperty

@Widget
@Header
@Bind<Property>("environment", "status")
@Bind<Property>("vacuum", "mode")
@Bind<Property>("curtain", "status")
@Bind<Property>("gas-sensor", "status")
class StatusText : IntegerControl() {
    internal override fun accepts(property: SpecProperty) = super.accepts(property) &&
        "read" in property.access && !property.valueList.isNullOrEmpty()
}
