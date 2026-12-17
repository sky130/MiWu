package com.github.miwu.ui.device

import android.view.LayoutInflater
import android.view.MotionEvent
import android.widget.SeekBar
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import miwu.android.R
import miwu.android.view.app.AppSeekBar
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.FutureTask

@RunWith(AndroidJUnit4::class)
class AppSeekBarTest {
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
