package miwu.android.wrapper.common

import android.content.Context
import miwu.annotation.Wrapper
import miwu.widget.VisionReading

@Wrapper(VisionReading::class)
class VisionReadingWrapper(context: Context, private val reading: VisionReading) :
    TextWrapper(context, reading) {
    override val label get() = reading.label
}
