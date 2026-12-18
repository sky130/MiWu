package miwu.android.wrapper.common

import android.content.Context
import miwu.annotation.Wrapper
import miwu.widget.HouseholdReading

@Wrapper(HouseholdReading::class)
class HouseholdReadingWrapper(context: Context, private val reading: HouseholdReading) : TextWrapper(context, reading) {
    override val label get() = reading.label
}
