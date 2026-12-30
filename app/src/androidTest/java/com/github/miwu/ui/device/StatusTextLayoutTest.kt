package com.github.miwu.ui.device

import android.content.res.Configuration
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View.MeasureSpec
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.FutureTask
import miwu.android.databinding.MiotWidgetTextBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StatusTextLayoutTest {
    @Test
    fun longStatusesFitOneLineAndShortStatusesRecoverTheirSize() = withReading {
        render("正在充电")
        val originalSize = value.textSize
        for (status in listOf("天然气泄漏", "正常监测中", "2 Minutes", "Ready")) {
            render(status)
            assertEquals(status, 1, value.lineCount)
            assertTrue(status, value.textSize < originalSize)
        }
        render("正常")
        assertEquals(originalSize, value.textSize, 0f)
    }

    @Test
    fun narrowScreensShrinkFurtherThenWrapWithoutClipping() = withReading {
        render("正常监测中")
        val compactSize = value.textSize
        render("正常监测中", width = 280)
        assertEquals(1, value.lineCount)
        assertTrue(value.textSize < compactSize)
        render("正在等待设备连接到无线网络", width = 280)
        assertTrue(value.lineCount > 1)
        assertTrue(value.height >= value.layout.height + value.compoundPaddingTop + value.compoundPaddingBottom)
        assertTrue(desc.top >= value.bottom)
    }

    @Test
    fun numericReadingsUseTheFullSizeWhenTheyFitAndLeaveRoomForUnits() = withReading {
        unit.text = "kWh"
        render("0.0")
        val originalSize = value.textSize
        render("123.4")
        assertEquals(originalSize, value.textSize, 0f)
        render("12345.6", width = 280)
        assertEquals(1, value.lineCount)
        assertEquals(value.right, unit.left)
        assertTrue(unit.right <= root.width - root.paddingRight)
        assertEquals("kWh", unit.text.toString())
    }

    private fun MiotWidgetTextBinding.render(text: String, width: Int = 374) {
        value.text = text
        root.measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        root.layout(0, 0, width, root.measuredHeight)
    }

    private fun withReading(block: MiotWidgetTextBinding.() -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val task = FutureTask {
            val config = Configuration().apply {
                fontScale = 1f
                densityDpi = 320
            }
            val context = instrumentation.targetContext.createConfigurationContext(config)
            val theme = ContextThemeWrapper(context, androidx.appcompat.R.style.Theme_AppCompat)
            MiotWidgetTextBinding.inflate(LayoutInflater.from(theme)).block()
        }
        instrumentation.runOnMainSync(task)
        task.get()
    }
}
