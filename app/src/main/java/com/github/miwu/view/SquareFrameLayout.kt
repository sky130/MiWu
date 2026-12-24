package com.github.miwu.view

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout

/** 让二维码容器在不同 Wear 尺寸上保持正方形。 */
class SquareFrameLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = resolveSize(suggestedMinimumWidth, widthMeasureSpec)
        if (width > 0) {
            val square = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY)
            super.onMeasure(square, square)
            setMeasuredDimension(width, width)
        } else {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }
}
