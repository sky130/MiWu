package com.github.miwu.data.settings

import android.content.Context
import androidx.core.content.edit
import com.github.miwu.domain.model.MAX_TILE_SCENES
import com.github.miwu.domain.model.SceneSelectionKey
import com.github.miwu.domain.repository.SceneSelectionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import org.koin.core.annotation.Singleton

@Singleton
class SceneSelectionRepositoryImpl(context: Context) : SceneSelectionRepository {
    private val preferences = context.getSharedPreferences("scene_tile_selections", Context.MODE_PRIVATE)
    private val mutableSelections = MutableStateFlow(readSelections())
    override val selections = mutableSelections.asStateFlow()

    @Synchronized
    override fun save(key: SceneSelectionKey, sceneIds: List<String>) {
        val ids = sceneIds.normalized()
        if (mutableSelections.value[key] == ids) return
        preferences.edit { putString(Json.encodeToString(key), Json.encodeToString(ids)) }
        mutableSelections.value = mutableSelections.value + (key to ids)
    }

    private fun readSelections(): Map<SceneSelectionKey, List<String>> = buildMap {
        for ((key, value) in preferences.all) {
            if (value !is String) continue
            try {
                val home = Json.decodeFromString<SceneSelectionKey>(key)
                val ids = Json.decodeFromString<List<String>>(value)
                put(home, ids.normalized())
            } catch (_: IllegalArgumentException) {
                // Ignore a damaged entry without losing other homes' selections.
            }
        }
    }

    private fun List<String>.normalized() = asSequence().filter { it.isNotBlank() }
        .distinct().take(MAX_TILE_SCENES).toList()
}
