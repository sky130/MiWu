package miwu.widget

import miwu.annotation.*
import miwu.annotation.widget.*

@Widget
@Header
@Bind<Property>("environment", "status")
@Bind<Property>("vacuum", "mode")
@Bind<Property>("curtain", "status")
@Bind<Property>("gas-sensor", "status")
class StatusText : IntegerControl()
