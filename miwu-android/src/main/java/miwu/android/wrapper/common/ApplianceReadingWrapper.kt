package miwu.android.wrapper.common

import android.content.Context
import miwu.annotation.Wrapper
import miwu.widget.ApplianceReading

@Wrapper(ApplianceReading::class)
class ApplianceReadingWrapper(context: Context, private val reading: ApplianceReading) :
    TextWrapper(context, reading) {
    override val label get() = reading.label.ifBlank { super.label }
}
