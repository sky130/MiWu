package miwu.android.wrapper.sensor

import android.content.Context
import miwu.android.wrapper.common.TextWrapper
import miwu.annotation.Wrapper
import miwu.widget.SensorReading

@Wrapper(SensorReading::class)
class SensorReadingWrapper(context: Context, reading: SensorReading) : TextWrapper(context, reading)
