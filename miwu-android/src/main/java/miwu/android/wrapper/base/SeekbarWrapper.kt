package miwu.android.wrapper.base

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.widget.SeekBar
import miwu.android.view.app.BasicSeekbar
import miwu.support.MiwuWidget
import miwu.widget.SeekbarControl

abstract class SeekbarWrapper(context: Context, widget: MiwuWidget<Int>) :
    ViewMiwuWrapper<Int>(context, widget), SeekBar.OnSeekBarChangeListener {
    protected abstract val seekbar: BasicSeekbar
    private val controller = widget as SeekbarControl
    private var cancelled = false
    private var changed = false
    private var tracking = false

    @SuppressLint("ClickableViewAccessibility")
    override fun initWrapper() {
        val range = controller.valueRangeOrNull
        seekbar.contentDescription = descriptionTranslation
        seekbar.isEnabled = false
        if (range == null) return
        seekbar.setRange(range.first, range.second)
        if (valueStep > 1) seekbar.keyProgressIncrement = valueStep
        seekbar.setOnTouchListener { _, event ->
            cancelled = event.actionMasked == MotionEvent.ACTION_CANCEL
            false
        }
        seekbar.setOnSeekBarChangeListener(this)
    }

    override fun onUpdateValue(value: Int) {
        seekbar.progress = value
        seekbar.isEnabled = controller.allowWrite && controller.valueRangeOrNull != null
    }

    override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
        if (!fromUser) return
        if (valueStep > 1) seekBar.progress = controller.alignedProgress(seekBar.progress) ?: return
        if (tracking) changed = true else controller.setProgress(seekBar.progress)
    }

    override fun onStartTrackingTouch(seekBar: SeekBar) {
        tracking = true
        changed = false
        stopUpdate()
    }

    override fun onStopTrackingTouch(seekBar: SeekBar) {
        val target = seekBar.progress
        tracking = false
        continueUpdate()
        if (!cancelled && changed) controller.setProgress(target)
    }

    override fun onRecycler() {
        tracking = false
        seekbar.setOnTouchListener(null)
        seekbar.setOnSeekBarChangeListener(null)
        super.onRecycler()
    }
}
