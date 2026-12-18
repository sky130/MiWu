package com.github.miwu.ui.about

import com.github.miwu.BuildConfig
import com.github.miwu.databinding.ActivityDevBinding as Binding
import kndroidx.activity.ViewActivityX
import org.koin.androidx.viewmodel.ext.android.viewModel

class DeveloperActivity : ViewActivityX<Binding>(Binding::inflate) {
    override val viewModel: DeveloperViewModel by viewModel()

    override fun init() {
        if (!BuildConfig.DEBUG) {
            finish()
            return
        }
        binding.mockModeSwitch.setOnCheckedChangeListener { _, enabled ->
            if (enabled != viewModel.mockModeEnabled) viewModel.setMockModeEnabled(enabled)
        }
    }
}
