package miwu.widget

import kotlinx.coroutines.flow.MutableStateFlow
import miwu.miot.model.spec.SpecAtt
import miwu.support.layout.MiwuWidgetLayout
import miwu.support.manager.MiotDeviceManager
import miwu.support.translate.ChineseTranslateHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaDeviceTest {
    private val volume = SpecAtt.Property(
        access = listOf("read", "write", "notify"), description = "Volume", format = "uint8", iid = 1,
        type = "urn:miot-spec-v2:property:volume:00000013", valueRange = listOf(0, 100, 1),
    )
    private val mute = SpecAtt.Property(
        access = volume.access, description = "Mute", format = "bool", iid = 2,
        type = "urn:miot-spec-v2:property:mute:00000040",
    )

    @Test
    fun speakerOnlyTogglesTheOutputAndUsesItsOwnMinimum() {
        val widgets = load(
            "urn:miot-spec-v2:device:speaker:0000A015:xiaomi-qh2p:1",
            service(2, "speaker:0000781C", volume.copy(valueRange = listOf(4, 100, 1)), mute),
            service(4, "microphone:00007826", mute.copy(iid = 1)),
        )
        assertEquals(2, widgets.size)
        val slider = widgets.filterIsInstance<MediaVolume>().single()
        val toggle = widgets.filterIsInstance<MediaMute>().single()
        val manager = RecordingManager()
        slider.bind(manager)
        toggle.bind(manager)
        slider.setProgress(50)
        toggle.toggle()
        assertTrue(manager.writes.isEmpty())
        slider.dispatchProperty(2, 1, 40)
        slider.setProgress(0)
        toggle.dispatchProperty(2, 2, false)
        toggle.toggle()
        assertEquals(listOf(Triple(2, 1, 4), Triple(2, 2, true)), manager.writes)
    }

    @Test
    fun playingStateUsesTheInstanceEnumAndNeverAssumesWhatZeroMeans() {
        fun state(urn: String, vararg labels: String) = load(
            urn, service(3, "play-control:0000781D", playingState(*labels)),
        ).single() as MediaPlayingState

        val tv = state("urn:miot-spec-v2:device:television:0000A010:xiaomi-rmah1:1", "Playing", "Pause", "Stop")
        val speaker = state("urn:miot-spec-v2:device:speaker:0000A015:xiaomi-qh2p:1", "Stop", "Playing", "Pause")
        assertEquals("Playing", tv.labelFor(0))
        assertEquals("Stop", speaker.labelFor(0))
        speaker.valueList.first { it.value == 1 }.descriptionTranslation = "播放中"
        assertEquals("播放中", speaker.labelFor(1))
        assertNull(tv.labelFor(3))
        assertEquals(setOf(3 to 1), tv.propertyKeys())
    }

    @Test
    fun playbackCommandsRemainAvailableAlongsideVolumeAndMute() {
        val playback = service(3, "play-control:0000781D", playingState("Stop", "Playing", "Pause"))
            .copy(actions = listOf(
                action(2, "play:0000280B"), action(3, "pause:0000280C"),
                action(5, "previous:0000280E"), action(6, "next:0000280F"),
                action(7, "volume-up:00002812"), action(8, "mute-on:00002819"),
            ))
        val spec = SpecAtt(
            "Speaker", listOf(service(2, "speaker:0000781C", volume, mute), playback),
            "urn:miot-spec-v2:device:speaker:0000A015:xiaomi-qh2p:1",
        )
        val buttons = loadDeviceWidgets(spec, ChineseTranslateHelper).filterIsInstance<MediaRemoteButton>()
        assertEquals(listOf("播放", "暂停", "上一首", "下一首"), buttons.map { it.descriptionTranslation })
        val manager = RecordingManager()
        buttons.forEach {
            it.bind(manager)
            it.press()
        }
        assertEquals(listOf(3 to 2, 3 to 3, 3 to 5, 3 to 6), manager.actions)
        assertTrue(manager.writes.isEmpty())
    }

    @Test
    fun playbackUsesOnlyArgumentFreeActionsFromTheBoundServiceWithoutInventingState() {
        val playback = service(3, "play-control:0000781D").copy(actions = listOf(
            action(1, "play:0000280B"), action(2, "pause:0000280C"), action(3, "next:0000280F", listOf(1)),
        ))
        val other = playback.copy(iid = 7, actions = listOf(
            action(1, "play:0000280B", listOf(1)), action(6, "previous:0000280E"),
        ))
        for (device in listOf("television:0000A010:xiaomi-rmah1:1", "tv-box:0000A020:xiaomi-5b1:1")) {
            val widgets = load("urn:miot-spec-v2:device:$device", playback, other)
            assertEquals(listOf(3 to 1, 3 to 2, 7 to 6), widgets.map { it.siid to it.aiid })
            assertTrue(widgets.all { it is MediaRemoteButton && it.propertyKeys().isEmpty() })
        }
    }

    @Test
    fun projectorBrightnessAndVolumeUseIndependentServiceRanges() {
        val brightness = volume.copy(
            type = "urn:miot-spec-v2:property:brightness:0000000D", description = "Brightness",
            valueRange = listOf(10, 100, 10),
        )
        val widgets = load(
            "urn:miot-spec-v2:device:projector:0000A02C:dangb-dbs9um:1:0000D0EB",
            service(2, "projector:00007840", brightness),
            service(4, "speaker:0000781C", volume.copy(valueRange = listOf(0, 100, 5))),
        )
        val manager = RecordingManager()
        val sliders = widgets.filterIsInstance<SeekbarControl>()
        assertEquals(listOf("brightness", "volume"), sliders.map { it.propertyName })
        sliders.forEach {
            it.bind(manager)
            it.dispatchProperty(it.siid, it.piid, 10)
            it.setProgress(23)
        }
        assertEquals(listOf(Triple(2, 1, 20), Triple(4, 1, 25)), manager.writes)
    }

    @Test
    fun amplifierPowerNeedsCloudAccessAndAReadBeforeToggle() {
        val power = mute.copy(
            iid = 1, description = "Switch Status", type = "urn:miot-spec-v2:property:on:00000006",
            gattAccess = mute.access,
        )
        fun controls(access: List<String>) = load(
            "urn:miot-spec-v2:device:audio-video-amplifier:0000A0D6:vidon-wd2:2:0000C83D",
            service(2, "audio-video-amplifier:0000790C", power.copy(access = access)),
        )
        assertTrue(controls(emptyList()).isEmpty())
        val readOnly = controls(listOf("read")).single() as SwitchBar
        readOnly.dispatchProperty(2, 1, false)
        assertFalse(readOnly.canToggle)
        val toggle = controls(power.access).single() as SwitchBar
        val manager = RecordingManager()
        toggle.bind(manager)
        toggle.toggle()
        assertTrue(manager.writes.isEmpty())
        toggle.dispatchProperty(2, 1, false)
        toggle.toggle()
        assertEquals(listOf(Triple(2, 1, true)), manager.writes)
    }

    @Test
    fun projectorAndBoxesKeepTheirOwnVolumeStepsAndLimits() {
        val projector = load(
            "urn:miot-spec-v2:device:projector:0000A02C:dangb-dbs9um:1:0000D0EB",
            service(4, "speaker:0000781C", volume.copy(format = "uint16", valueRange = listOf(0, 100, 5))),
        ).single() as MediaVolume
        val manager = RecordingManager()
        projector.bind(manager)
        projector.dispatchProperty(4, 1, 10)
        projector.setProgress(23)
        assertEquals(listOf(Triple(4, 1, 25)), manager.writes)

        for ((urn, max) in listOf(
            "urn:miot-spec-v2:device:tv-box:0000A020:xiaomi-5b1:1" to 100,
            "urn:miot-spec-v2:device:split-tv:0000A02B:xiaomi-b1:1" to 50,
        )) {
            val widgets = load(urn, service(4, "speaker:0000781C", volume.copy(valueRange = listOf(0, max, 1)), mute))
            assertEquals(0 to max, widgets.filterIsInstance<MediaVolume>().single().valueRangeOrNull)
            assertEquals(setOf(4 to 2), widgets.filterIsInstance<MediaMute>().single().propertyKeys())
        }
    }

    @Test
    fun amplifierSkipsMicrophoneVolumeEvenWhenBothAreNamedVolume() {
        val main = volume.copy(iid = 6, type = "${volume.type}:vidon-wd2:1", valueRange = listOf(0, 30, 1))
        val mic = main.copy(iid = 2, type = "${main.type}:0000C83D")
        val widgets = load(
            "urn:miot-spec-v2:device:audio-video-amplifier:0000A0D6:vidon-wd2:2:0000C83D",
            service(2, "audio-video-amplifier:0000790C", mic, mute.copy(iid = 3), main),
        )
        assertEquals(setOf(2 to 6), widgets.filterIsInstance<MediaVolume>().single().propertyKeys())
        assertEquals(setOf(2 to 3), widgets.filterIsInstance<MediaMute>().single().propertyKeys())
    }

    @Test
    fun storyMachineDoesNotInventAMuteButtonOrControlsForPrivateServices() {
        val widgets = load(
            "urn:miot-spec-v2:device:story-machine:0000A05B:jiqid-zjj:1",
            service(3, "speaker:0000781C", volume),
            service(15, "volume:00007806", volume.copy(type = "urn:jiqid-spec:property:value:00000001")),
        )
        assertEquals(setOf(3 to 1), widgets.single().propertyKeys())
    }

    @Test
    fun gattPermissionsDoNotAuthorizeCloudControls() {
        val widgets = load(
            "urn:miot-spec-v2:device:ble-speaker:0000A0E4:xiaomi-oh3s:2",
            service(2, "speaker:00007801", volume.copy(
                type = "urn:xiaomi-spec:property:volume:00000001:xiaomi-oh3s:1",
                access = emptyList(), gattAccess = volume.access,
            )),
            service(4, "play-control:00007803", playingState("Playing", "Pause").copy(
                type = "urn:xiaomi-spec:property:playing-state:00000001:xiaomi-oh3s:1",
                access = emptyList(), gattAccess = volume.access,
            )),
        )
        assertTrue(widgets.isEmpty())
    }

    @Test
    fun malformedOrUnreadablePropertiesDoNotEnableWrites() {
        val widgets = load(
            "urn:miot-spec-v2:device:speaker:0000A015:xiaomi-qh2p:1",
            service(
                2, "speaker:0000781C", volume.copy(valueRange = listOf(0, 100, 0)), mute.copy(access = listOf("read")),
            ),
            service(3, "play-control:0000781D", playingState("Playing").copy(access = listOf("notify"))),
            service(5, "speaker:0000781C", volume.copy(access = listOf("write")), mute.copy(format = "uint8")),
            service(6, "play-control:0000781D", playingState()),
        )
        val toggle = widgets.single() as MediaMute
        toggle.dispatchProperty(2, 2, true)
        assertFalse(toggle.canToggle)
        toggle.toggle()
    }

    @Test
    fun infraredButtonsOnlySendDeclaredArgumentFreeCommandsWithoutSimulatingState() {
        val remote = service(3, "ir-tv-control:0000781F").copy(actions = listOf(
            action(1, "volume-up:00002812"), action(7, "mute-on:00002819"),
            action(8, "mute-off:0000281A", listOf(1)), action(6, "turn-off:00002809"),
        ))
        val buttons = load("urn:miot-spec-v2:device:stb:0000A011:best-1:1", remote)
        val manager = RecordingManager()
        assertEquals(2, buttons.size)
        for (button in buttons.filterIsInstance<MediaRemoteButton>()) {
            assertTrue(button.propertyKeys().isEmpty())
            button.bind(manager)
            button.press()
        }
        assertEquals(listOf(3 to 1, 3 to 7), manager.actions)

        val tv = load(
            "urn:miot-spec-v2:device:television:0000A010:mitob-mv2:1",
            service(4, "speaker:0000781C", volume, mute), remote.copy(iid = 7),
        )
        assertTrue(tv.filterIsInstance<MediaRemoteButton>().isEmpty())

        val dualRemote = load(
            "urn:miot-spec-v2:device:television:0000A010:cgzn-tv:1",
            remote.copy(iid = 6), remote.copy(iid = 7, type = "urn:miot-spec-v2:service:ir-stb-control:00007820"),
        )
        assertEquals(listOf(6, 6), dualRemote.map { it.siid })
    }

    private fun load(urn: String, vararg services: SpecAtt.Service) =
        loadDeviceWidgets(SpecAtt("test", services.toList(), urn))

    private fun service(id: Int, type: String, vararg properties: SpecAtt.Property) = SpecAtt.Service(
        description = type, iid = id, type = "urn:miot-spec-v2:service:$type", properties = properties.toList(),
    )

    private fun action(id: Int, type: String, input: List<Int> = emptyList()) =
        SpecAtt.Action(type.substringBefore(':'), id, input, emptyList(), "urn:miot-spec-v2:action:$type")

    private fun playingState(vararg labels: String) = SpecAtt.Property(
        access = listOf("read", "notify"), description = "Playing State", format = "uint8", iid = 1,
        type = "urn:miot-spec-v2:property:playing-state:00000041",
        valueList = labels.mapIndexed { index, label -> SpecAtt.Property.Value(label, index) },
    )

    private class RecordingManager : MiotDeviceManager() {
        override val state = MutableStateFlow<State>(State.Idle)
        override val layout = MiwuWidgetLayout()
        val writes = mutableListOf<Triple<Int, Int, Any>>()
        val actions = mutableListOf<Pair<Int, Int>>()

        override fun init() = Unit
        override fun stop() = Unit
        override fun updateValue(siid: Int, piid: Int, value: Any) {
            writes.add(Triple(siid, piid, value))
        }

        override fun doAction(siid: Int, aiid: Int, vararg input: Any) {
            assertTrue(input.isEmpty())
            actions.add(siid to aiid)
        }
    }
}
