package com.github.miwu.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/** 按小米账号网页的圆环加小球 SVG 绘制二维码生成状态。 */
class QrLoadingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC000000.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 4 * density
    }
    private val ballPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC000000.toInt()
        style = Paint.Style.FILL
    }
    private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 1_000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = android.view.animation.LinearInterpolator()
        addUpdateListener {
            rotation = it.animatedValue as Float
            invalidate()
        }
    }
    private var rotation = 0f

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = min(width, height).coerceAtMost((36 * density).toInt()).toFloat()
        val centerX = width / 2f
        val centerY = height / 2f
        val radius = size / 2f - ringPaint.strokeWidth / 2f
        val ballRadius = radius * .2f
        val ballOffset = radius * .4f

        canvas.save()
        canvas.rotate(rotation, centerX, centerY)
        canvas.drawCircle(centerX, centerY, radius, ringPaint)
        canvas.drawCircle(centerX - ballOffset, centerY, ballRadius, ballPaint)
        canvas.restore()
    }
}
