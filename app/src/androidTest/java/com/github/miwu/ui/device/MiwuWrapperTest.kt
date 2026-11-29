package com.github.miwu.ui.device

import android.content.Context
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import miwu.android.wrapper.base.MiwuWrapper
import miwu.support.MiwuWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.FutureTask

@RunWith(AndroidJUnit4::class)
class MiwuWrapperTest {
    @Test
    fun initReplaysValueAndRecyclerReleasesListener() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val task = FutureTask<Unit> {
            val widget = TestWidget()
            val wrapper = TestWrapper(instrumentation.targetContext, widget)

            widget.emit(true)
            assertTrue(wrapper.values.isEmpty())

            wrapper.init()
            wrapper.init()
            assertEquals(listOf(true), wrapper.values)
            assertTrue(wrapper.view.performClick())

            wrapper.recycler()
            wrapper.recycler()
            widget.emit(false)
            assertFalse(wrapper.view.performClick())
            assertEquals(listOf(true), wrapper.values)

            wrapper.init()
            assertEquals(listOf(true, false), wrapper.values)
            assertTrue(wrapper.view.performClick())
            assertEquals(2, wrapper.clicks)
            wrapper.recycler()
        }
        instrumentation.runOnMainSync(task)
        task.get()
    }

    private class TestWidget : MiwuWidget<Boolean>() {
        fun emit(value: Boolean) = publishValue(value)
    }

    private class TestWrapper(context: Context, widget: MiwuWidget<Boolean>) :
        MiwuWrapper<Boolean>(context, widget) {
        override val view = View(context)
        val values = mutableListOf<Boolean>()
        var clicks = 0
            private set

        override fun initWrapper() = Unit

        override fun onUpdateValue(value: Boolean) {
            values.add(value)
        }

        override fun onClick() {
            clicks++
        }
    }
}
