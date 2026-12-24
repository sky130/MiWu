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
        get() = BuildConfig.MOCK_MODE_AVAILABLE && settingsRepository.mockModeEnabled

    fun setMockModeEnabled(enabled: Boolean) {
        if (BuildConfig.MOCK_MODE_AVAILABLE) settingsRepository.mockModeEnabled = enabled
    }
}
