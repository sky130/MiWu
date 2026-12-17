package miwu.android.view.app

import android.content.Context
import android.os.Build
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatSeekBar

/**
 * 兼容层, 在较旧的 Android 版本上不支持设置 min
 */
open class BasicSeekbar(
    context: Context,
    attr: AttributeSet,
) : AppCompatSeekBar(context, attr) {
    private var offset = 0
    internal val span get() = if (Build.VERSION.SDK_INT >= 26) max - min else max

    internal fun setRange(from: Int, to: Int) {
        if (Build.VERSION.SDK_INT >= 26) {
            super.setMax(to)
            super.setMin(from)
        } else {
            offset = from
            super.setMax(to - from)
        }
    }

    override fun setMin(min: Int) {
        if (Build.VERSION.SDK_INT >= 26) super.setMin(min) else offset = min
    }

    override fun setMax(max: Int) {
        super.setMax(max - offset)
    }

    override fun getProgress(): Int = super.getProgress() + offset

    override fun setProgress(progress: Int) {
        super.setProgress(progress - offset)
    }
}
