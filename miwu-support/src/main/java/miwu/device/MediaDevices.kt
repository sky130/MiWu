package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Mock
import miwu.annotation.Widgets
import miwu.mock.MediaMockClient
import miwu.support.MiwuDevice
import miwu.widget.ApplianceReading
import miwu.widget.IntSeekbar
import miwu.widget.MediaMute
import miwu.widget.MediaPlayingState
import miwu.widget.MediaRemoteButton
import miwu.widget.MediaVolume
import miwu.widget.SwitchBar

@Device("television")
@Mock(MediaMockClient::class)
@DeviceServices("speaker", "play-control", "ir-tv-control", "message-router")
@Widgets(MediaVolume::class, MediaMute::class, MediaPlayingState::class, MediaRemoteButton::class)
class Television : MiwuDevice()

@Device("projector")
@Mock(MediaMockClient::class)
@DeviceServices("speaker", "play-control", "ir-projector-control")
@Widgets(MediaVolume::class, MediaMute::class, MediaPlayingState::class, MediaRemoteButton::class, IntSeekbar::class, ApplianceReading::class)
class Projector : MiwuDevice()

@Device("speaker")
@Mock(MediaMockClient::class)
@DeviceServices("play-control")
@Widgets(MediaVolume::class, MediaMute::class, MediaPlayingState::class, MediaRemoteButton::class)
class Speaker : MiwuDevice()

@Device("tv-box")
@Mock(MediaMockClient::class)
@DeviceServices("speaker", "play-control", "ir-box-control")
@Widgets(MediaVolume::class, MediaMute::class, MediaPlayingState::class, MediaRemoteButton::class)
class TvBox : MiwuDevice()

@Device("audio-video-amplifier")
@Mock(MediaMockClient::class)
@DeviceServices("play-control")
@Widgets(ApplianceReading::class, SwitchBar::class, MediaVolume::class, MediaMute::class, MediaPlayingState::class)
class AudioVideoAmplifier : MiwuDevice()

@Device("split-tv")
@Mock(MediaMockClient::class)
@DeviceServices("speaker")
@Widgets(MediaVolume::class, MediaMute::class)
class SplitTv : MiwuDevice()

@Device("stb")
@Mock(MediaMockClient::class)
@DeviceServices("play-control", "ir-stb-control", "ir-tv-control", "message-router")
@Widgets(MediaRemoteButton::class, MediaPlayingState::class)
class Stb : MiwuDevice()

@Device("story-machine")
@Mock(MediaMockClient::class)
@DeviceServices("speaker", "play-control")
@Widgets(MediaVolume::class, MediaPlayingState::class)
class StoryMachine : MiwuDevice()

@Device("radio")
@Mock(MediaMockClient::class)
@DeviceServices("speaker", "play-control")
@Widgets(MediaVolume::class, MediaPlayingState::class)
class Radio : MiwuDevice()
