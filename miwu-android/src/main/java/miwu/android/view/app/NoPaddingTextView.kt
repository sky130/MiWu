package miwu.android.view.app

import android.content.Context
import android.text.TextPaint
import android.util.AttributeSet
import android.util.TypedValue
import androidx.appcompat.widget.AppCompatTextView
import miwu.android.R
import kotlin.math.floor

class NoPaddingTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : AppCompatTextView(context, attrs) {
    private val originalSize = textSize
    private val compactSize = resources.getDimension(R.dimen.miot_status_compact_size).coerceAtMost(originalSize)
    private val minimumSize = resources.getDimension(R.dimen.miot_status_min_size).coerceAtMost(compactSize)
    private val measurePaint = TextPaint()

    init {
        includeFontPadding = false
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = fittedSize(widthMeasureSpec)
        if (size != textSize) setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun fittedSize(widthMeasureSpec: Int): Float {
        val value = text
        // 长状态先缩小一档，数值读数仅在宽度不足时缩小。
        val longStatus = Character.codePointCount(value, 0, value.length) > 4 && value.any(Char::isLetter)
        val size = if (longStatus) compactSize else originalSize
        if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) return size

        val available = MeasureSpec.getSize(widthMeasureSpec) - compoundPaddingLeft - compoundPaddingRight
        measurePaint.set(paint)
        measurePaint.textSize = size
        val width = measurePaint.measureText(value, 0, value.length)
        if (width <= available || available <= 0) return size

        // 保留最小可读字号，过长的文本由 TextView 自然换行并测量高度。
        return floor(size * (available - 1) / width).coerceAtLeast(minimumSize)
    }
}
