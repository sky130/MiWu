package miwu.support.layout

import miwu.annotation.LayoutBindingKind
import miwu.support.MiwuWidget

internal class LayoutChildBinding(
    val name: String,
    val service: String,
    val item: String,
    val kind: LayoutBindingKind,
    val create: () -> MiwuWidget<*>,
)
