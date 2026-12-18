package miwu.device

import miwu.annotation.Device
import miwu.annotation.DeviceServices
import miwu.annotation.Widgets
import miwu.support.MiwuDevice
import miwu.widget.MediaMute
import miwu.widget.MediaPlayingState
import miwu.widget.MediaRemoteButton
import miwu.widget.MediaVolume

@Device("television")
@DeviceServices("speaker", "play-control", "ir-tv-control", "message-router")
@Widgets(MediaVolume::class, MediaMute::class, MediaPlayingState::class, MediaRemoteButton::class)
class Television : MiwuDevice()

@Device("projector")
@DeviceServices("speaker", "play-control", "ir-projector-control")
@Widgets(MediaVolume::class, MediaMute::class, MediaPlayingState::class, MediaRemoteButton::class)
class Projector : MiwuDevice()

@Device("speaker")
@DeviceServices("play-control")
@Widgets(MediaVolume::class, MediaMute::class, MediaPlayingState::class)
class Speaker : MiwuDevice()

@Device("tv-box")
@DeviceServices("speaker", "play-control", "ir-box-control")
@Widgets(MediaVolume::class, MediaMute::class, MediaPlayingState::class, MediaRemoteButton::class)
class TvBox : MiwuDevice()

@Device("audio-video-amplifier")
@DeviceServices("play-control")
@Widgets(MediaVolume::class, MediaMute::class, MediaPlayingState::class)
class AudioVideoAmplifier : MiwuDevice()

@Device("split-tv")
@DeviceServices("speaker")
@Widgets(MediaVolume::class, MediaMute::class)
class SplitTv : MiwuDevice()

@Device("stb")
@DeviceServices("play-control", "ir-stb-control", "ir-tv-control", "message-router")
@Widgets(MediaRemoteButton::class, MediaPlayingState::class)
class Stb : MiwuDevice()

@Device("story-machine")
@DeviceServices("speaker", "play-control")
@Widgets(MediaVolume::class, MediaPlayingState::class)
class StoryMachine : MiwuDevice()

@Device("radio")
@DeviceServices("speaker", "play-control")
@Widgets(MediaVolume::class, MediaPlayingState::class)
class Radio : MiwuDevice()
