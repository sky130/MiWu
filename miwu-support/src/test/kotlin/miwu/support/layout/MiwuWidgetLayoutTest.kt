package miwu.support.layout

import miwu.support.MiwuWidget
import miwu.support.layout.MiwuWidgetLayout.Region
import miwu.widget.FanLevelController
import miwu.widget.NumberValueController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MiwuWidgetLayoutTest {
    @Test
    fun fanSpeedFollowsTargetsEvenWhenTheFanServiceComesFirst() {
        val layout = MiwuWidgetLayout()
        val fan = FanLevelController()
        val temperature = NumberValueController()
        val humidity = NumberValueController()
        layout.add(Region.CONTROL_PANEL, fan)
        layout.add(Region.CONTROL_PANEL, temperature)
        layout.add(Region.CONTROL_PANEL, humidity)

        val controls = buildList { layout.ControlPanel { add(it) } }
        assertEquals(listOf(temperature, humidity, fan), controls)
    }

    @Test
    fun keepsWidgetsInTheirRegionsAndClearsAllRegions() {
        val layout = MiwuWidgetLayout()
        val readRegion = listOf(
            layout::Header, layout::HeaderPanel, layout::ControlPanel, layout::Body,
            layout::FooterPanel, layout::Footer, layout::Unknown,
        )
        val widgets = Region.entries.map { TestWidget() }
        val last = TestWidget()
        Region.entries.zip(widgets).forEach { (region, widget) -> layout.add(region, widget) }
        layout.add(Region.BODY, last)
        layout.add(Region.BODY, widgets[Region.BODY.ordinal])

        val groups = readRegion.map { read -> buildList { read { add(it) } } }
        val expected = widgets.mapIndexed { index, widget ->
            if (index == Region.BODY.ordinal) listOf(widget, last) else listOf(widget)
        }
        assertEquals(expected, groups)

        layout.clear()
        assertTrue(readRegion.all { read -> buildList { read { add(it) } }.isEmpty() })
    }

    private class TestWidget : MiwuWidget<Unit>()
}
