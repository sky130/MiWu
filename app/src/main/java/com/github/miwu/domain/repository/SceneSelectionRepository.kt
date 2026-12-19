package com.github.miwu.domain.repository

import com.github.miwu.domain.model.SceneSelectionKey
import kotlinx.coroutines.flow.StateFlow

interface SceneSelectionRepository {
    val selections: StateFlow<Map<SceneSelectionKey, List<String>>>

    fun save(key: SceneSelectionKey, sceneIds: List<String>)
}
