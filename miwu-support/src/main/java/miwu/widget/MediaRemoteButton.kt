package miwu.widget

import miwu.annotation.Action
import miwu.annotation.Bind
import miwu.annotation.Widget
import miwu.annotation.widget.Body
import miwu.support.MiwuWidget

@Widget
@Body
@Bind<Action>("ir-stb-control", "volume-down")
@Bind<Action>("ir-stb-control", "volume-up")
@Bind<Action>("ir-stb-control", "mute-on")
@Bind<Action>("ir-stb-control", "mute-off")
@Bind<Action>("ir-tv-control", "volume-down")
@Bind<Action>("ir-tv-control", "volume-up")
@Bind<Action>("ir-tv-control", "mute-on")
@Bind<Action>("ir-tv-control", "mute-off")
@Bind<Action>("ir-box-control", "volume-down")
@Bind<Action>("ir-box-control", "volume-up")
@Bind<Action>("ir-box-control", "mute-on")
@Bind<Action>("ir-box-control", "mute-off")
@Bind<Action>("ir-projector-control", "volume-down")
@Bind<Action>("ir-projector-control", "volume-up")
@Bind<Action>("ir-projector-control", "mute-on")
@Bind<Action>("ir-projector-control", "mute-off")
@Bind<Action>("television", "volume-down")
@Bind<Action>("television", "volume-up")
@Bind<Action>("play-control", "play")
@Bind<Action>("play-control", "pause")
@Bind<Action>("play-control", "previous")
@Bind<Action>("play-control", "next")
@Bind<Action>("play-control", "volume-down")
@Bind<Action>("play-control", "volume-up")
@Bind<Action>("play-control", "mute-on")
@Bind<Action>("play-control", "mute-off")
@Bind<Action>("message-router", "volume-down")
@Bind<Action>("message-router", "volume-up")
@Bind<Action>("message-router", "mute-on")
@Bind<Action>("message-router", "mute-off")
class MediaRemoteButton : MiwuWidget<Unit>() {
    override val isMultiAttribute = true
    override val icon get() = when (actionName) {
        "volume-down" -> Icons.PointDown
        "volume-up" -> Icons.PointUp
        "mute-on" -> Icons.Mute
        "mute-off" -> Icons.Volume
        else -> Icons.mapTo(actionName)
    }

    internal override val isAvailable: Boolean
        get() {
            val service = getService(serviceName) ?: return false
            if (service.iid != siid) return false
            val action = service.actions.orEmpty().singleOrNull { it.iid == aiid } ?: return false
            if (action.name != actionName || action.`in`.isNotEmpty()) return false
            // 有可回读的扬声器属性时，避免再提供相同用途的遥控按键。
            val property = when (actionName) {
                "volume-up", "volume-down" -> "volume"
                "mute-on", "mute-off" -> "mute"
                else -> return true
            }
            return "read" !in getProperty("speaker", property)?.access.orEmpty()
        }

    fun press() {
        if (isAvailable) action()
    }
}
