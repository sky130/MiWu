package miwu.android.wrapper.fan

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.widget.SeekBar
import androidx.core.view.isVisible
import androidx.core.view.ViewCompat
import miwu.android.R
import miwu.android.databinding.MiotWidgetFanLevelsBinding
import miwu.android.wrapper.base.ViewMiwuWrapper
import miwu.annotation.Wrapper
import miwu.widget.FanLevelController

@Wrapper(FanLevelController::class)
class FanLevelControllerWrapper(context: Context, private val controller: FanLevelController) :
    ViewMiwuWrapper<Int>(context, controller), SeekBar.OnSeekBarChangeListener {

    private val binding by viewBinding(MiotWidgetFanLevelsBinding::inflate)
    private val slider get() = binding.seekbar
    override val view get() = binding.root
    private var lastManual = 0
    private var tracking = false
    private var cancelled = false

    @SuppressLint("ClickableViewAccessibility")
    override fun initWrapper() {
        slider.configure(
            lastIndex = controller.lastManualIndex,
            hasLevels = controller.options.isNotEmpty(),
            step = controller.valueStepOrNull,
            hasAuto = controller.automatic != null,
        )
        slider.contentDescription = descriptionTranslation
        slider.isEnabled = false
        slider.setOnTouchListener { _, event ->
            cancelled = event.actionMasked == MotionEvent.ACTION_CANCEL
            false
        }
        slider.setOnSeekBarChangeListener(this)
        val automatic = controller.automatic
        binding.auto.isVisible = automatic != null
        binding.auto.isEnabled = false
        if (automatic == null) return
        binding.auto.contentDescription = "$descriptionTranslation · ${context.getString(R.string.Auto)}"
        binding.auto.onClick {
            if (isSelected) controller.manualLevel(lastManual)?.let(controller::select)
            else controller.select(automatic)
        }
    }

    override fun onUpdateValue(value: Int) {
        val index = controller.manualIndex(value)
        if (index != null) lastManual = index
        slider.isEnabled = controller.allowWrite && (controller.lastManualIndex > 0 ||
            controller.lastManualIndex == 0 && controller.automatic != null)
        binding.auto.isEnabled = binding.auto.isVisible && slider.isEnabled
        slider.progress = lastManual
        render(value)
    }

    private fun render(value: Int) {
        val automatic = value == controller.automatic
        binding.auto.isSelected = automatic
        val label = valueListOfOrNull(value)?.descriptionTranslation?.ifBlank { null } ?: "$value$valueUnit"
        slider.showValue(label, automatic)
        ViewCompat.setStateDescription(slider, label)
    }

    override fun onStartTrackingTouch(seekBar: SeekBar) {
        tracking = true
        stopUpdate()
        if (binding.auto.isSelected) controller.manualLevel(seekBar.progress)?.let(::render)
    }

    override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
        if (!fromUser) return
        val level = controller.manualLevel(progress) ?: return
        if (tracking) render(level) else controller.select(level)
    }

    override fun onStopTrackingTouch(seekBar: SeekBar) {
        val level = controller.manualLevel(seekBar.progress)
        tracking = false
        if (!cancelled && level != null) controller.select(level)
        continueUpdate()
    }

    override fun onRecycler() {
        tracking = false
        cancelled = false
        slider.isEnabled = false
        binding.auto.isEnabled = false
        slider.setOnTouchListener(null)
        slider.setOnSeekBarChangeListener(null)
        super.onRecycler()
    }
}
