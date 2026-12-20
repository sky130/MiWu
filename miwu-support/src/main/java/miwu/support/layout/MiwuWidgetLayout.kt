package miwu.support.layout

import miwu.annotation.widget.ControlPanel
import miwu.support.MiwuWidget
import miwu.support.layout.MiwuWidgetLayout.Region.*

/** 按区域组织设备页面上的顶层组件。 */
class MiwuWidgetLayout {
    private val regions = Array(Region.entries.size) { linkedSetOf<MiwuWidget<*>>() }

    internal fun clear() = regions.forEach { it.clear() }

    internal fun add(region: Region, widget: MiwuWidget<*>) {
        regions[region.ordinal].add(widget)
    }

    fun Header(block: (MiwuWidget<*>) -> Unit) = traverse(HEADER, block)

    fun HeaderPanel(block: (MiwuWidget<*>) -> Unit) = traverse(HEADER_PANEL, block)

    fun ControlPanel(block: (MiwuWidget<*>) -> Unit) {
        regions[CONTROL_PANEL.ordinal]
            .sortedBy { it.javaClass.getAnnotation(ControlPanel::class.java)?.order ?: 0 }
            .forEach(block)
    }

    fun Body(block: (MiwuWidget<*>) -> Unit) = traverse(BODY, block)

    fun FooterPanel(block: (MiwuWidget<*>) -> Unit) = traverse(FOOTER_PANEL, block)

    fun Footer(block: (MiwuWidget<*>) -> Unit) = traverse(FOOTER, block)

    fun Unknown(block: (MiwuWidget<*>) -> Unit) = traverse(UNKNOWN, block)

    private fun traverse(region: Region, block: (MiwuWidget<*>) -> Unit) =
        regions[region.ordinal].forEach(block)

    internal enum class Region {
        HEADER, HEADER_PANEL, CONTROL_PANEL, BODY, FOOTER_PANEL, FOOTER, UNKNOWN,
    }
}
