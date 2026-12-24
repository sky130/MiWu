package com.github.miwu.ui.device

import android.view.View
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.roundToInt
import miwu.android.R
import miwu.android.wrapper.common.FilterLifeReadingWrapper
import miwu.miot.model.spec.SpecAtt
import miwu.support.generated.wrapper.WrapperRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FilterLifeReadingTest {
    @Test
    fun purifierShowsFilterNameAndPercentageTogetherOnANarrowScreen() {
        val life = SpecAtt.Property(
            access = listOf("read", "notify"), description = "Filter Life Level", format = "uint8", iid = 1,
            type = "urn:miot-spec-v2:property:filter-life-level:0000001E:xiaomi-lx47:1",
            unit = "percentage", valueRange = listOf(0, 100, 1),
        )
        val service = SpecAtt.Service(
            description = "PPC滤芯", iid = 3, properties = listOf(life),
            type = "urn:miot-spec-v2:service:filter:0000780B:xiaomi-lx47:1:0000D05A",
        )
        val urn = "urn:miot-spec-v2:device:water-purifier:0000A013:xiaomi-lx47:1:0000D05A"
        withMockDevice(urn, service) { device, context ->
            val wrapper = buildList {
                device.layout.Footer { add(WrapperRegistry.create(context, it)) }
            }.single() as FilterLifeReadingWrapper
            wrapper.init()
            try {
                val row = wrapper.view
                val label = row.findViewById<TextView>(R.id.desc)
                val value = row.findViewById<TextView>(R.id.value)
                assertEquals("PPC滤芯", label.text.toString())
                assertEquals("72", value.text.toString())
                assertEquals("%", row.findViewById<TextView>(R.id.unit).text.toString())
                assertFalse(row.isClickable)

                wrapper.onUpdateValue("100")
                val width = (164 * row.resources.displayMetrics.density).roundToInt()
                row.measure(
                    View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                )
                row.layout(0, 0, width, row.measuredHeight)
                assertEquals(1, value.lineCount)
                assertTrue(label.right <= value.left || value.right <= label.left)
                assertTrue(value.left >= 0 && value.right <= width)
                assertTrue(label.bottom <= row.height && value.bottom <= row.height)
            } finally {
                wrapper.recycler()
            }
        }
    }
}
