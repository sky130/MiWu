package com.github.miwu.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.github.miwu.R

/** 米屋风格的圆角胶囊开关，避免使用 Material 原生外观。 */
class MiwuSwitch @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    fun interface OnCheckedChangeListener {
        fun onCheckedChanged(view: MiwuSwitch, checked: Boolean)
    }

    private val density = resources.displayMetrics.density
    private val track = RectF()
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val onColor = ContextCompat.getColor(context, R.color.highlight)
    private val offColor = ContextCompat.getColor(context, R.color.gray)
    private var listener: OnCheckedChangeListener? = null
    private var downX = 0f
    private var checkedValue = false

    var isChecked: Boolean
        get() = checkedValue
        set(value) {
            if (checkedValue == value) return
            checkedValue = value
            invalidate()
        }

    init {
        isClickable = true
        isFocusable = true
        contentDescription = context.getString(R.string.mock_mode)
    }

    fun setOnCheckedChangeListener(listener: OnCheckedChangeListener?) {
        this.listener = listener
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredWidth = (52 * density).toInt()
        val desiredHeight = (32 * density).toInt()
        setMeasuredDimension(
            resolveSize(desiredWidth, widthMeasureSpec),
            resolveSize(desiredHeight, heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val inset = 2 * density
        track.set(inset, inset, width - inset, height - inset)
        val radius = track.height() / 2f
        trackPaint.color = if (isChecked) onColor else offColor
        canvas.drawRoundRect(track, radius, radius, trackPaint)

        val thumbRadius = track.height() * .36f
        val thumbX = if (isChecked) {
            track.right - thumbRadius - 3 * density
        } else {
            track.left + thumbRadius + 3 * density
        }
        thumbPaint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(thumbX, track.centerY(), thumbRadius, thumbPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                isPressed = true
                return true
            }

            MotionEvent.ACTION_UP -> {
                isPressed = false
                if (isClickCandidate(event.x)) {
                    performClick()
                    isChecked = !isChecked
                    listener?.onCheckedChanged(this, isChecked)
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                isPressed = false
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun isClickCandidate(upX: Float): Boolean =
        kotlin.math.abs(upX - downX) <= 12 * density
}
