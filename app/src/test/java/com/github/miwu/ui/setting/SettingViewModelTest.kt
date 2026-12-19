package com.github.miwu.ui.setting

import com.github.miwu.domain.model.MainPage
import com.github.miwu.domain.repository.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingViewModelTest {
    private val settings = object : SettingsRepository {
        override var mainPageOrder = MainPage.sortable
        override var selectedHomeId = 1L
        override var selectedOwnerId = 2L
        override var hasPendingCrash = false
    }

    @Test
    fun movesPagesInBothDirectionsAndRestoresTheSavedOrder() {
        val editor = SettingViewModel(settings)
        assertTrue(editor.movePage(3, 0))
        assertTrue(editor.movePage(2, 3))
        val expected = listOf(MainPage.ROOMS, MainPage.FAVORITES, MainPage.SCENES, MainPage.DEVICES)
        assertEquals(expected, editor.pages.value)
        assertEquals(expected, SettingViewModel(settings).pages.value)
        assertEquals(1L, settings.selectedHomeId)
        assertEquals(2L, settings.selectedOwnerId)
    }

    @Test
    fun ignoresDetachedRowsAndOutOfBoundsMoves() {
        val editor = SettingViewModel(settings)
        assertFalse(editor.movePage(-1, 0))
        assertFalse(editor.movePage(0, -1))
        assertFalse(editor.movePage(3, 4))
        assertFalse(editor.movePage(4, 0))
        assertFalse(editor.movePage(2, 2))
        assertEquals(MainPage.sortable, settings.mainPageOrder)
    }
}
