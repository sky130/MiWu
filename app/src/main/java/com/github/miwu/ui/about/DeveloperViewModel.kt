package com.github.miwu.ui.about

import androidx.lifecycle.ViewModel
import com.github.miwu.BuildConfig
import com.github.miwu.domain.repository.SettingsRepository
import org.koin.core.annotation.KoinViewModel

@KoinViewModel
class DeveloperViewModel(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    val mockModeEnabled: Boolean
        get() = BuildConfig.DEBUG && settingsRepository.mockModeEnabled

    fun setMockModeEnabled(enabled: Boolean) {
        if (BuildConfig.DEBUG) settingsRepository.mockModeEnabled = enabled
    }
}
