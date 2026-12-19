package com.github.miwu.ui.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.miwu.domain.model.LoginState
import com.github.miwu.domain.model.MAX_TILE_SCENES
import com.github.miwu.domain.model.SceneLoadState
import com.github.miwu.domain.model.SceneSelectionKey
import com.github.miwu.domain.model.selectedScenes
import com.github.miwu.domain.repository.AccountRepository
import com.github.miwu.domain.repository.HomeRepository
import com.github.miwu.domain.repository.SceneSelectionRepository
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import miwu.miot.model.miot.MiotScene
import org.koin.core.annotation.KoinViewModel

internal sealed interface SceneEditorState {
    data object Loading : SceneEditorState
    data object Unavailable : SceneEditorState
    data object SignedOut : SceneEditorState

    data class Ready(
        val key: SceneSelectionKey,
        val sessionId: Long,
        val selected: List<MiotScene>,
        val available: List<MiotScene>,
    ) : SceneEditorState {
        val ids = selected.map { it.sceneId }
    }
}

@KoinViewModel
class EditSceneViewModel(
    private val account: AccountRepository,
    private val home: HomeRepository,
    private val selection: SceneSelectionRepository,
) : ViewModel() {
    internal val state = combine(
        account.loginState,
        home.currentHome,
        selection.selections,
    ) { _, _, _ -> snapshot() }.distinctUntilChanged()

    private fun snapshot(): SceneEditorState {
        val login = account.loginState.value
        if (login == LoginState.Loading) return SceneEditorState.Loading
        val sessionId = login.sessionId ?: return SceneEditorState.SignedOut
        val userId = account.currentUser?.userId?.takeIf { it.isNotBlank() } ?: return SceneEditorState.SignedOut
        val current = home.currentHome.value
        if (current.isLoading) return SceneEditorState.Loading
        val data = current.getOrNull() ?: return SceneEditorState.Unavailable
        if (data.sessionId != sessionId || data.sceneLoadState == SceneLoadState.LOADING) {
            return SceneEditorState.Loading
        }
        if (data.sceneLoadState == SceneLoadState.ERROR) return SceneEditorState.Unavailable
        val key = SceneSelectionKey(userId, data.home.id, data.home.uid)
        val selected = selectedScenes(data.scenes, selection.selections.value[key])
        val selectedIds = selected.map { it.sceneId }.toSet()
        val available = data.scenes.filter { it.sceneId.isNotBlank() && it.sceneId !in selectedIds }
            .distinctBy { it.sceneId }
        return SceneEditorState.Ready(key, sessionId, selected, available)
    }

    internal fun save(source: SceneEditorState.Ready, ids: List<String>) {
        // A drag may finish after a home switch, an account change or a refresh.
        if (ids == source.ids || ids.size > MAX_TILE_SCENES || source != snapshot()) return
        if (ids.any { id -> id !in source.ids && source.available.none { it.sceneId == id } }) return
        selection.save(source.key, ids)
    }

    fun retry() {
        viewModelScope.launch { home.refreshCurrentHome() }
    }
}
