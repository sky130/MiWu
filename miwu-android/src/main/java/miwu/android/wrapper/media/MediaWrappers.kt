package miwu.android.wrapper.media

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import miwu.android.R
import miwu.android.databinding.MiotWidgetListButtonBinding
import miwu.android.databinding.MiotWidgetSeekbarBinding
import miwu.android.databinding.MiotWidgetStatusTextBinding
import miwu.android.databinding.MiotWidgetSwitchBarBinding
import miwu.android.wrapper.base.MiwuActionWrapper
import miwu.android.wrapper.base.MiwuWrapper
import miwu.android.wrapper.base.SeekbarWrapper
import miwu.android.wrapper.base.ViewMiwuWrapper
import miwu.annotation.Wrapper
import miwu.widget.MediaMute
import miwu.widget.MediaPlayingState
import miwu.widget.MediaRemoteButton
import miwu.widget.MediaVolume

@Wrapper(MediaVolume::class)
class MediaVolumeWrapper(context: Context, control: MediaVolume) : SeekbarWrapper(context, control) {
    private val binding by viewBinding(MiotWidgetSeekbarBinding::inflate)
    override val view get() = binding.root
    override val seekbar get() = binding.seekbar

    override fun initWrapper() {
        super.initWrapper()
        binding.icon.setIcon(icon)
        binding.icon.setColorFilter(ContextCompat.getColor(context, R.color.highlight))
        seekbar.contentDescription = "音量"
    }
}

@Wrapper(MediaMute::class)
class MediaMuteWrapper(context: Context, private val control: MediaMute) : MiwuWrapper<Boolean>(context, control) {
    private val binding by viewBinding(MiotWidgetSwitchBarBinding::inflate)
    override val view get() = binding.root

    override fun initWrapper() {
        binding.img.setIcon(icon)
        binding.title.text = "静音"
        binding.subTitle.isVisible = true
        binding.subTitle.text = "--"
        view.isEnabled = false
    }

    override fun onUpdateValue(value: Boolean) {
        binding.img.setBackgroundResource(
            if (value) R.drawable.bg_switch_button_on else R.drawable.bg_switch_button_off
        )
        binding.subTitle.text = if (value) "已开启" else "已关闭"
        view.isEnabled = control.canToggle
    }

    override fun onClick() = control.toggle()
}

@Wrapper(MediaPlayingState::class)
class MediaPlayingStateWrapper(context: Context, private val state: MediaPlayingState) :
    ViewMiwuWrapper<Int>(context, state) {
    private val binding by viewBinding(MiotWidgetStatusTextBinding::inflate)
    override val view get() = binding.root

    override fun initWrapper() {
        binding.title.text = "--"
        binding.subTitle.text = "播放状态"
    }

    override fun onUpdateValue(value: Int) {
        binding.title.text = state.labelFor(value) ?: "--"
    }
}

@Wrapper(MediaRemoteButton::class)
class MediaRemoteButtonWrapper(context: Context, private val button: MediaRemoteButton) :
    MiwuActionWrapper(context, button) {
    private val binding by viewBinding(MiotWidgetListButtonBinding::inflate)
    override val onClickView get() = binding.on
    override val view get() = binding.root

    override fun initWrapper() {
        binding.on.setIcon(icon)
        binding.on.setColorFilter(android.graphics.Color.WHITE)
        binding.desc.text = when (actionName) {
            "volume-down" -> "降低音量"
            "volume-up" -> "提高音量"
            "mute-on" -> "静音"
            "mute-off" -> "取消静音"
            else -> descriptionTranslation
        }
        binding.on.contentDescription = binding.desc.text
    }

    override fun onClick() = button.press()
}
