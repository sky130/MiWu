package miwu.android.wrapper.common

import android.content.Context
import miwu.android.wrapper.base.MiwuLayoutWrapper
import miwu.annotation.Wrapper
import miwu.widget.MicrophoneChannels
import miwu.widget.MobilityReading

@Wrapper(MobilityReading::class)
class MobilityReadingWrapper(context: Context, private val reading: MobilityReading) :
    TextWrapper(context, reading) {
    override val label get() = reading.label
}

@Wrapper(MicrophoneChannels::class)
class MicrophoneChannelsWrapper(context: Context, channels: MicrophoneChannels) :
    MiwuLayoutWrapper<Unit>(context, channels)
