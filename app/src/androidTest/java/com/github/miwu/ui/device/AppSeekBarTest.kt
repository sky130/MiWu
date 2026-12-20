package com.github.miwu.ui.device

import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.SeekBar
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import miwu.android.R
import miwu.android.view.app.AppSeekBar
import miwu.android.view.app.FanSpeedSeekBar
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.FutureTask

@RunWith(AndroidJUnit4::class)
class AppSeekBarTest {
    @Test
    fun verticalGesturesRemainAvailableToTheParentWhileHorizontalGesturesLockTheSlider() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val task = FutureTask<Unit> {
            fun verify(slider: View) {
                slider.isEnabled = true
                val parent = TouchTrackingParent(instrumentation.targetContext).apply {
                    addView(slider, FrameLayout.LayoutParams(360, 120))
                }
                parent.layout(0, 0, 360, 120)
                slider.layout(0, 0, 360, 120)

                fun dispatch(action: Int, x: Float, y: Float) {
                    val event = MotionEvent.obtain(0L, 0L, action, x, y, 0)
                    try {
                        parent.dispatchTouchEvent(event)
                    } finally {
                        event.recycle()
                    }
                }

                dispatch(MotionEvent.ACTION_DOWN, 180f, 60f)
                assertEquals(false, parent.lastDisallow)
                dispatch(MotionEvent.ACTION_MOVE, 184f, 100f)
                assertEquals(false, parent.lastDisallow)
                dispatch(MotionEvent.ACTION_UP, 184f, 100f)

                dispatch(MotionEvent.ACTION_DOWN, 180f, 60f)
                dispatch(MotionEvent.ACTION_MOVE, 240f, 64f)
                assertEquals(true, parent.lastDisallow)
                dispatch(MotionEvent.ACTION_UP, 240f, 64f)
                assertEquals(false, parent.lastDisallow)
            }

            verify(LayoutInflater.from(instrumentation.targetContext)
                .inflate(R.layout.miot_widget_seekbar, null)
                .findViewById(R.id.seekbar))
            verify(LayoutInflater.from(instrumentation.targetContext)
                .inflate(R.layout.miot_widget_fan_levels, null)
                .findViewById(R.id.seekbar))
        }
        instrumentation.runOnMainSync(task)
        task.get()
    }

    private class TouchTrackingParent(context: android.content.Context) : FrameLayout(context) {
        var lastDisallow = false
            private set

        override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
            lastDisallow = disallowIntercept
            super.requestDisallowInterceptTouchEvent(disallowIntercept)
        }
    }

    @Test
    fun preservesExactProgressAndOnlyNotifiesCurrentListener() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val task = FutureTask<Unit> {
            val view = LayoutInflater.from(instrumentation.targetContext).inflate(R.layout.miot_widget_seekbar, null)
            val slider = view.findViewById<AppSeekBar>(R.id.seekbar)
            slider.max = 6500
            slider.min = 2700
            slider.progress = 3142
            assertEquals(3142, slider.progress)
            val calls = mutableListOf<Int>()
            fun listener(id: Int) = object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) = Unit
                override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar) { calls.add(id) }
            }
            for (id in 1..2) {
                slider.setOnSeekBarChangeListener(listener(id))
                for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                    val event = MotionEvent.obtain(0L, 0L, action, 1f, 1f, 0)
                    try {
                        slider.dispatchTouchEvent(event)
                    } finally {
                        event.recycle()
                    }
                }
                slider.setOnSeekBarChangeListener(null)
            }
            assertEquals(listOf(1, 2), calls)
        }
        instrumentation.runOnMainSync(task)
        task.get()
    }
}
