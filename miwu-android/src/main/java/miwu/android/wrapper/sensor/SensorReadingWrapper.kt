package miwu.android.wrapper.sensor

import android.content.Context
import android.widget.TextView
import miwu.android.R
import miwu.android.wrapper.common.TextWrapper
import miwu.annotation.Wrapper
import miwu.widget.SensorReading

@Wrapper(SensorReading::class)
class SensorReadingWrapper(context: Context, private val reading: SensorReading) : TextWrapper(context, reading) {
    private val descriptionView by lazy { view.findViewById<TextView>(R.id.desc) }

    override fun onUpdateValue(value: String) {
        super.onUpdateValue(value)
        if (propertyName == "occupancy-status") showDuration()
    }

    override fun onUpdateValue(siid: Int, piid: Int, value: Any) {
        super.onUpdateValue(siid, piid, value)
        showDuration()
    }

    private fun showDuration() {
        descriptionView.text = reading.occupancyDuration?.let {
            context.getString(R.string.sensor_occupancy_duration, it)
        } ?: label
    }
}
