package com.github.miwu.data.settings

import com.github.miwu.domain.model.MainPage
import com.github.miwu.domain.repository.SettingsRepository
import org.koin.core.annotation.Singleton

@Singleton
class SettingsRepositoryImpl : SettingsRepository {
    override var mainPageOrder: List<MainPage>
        get() = decodeMainPageOrder(AppSettings.mainPageOrder.value)
        set(value) {
            AppSettings.mainPageOrder.value = value.filterNot { it == MainPage.MORE }
                .joinToString(",") { it.id.toString() }
        }

    override var selectedHomeId: Long
        get() = AppSettings.homeId.value
        set(value) {
            AppSettings.homeId.value = value
        }

    override var selectedOwnerId: Long
        get() = AppSettings.ownerId.value
        set(value) {
            AppSettings.ownerId.value = value
        }

    override var hasPendingCrash: Boolean
        get() = AppSettings.isCrash.value
        set(value) {
            AppSettings.isCrash.value = value
        }
}

internal fun decodeMainPageOrder(value: String): List<MainPage> {
    val pages = MainPage.sortable.associateBy { it.id }
    val saved = value.split(',').mapNotNull { pages[it.toLongOrNull()] }
    return (saved + MainPage.sortable).distinct()
}
