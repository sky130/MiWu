package com.github.miwu.ui.about

import com.github.miwu.BuildConfig
import com.github.miwu.domain.repository.SettingsRepository
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeveloperViewModelTest {
    @Test
    fun mockModeToggleIsPersistedThroughSettingsRepository() {
        val settings = FakeSettingsRepository()
        val viewModel = DeveloperViewModel(settings)

        assertFalse(viewModel.mockModeEnabled)

        viewModel.setMockModeEnabled(true)
        if (BuildConfig.MOCK_MODE_AVAILABLE) {
            assertTrue(settings.mockModeEnabled)
            assertTrue(viewModel.mockModeEnabled)
        } else {
            assertFalse(settings.mockModeEnabled)
            assertFalse(viewModel.mockModeEnabled)
        }

        viewModel.setMockModeEnabled(false)
        assertFalse(settings.mockModeEnabled)
        assertFalse(viewModel.mockModeEnabled)
    }

    private class FakeSettingsRepository : SettingsRepository {
        override var selectedHomeId = 0L
        override var selectedOwnerId = 0L
        override var hasPendingCrash = false
        override var mockModeEnabled = false
    }
}
