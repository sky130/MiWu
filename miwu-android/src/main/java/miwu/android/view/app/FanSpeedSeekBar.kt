package miwu.android.view.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.appcompat.content.res.AppCompatResources
import androidx.appcompat.widget.AppCompatSeekBar
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.withClip
import miwu.android.R
import kotlin.math.abs
import kotlin.math.roundToInt

/** 保留 SeekBar 的触摸和无障碍操作，按设备的调速方式绘制进度。 */
class FanSpeedSeekBar(context: Context, attrs: AttributeSet) : AppCompatSeekBar(context, attrs) {
    private enum class Style { Levels, Steps, Continuous }

    private val dp = resources.displayMetrics.density
    private val buttonWidth = resources.getDimensionPixelSize(R.dimen.miot_control_button_width)
    private val track = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 16 * dp
        textAlign = Paint.Align.RIGHT
        typeface = ResourcesCompat.getFont(context, R.font.quicksand_bold)
    }
    private val gray = ContextCompat.getColor(context, R.color.gray)
    private val blue = ContextCompat.getColor(context, R.color.highlight)
    private val icon = requireNotNull(AppCompatResources.getDrawable(context, R.drawable.ic_fan_level)).mutate()
    private var style = Style.Continuous
    private var manualStart = 0f
    private var levelWidth = 0f
    private var label = ""
    private var automatic = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var horizontalGesture = false

    internal fun configure(lastIndex: Int, hasLevels: Boolean, step: Int?, hasAuto: Boolean) {
        max = lastIndex.coerceAtLeast(0)
        manualStart = if (hasAuto) buttonWidth.toFloat() else 0f
        style = when {
            hasLevels && lastIndex in 0..9 -> Style.Levels
            hasLevels || (step ?: 1) > 1 || max < 10 -> Style.Steps
            else -> Style.Continuous
        }
        keyProgressIncrement = 1
        if (width > 0) layoutTrack(width, height)
    }

    internal fun showValue(text: String, auto: Boolean) {
        label = text
        automatic = auto
        icon.setTint(if (auto) Color.WHITE else blue)
        invalidate()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (isEnabled) when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                horizontalGesture = false
                parent?.requestDisallowInterceptTouchEvent(false)
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = abs(event.x - downX)
                val dy = abs(event.y - downY)
                if (!horizontalGesture && maxOf(dx, dy) > touchSlop) {
                    horizontalGesture = dx > dy
                    parent?.requestDisallowInterceptTouchEvent(horizontalGesture)
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                horizontalGesture = false
            }
        }
        return super.dispatchTouchEvent(event)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutTrack(w, h)
    }

    private fun layoutTrack(w: Int, h: Int) {
        track.rewind()
        track.addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), 15 * dp, 15 * dp, Path.Direction.CW)
        // 风扇与减号保持对齐，有自动档时在图标下方留出 AUTO 的位置。
        val x = minOf(buttonWidth, w) / 2
        val y = h / 2 - if (manualStart > 0) (7 * dp).roundToInt() else 0
        val radius = minOf((12 * dp).roundToInt(), x)
        icon.setBounds(x - radius, y - radius, x + radius, y + radius)

        if (style != Style.Levels || max == 0) {
            setPadding(manualStart.toInt(), 0, 0, 0)
            return
        }
        if (manualStart > 0) {
            // 首格仅切换自动，右侧的手动档位等宽，拖到最左也只会选中最低档。
            levelWidth = (w - manualStart) / (max + 1)
            setPadding((manualStart + levelWidth / 2).roundToInt(), 0, (levelWidth / 2).roundToInt(), 0)
            return
        }
        // 首格给图标留出空间，其余格等宽。将触摸分界和绘制分界对齐。
        val first = maxOf(w / (max + 1f), minOf(icon.bounds.right + 7 * dp, w / 2f))
        levelWidth = (w - first) / max
        setPadding((first - levelWidth / 2).roundToInt(), 0, (levelWidth / 2).roundToInt(), 0)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val end = when {
            label.isEmpty() -> manualStart
            style == Style.Levels -> w - (max - progress) * levelWidth
            else -> manualStart + (w - manualStart) * progress / max.coerceAtLeast(1)
        }
        val iconColor = when {
            automatic -> Color.WHITE
            icon.bounds.centerX() <= end -> blue
            else -> Color.WHITE
        }
        icon.setTint(iconColor)
        canvas.withClip(track) {
            drawColor(gray)
            paint.color = Color.WHITE
            if (automatic) paint.alpha = 72
            drawRect(0f, 0f, end, h, paint)
            if (manualStart > 0) {
                if (automatic) {
                    paint.color = blue
                    drawRect(0f, 0f, manualStart, h, paint)
                }
                drawDivider(this, manualStart, h, true)
            }
            if (style == Style.Levels) {
                for (i in 1..max) {
                    val x = w - i * levelWidth
                    drawDivider(this, x, h, x <= end)
                }
            } else {
                if (style == Style.Steps) drawSteps(this, w, h)
                if (!automatic) drawValue(this, w, h, end)
            }
            icon.draw(this)
        }
    }

    private fun drawDivider(canvas: Canvas, x: Float, h: Float, filled: Boolean) {
        val top = h / 3
        paint.color = if (filled) 0xFFABABAD.toInt() else 0xFF747476.toInt()
        canvas.drawRoundRect(x - dp, top, x + dp, h - top, dp, dp, paint)
    }

    private fun drawSteps(canvas: Canvas, w: Float, h: Float) {
        if (max !in 2..30) return
        for (i in 1 until max) {
            paint.color = when {
                i == progress -> blue
                i < progress -> 0x55353638
                else -> 0x66FFFFFF
            }
            val radius = if (i == progress) 2.5f else 1.5f
            val x = manualStart + (w - manualStart) * i / max
            canvas.drawCircle(x, h - 9 * dp, radius * dp, paint)
        }
    }

    private fun drawValue(canvas: Canvas, w: Float, h: Float, end: Float) {
        val x = w - 15 * dp
        val y = (h - paint.ascent() - paint.descent()) / 2
        // 进度穿过数字时，两侧各自保持对比度。
        canvas.withClip(0f, 0f, end, h) {
            paint.color = gray
            drawText(label, x, y, paint)
        }
        canvas.withClip(end, 0f, w, h) {
            paint.color = Color.WHITE
            drawText(label, x, y, paint)
        }
    }
}
