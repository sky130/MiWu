package com.github.miwu.ui.setting

import androidx.lifecycle.ViewModel
import com.github.miwu.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.core.annotation.KoinViewModel

@KoinViewModel
class SettingViewModel(private val settings: SettingsRepository) : ViewModel() {
    private val mutablePages = MutableStateFlow(settings.mainPageOrder)
    val pages = mutablePages.asStateFlow()

    fun movePage(from: Int, to: Int): Boolean {
        val current = pages.value
        if (from == to || from !in current.indices || to !in current.indices) return false
        val reordered = current.toMutableList().apply { add(to, removeAt(from)) }
        settings.mainPageOrder = reordered
        mutablePages.value = reordered
        return true
    }
}
