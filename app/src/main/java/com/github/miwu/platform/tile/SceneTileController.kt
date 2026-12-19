package com.github.miwu.platform.tile

import com.github.miwu.di.AppScope
import com.github.miwu.domain.model.LoginState
import com.github.miwu.domain.model.SceneLoadState
import com.github.miwu.domain.model.SceneSelectionKey
import com.github.miwu.domain.model.SceneTarget
import com.github.miwu.domain.model.selectedScenes
import com.github.miwu.domain.repository.AccountRepository
import com.github.miwu.domain.repository.HomeRepository
import com.github.miwu.domain.repository.SceneSelectionRepository
import com.github.miwu.utils.runCatchingSuspend
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import miwu.miot.model.miot.MiotScene
import org.koin.core.annotation.Singleton

enum class SceneTileStatus { READY, LOADING, LOGIN_REQUIRED, EMPTY, ERROR }
enum class SceneResult { SENT, FAILURE, UNKNOWN }

internal class SceneExecution(val tileId: Int, val result: SceneResult)

data class SceneTileItem(
    val sceneId: String,
    val name: String,
    val clickId: String,
    val iconUrl: String = "",
)

data class SceneTileContent(
    val items: List<SceneTileItem> = emptyList(),
    val status: SceneTileStatus = SceneTileStatus.READY,
    val notice: SceneResult? = null,
)

@Singleton
class SceneTileController(
    private val accountRepository: AccountRepository,
    private val homeRepository: HomeRepository,
    private val selectionRepository: SceneSelectionRepository,
    @AppScope private val applicationScope: CoroutineScope,
) {
    private val mutableResults = MutableSharedFlow<SceneExecution>()
    internal val results = mutableResults.asSharedFlow()
    private val pages = mutableMapOf<Int, Page>()

    private data class Source(
        val target: SceneTarget,
        val userId: String,
        val scenes: List<MiotScene>,
    )

    private class Page(val source: Source) {
        private var items = source.scenes.map {
            SceneTileItem(it.sceneId, it.name, UUID.randomUUID().toString(), it.iconUrl)
        }
        var running = false
        var lastExecution: SceneExecution? = null
        var notice: SceneResult? = null

        fun consume(clickId: String): MiotScene? {
            val index = items.indexOfFirst { it.clickId == clickId }
            if (index < 0) return null
            // Wear may resend the last click on refresh, even if it arrived while we were busy.
            items = items.map {
                if (it.clickId == clickId) it.copy(clickId = UUID.randomUUID().toString()) else it
            }
            if (running) return null
            lastExecution = null
            notice = null
            running = true
            return source.scenes[index]
        }

        fun content() = SceneTileContent(items, notice = notice)
    }

    @Synchronized
    fun remove(tileId: Int) {
        pages.remove(tileId)
    }

    @Synchronized
    fun request(tileId: Int, lastClickableId: String): SceneTileContent {
        val (status, source) = snapshot()
        if (source == null) {
            pages.remove(tileId)
            return SceneTileContent(status = status)
        }
        val page = pages[tileId]?.takeIf { it.source == source }
            ?: Page(source).also { pages[tileId] = it }
        page.consume(lastClickableId)?.let { scene ->
            applicationScope.launch { execute(tileId, page, scene) }
        }
        return page.content()
    }

    @Synchronized
    internal fun setNotice(event: SceneExecution, visible: Boolean): Boolean {
        val page = pages[event.tileId] ?: return false
        if (page.lastExecution !== event || !isCurrent(event.tileId, page)) return false
        page.notice = if (visible) event.result else null
        return true
    }

    private fun snapshot(): Pair<SceneTileStatus, Source?> {
        val login = accountRepository.loginState.value
        if (login == LoginState.Loading) return SceneTileStatus.LOADING to null
        val userId = accountRepository.currentUser?.userId
        if (login.sessionId == null || userId.isNullOrBlank()) return SceneTileStatus.LOGIN_REQUIRED to null
        val current = homeRepository.currentHome.value
        if (current.isLoading) return SceneTileStatus.LOADING to null
        val data = current.getOrNull() ?: return SceneTileStatus.ERROR to null
        if (data.sessionId != login.sessionId || data.sceneLoadState == SceneLoadState.LOADING) {
            return SceneTileStatus.LOADING to null
        }
        if (data.sceneLoadState == SceneLoadState.ERROR) return SceneTileStatus.ERROR to null
        val key = SceneSelectionKey(userId, data.home.id, data.home.uid)
        val scenes = selectedScenes(data.scenes, selectionRepository.selections.value[key])
        if (scenes.isEmpty()) return SceneTileStatus.EMPTY to null
        return SceneTileStatus.READY to Source(
            target = data.sceneTarget(),
            userId = userId,
            scenes = scenes,
        )
    }

    @Synchronized
    private fun isCurrent(tileId: Int, page: Page) =
        pages[tileId] === page && snapshot().second == page.source

    private suspend fun execute(tileId: Int, page: Page, scene: MiotScene) {
        try {
            if (!isCurrent(tileId, page)) return
            // A timeout does not prove that the scene failed. Do not retry a write.
            val result = withTimeoutOrNull(5_000L) {
                val target = page.source.target
                runCatchingSuspend { homeRepository.runScene(scene, target).getOrThrow() }.fold(
                    onSuccess = { SceneResult.SENT },
                    onFailure = { SceneResult.FAILURE },
                )
            } ?: SceneResult.UNKNOWN
            val event = SceneExecution(tileId, result)
            synchronized(this) {
                if (!isCurrent(tileId, page)) return
                page.lastExecution = event
            }
            mutableResults.emit(event)
        } finally {
            synchronized(this) { page.running = false }
        }
    }
}
