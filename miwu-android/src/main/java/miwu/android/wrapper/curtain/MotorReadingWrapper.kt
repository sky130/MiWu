package miwu.android.wrapper.curtain

import android.content.Context
import miwu.android.wrapper.common.TextWrapper
import miwu.annotation.Wrapper
import miwu.widget.MotorReading

@Wrapper(MotorReading::class)
class MotorReadingWrapper(context: Context, reading: MotorReading) : TextWrapper(context, reading)
