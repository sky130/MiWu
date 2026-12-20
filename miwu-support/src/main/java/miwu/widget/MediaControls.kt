package miwu.widget

import miwu.annotation.Bind
import miwu.annotation.Property
import miwu.annotation.Widget
import miwu.annotation.widget.ControlPanel
import miwu.annotation.widget.Header
import miwu.annotation.widget.HeaderPanel
import miwu.miot.model.spec.SpecProperty

// 这些功放在同一个服务中也把话筒音量、音量上限命名为 volume。
private val nonPlaybackVolumes = setOf(
    "urn:miot-spec-v2:property:volume:00000013:vidon-wd2:1:0000C83D",
    "urn:miot-spec-v2:property:volume:00000013:yihe-yjn01:1",
    "urn:miot-spec-v2:property:volume:00000013:yihe-yybfj:1",
)

@Widget
@ControlPanel
@Bind<Property>("speaker", "volume")
@Bind<Property>("audio-video-amplifier", "volume")
class MediaVolume : SeekbarControl() {
    override val icon get() = Icons.Volume

    internal override fun accepts(property: SpecProperty) =
        property.type !in nonPlaybackVolumes && super.accepts(property)
}

@Widget
@HeaderPanel
@Bind<Property>("speaker", "mute")
@Bind<Property>("audio-video-amplifier", "mute")
class MediaMute : SwitchControl() {
    override val icon get() = Icons.Mute
}

@Widget
@Header
@Bind<Property>("play-control", "playing-state")
class MediaPlayingState : IntegerControl() {
    internal override fun accepts(property: SpecProperty) =
        super.accepts(property) && "read" in property.access && !property.valueList.isNullOrEmpty()

    fun labelFor(value: Int): String? = valueList.singleOrNull { it.value == value }?.let {
        it.descriptionTranslation.ifBlank { it.description }
    }
}
