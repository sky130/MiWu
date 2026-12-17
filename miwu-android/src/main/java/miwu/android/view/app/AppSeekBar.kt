package miwu.android.view.app

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent

@SuppressLint("UseCompatLoadingForDrawables")
class AppSeekBar(
    context: Context,
    attr: AttributeSet,
) : BasicSeekbar(context, attr) {
    private var changeListener: OnSeekBarChangeListener? = null

    override fun setOnSeekBarChangeListener(listener: OnSeekBarChangeListener?) {
        changeListener = listener
        super.setOnSeekBarChangeListener(listener)
    }
    var listener: ((Int) -> Unit)? = null

    init {
        thumb = null
        splitTrack = false
        isDuplicateParentStateEnabled = true
    }


    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (isEnabled && event.actionMasked == MotionEvent.ACTION_DOWN) {
            parent?.requestDisallowInterceptTouchEvent(true)
        }
        return super.dispatchTouchEvent(event)
    }

    private var lastX = 0f
    private var lastProgress = 0

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        val onSeekBarChangeListener = changeListener ?: return super.onTouchEvent(event)
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastProgress = progress
                onSeekBarChangeListener.onStartTrackingTouch(this)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastX
                val availableWidth = width - paddingLeft - paddingRight
                if (availableWidth <= 0) return true
                val progressPerPixel = span.toFloat() / availableWidth
                val target = lastProgress + (dx * progressPerPixel).toInt()
                if (target != progress) {
                    progress = target
                    onSeekBarChangeListener.onProgressChanged(this, progress, true)
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                onSeekBarChangeListener.onStopTrackingTouch(this)
                return true
            }
        }
        return super.onTouchEvent(event)
    }


    @SuppressLint("Recycle")
    private fun animateToNormal() {
        val animatorSet = AnimatorSet()
        animatorSet.duration = 250L
        val objectAnimator1 = ObjectAnimator.ofFloat(this, "scaleX", 1.1f, 1.0f)
        val objectAnimator2 = ObjectAnimator.ofFloat(this, "scaleY", 1.1f, 1.0f)
        animatorSet.play(objectAnimator1).with(objectAnimator2)
        animatorSet.start()
    }

    @SuppressLint("Recycle")
    private fun animateToPress() {
        val animatorSet = AnimatorSet()
        animatorSet.duration = 200L
        val objectAnimator1 = ObjectAnimator.ofFloat(this, "scaleX", 1.0f, 1.1f)
        val objectAnimator2 = ObjectAnimator.ofFloat(this, "scaleY", 1.0f, 1.1f)
        animatorSet.play(objectAnimator1).with(objectAnimator2)
        animatorSet.start()
    }
}
