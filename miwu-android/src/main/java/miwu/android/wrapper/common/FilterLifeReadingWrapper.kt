package miwu.android.wrapper.common

import android.content.Context
import miwu.annotation.Wrapper
import miwu.widget.FilterLifeReading

@Wrapper(FilterLifeReading::class)
class FilterLifeReadingWrapper(context: Context, reading: FilterLifeReading) : TextWrapper(context, reading) {
    override val secondary = true
    override val label get() = serviceDescriptionTranslation
}
