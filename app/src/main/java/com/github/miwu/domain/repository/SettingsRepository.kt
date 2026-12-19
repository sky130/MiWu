package com.github.miwu.domain.repository

import com.github.miwu.domain.model.MainPage

interface SettingsRepository {
    /** 仅保存可排序的主页，更多页始终在最后。 */
    var mainPageOrder: List<MainPage>
    var selectedHomeId: Long
    var selectedOwnerId: Long
    var hasPendingCrash: Boolean
}
