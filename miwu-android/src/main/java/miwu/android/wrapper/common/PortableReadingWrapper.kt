package miwu.android.wrapper.common

import android.content.Context
import miwu.annotation.Wrapper
import miwu.widget.PortableReading

@Wrapper(PortableReading::class)
class PortableReadingWrapper(context: Context, reading: PortableReading) : TextWrapper(context, reading)
