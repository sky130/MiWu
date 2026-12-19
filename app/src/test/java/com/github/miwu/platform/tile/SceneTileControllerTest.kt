package com.github.miwu.platform.tile

import com.github.miwu.domain.model.HomeData
import com.github.miwu.domain.model.LoginState
import com.github.miwu.domain.model.SceneLoadState
import com.github.miwu.domain.model.SceneSelectionKey
import com.github.miwu.domain.model.SceneTarget
import com.github.miwu.domain.repository.AccountRepository
import com.github.miwu.domain.repository.HomeRepository
import com.github.miwu.domain.repository.SceneSelectionRepository
import com.github.miwu.ui.edit.EditSceneViewModel
import com.github.miwu.ui.edit.SceneEditorState
import fr.haan.resultat.Resultat
import fr.haan.resultat.toResultat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import miwu.miot.model.MiotUser
import miwu.miot.model.miot.MiotHome
import miwu.miot.model.miot.MiotScene
import miwu.miot.model.miot.UserInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SceneTileControllerTest {
    private val login = MutableStateFlow<LoginState>(LoginState.Success(1))
    private val account = object : AccountRepository {
        override val currentUser = MiotUser("1", "", 0, "", "", "", "", "")
        override val loginState = login
        override suspend fun saveUser(user: MiotUser) = error("Unexpected save")
        override suspend fun logout() = error("Unexpected logout")
    }
    private val home = MiotHome(
        address = "", background = "", bssid = "", carDid = "", cityId = 0, createTime = 0,
        dids = emptyList(), icon = "", id = "1", latitude = 0.0, longitude = 0.0, name = "",
        permitLevel = 0, popupFlag = 0, popupTimeStamp = 0, rooms = emptyList(), shareFlag = 0,
        smartRoomBackground = "", status = 0, tempDids = JsonNull, uid = 1,
    )
    private val scene = MiotScene(
        authed = emptyList(), createTime = "", enable = true, iconUrl = "", lastEditTime = "",
        name = "回家", sceneAction = MiotScene.SceneAction(emptyList(), 0), sceneId = "1",
        tags = MiotScene.Tags(), templateId = "", type = 0, version = 0,
    )
    private val data = HomeData(home, emptyMap(), listOf(scene), emptyList(), emptyMap(), 1)
    private val current = MutableStateFlow(Result.success(data).toResultat())
    private val calls = mutableListOf<String>()
    private val response = CompletableDeferred<Result<Unit>>()
    private val repository = object : HomeRepository {
        override val currentHome = current
        override val homes = MutableStateFlow(Resultat.loading<List<MiotHome>>())
        override val userInfo = MutableStateFlow(UserInfo(1, "", ""))
        override suspend fun selectHome(home: MiotHome) = error("Unexpected selection")
        override suspend fun refreshHomes() = error("Unexpected load")
        override suspend fun refreshCurrentHome() = error("Unexpected refresh")
        override suspend fun runScene(scene: MiotScene, expected: SceneTarget?): Result<Unit> {
            check(expected == current.value.getOrNull()?.sceneTarget())
            calls += scene.sceneId
            return response.await()
        }
    }

    private val selection = object : SceneSelectionRepository {
        override val selections = MutableStateFlow<Map<SceneSelectionKey, List<String>>>(emptyMap())
        override fun save(key: SceneSelectionKey, sceneIds: List<String>) {
            selections.value += key to sceneIds
        }
    }

    private val events = mutableListOf<SceneExecution>()
    private val results get() = events.map { it.result }

    private fun TestScope.controller(): SceneTileController {
        val controller = SceneTileController(account, repository, selection, backgroundScope)
        backgroundScope.launch { controller.results.collect { events += it } }
        return controller
    }

    @Test
    fun distinguishesAccountAndHomeStatesBeforeIssuingActions() = runTest {
        val controller = controller()
        fun status() = controller.request(1, "").status
        login.value = LoginState.Loading
        assertEquals(SceneTileStatus.LOADING, status())
        login.value = LoginState.LoggedOut
        assertEquals(SceneTileStatus.LOGIN_REQUIRED, status())
        login.value = LoginState.Success(1)
        current.value = Resultat.loading()
        assertEquals(SceneTileStatus.LOADING, status())
        current.value = Result.failure<HomeData>(IllegalStateException()).toResultat()
        assertEquals(SceneTileStatus.ERROR, status())
        current.value = Result.success(data.copy(sceneLoadState = SceneLoadState.LOADING)).toResultat()
        assertEquals(SceneTileStatus.LOADING, status())
        current.value = Result.success(data.copy(sceneLoadState = SceneLoadState.ERROR)).toResultat()
        assertEquals(SceneTileStatus.ERROR, status())
        current.value = Result.success(data.copy(scenes = emptyList())).toResultat()
        assertEquals(SceneTileStatus.EMPTY, status())
        assertTrue(calls.isEmpty())
    }

    @Test
    fun showsFourScenesAndRunsTheCorrectSameNamedSceneOnce() = runTest {
        val controller = controller()
        val scenes = (1..5).map { scene.copy(sceneId = it.toString(), iconUrl = "https://example.com/$it.png") }
        current.value = Result.success(data.copy(scenes = scenes.take(4))).toResultat()
        assertEquals(4, controller.request(1, "").items.size)
        current.value = Result.success(data.copy(scenes = scenes)).toResultat()
        val page = controller.request(1, "")
        assertEquals(listOf("1", "2", "3", "4"), page.items.map { it.sceneId })
        assertEquals(scenes.take(4).map { it.iconUrl }, page.items.map { it.iconUrl })
        val click = page.items[1].clickId
        val refreshed = controller.request(1, click)
        assertNotEquals(click, refreshed.items[1].clickId)
        assertEquals(page.items[1], refreshed.items[1].copy(clickId = click))
        assertEquals(refreshed, controller.request(1, click))
        runCurrent()
        assertTrue(results.isEmpty())
        val busyClick = refreshed.items[0].clickId
        controller.request(1, busyClick)
        response.complete(Result.success(Unit))
        runCurrent()
        controller.request(1, click)
        controller.request(1, busyClick)
        runCurrent()
        assertEquals(listOf(SceneResult.SENT), results)
        assertTrue(controller.results.replayCache.isEmpty())
        assertEquals(listOf("2"), calls)
    }

    @Test
    fun editingSelectionInvalidatesOldClicksAndUsesOnlyThisHomesOrderedIds() = runTest {
        val controller = controller()
        val key = SceneSelectionKey("1", home.id, home.uid)
        val scenes = (1..6).map { scene.copy(sceneId = it.toString()) }
        current.value = Result.success(data.copy(scenes = scenes)).toResultat()
        val stale = controller.request(1, "").items.first().clickId
        selection.save(key, listOf("6", "3"))
        val edited = controller.request(1, stale)
        assertEquals(listOf("6", "3"), edited.items.map { it.sceneId })
        runCurrent()
        assertTrue(calls.isEmpty())
        response.complete(Result.success(Unit))
        controller.request(1, edited.items.first().clickId)
        runCurrent()
        assertEquals(listOf("6"), calls)
        selection.save(key, emptyList())
        assertEquals(SceneTileStatus.EMPTY, controller.request(1, "").status)
        current.value = Result.success(data.copy(home = home.copy(id = "2"))).toResultat()
        assertEquals("1", controller.request(1, "").items.single().sceneId)
    }

    @Test
    fun editorUpdatesTheTileAndDiscardsADragCompletedAfterSwitchingHomes() = runTest {
        val controller = controller()
        val editor = EditSceneViewModel(account, repository, selection)
        val scenes = (1..5).map { scene.copy(sceneId = it.toString()) }
        current.value = Result.success(data.copy(scenes = scenes)).toResultat()
        val initial = editor.state.first() as SceneEditorState.Ready
        assertEquals(listOf("1", "2", "3", "4"), initial.ids)
        assertEquals("5", initial.available.single().sceneId)
        editor.save(initial, initial.ids + "5")
        assertTrue(selection.selections.value.isEmpty())

        val chosen = listOf("5", "1")
        editor.save(initial, chosen)
        assertEquals(chosen, controller.request(1, "").items.map { it.sceneId })
        val beforeDrag = editor.state.first() as SceneEditorState.Ready
        current.value = Result.success(data.copy(home = home.copy(id = "2"), scenes = scenes)).toResultat()
        editor.save(beforeDrag, chosen.reversed())
        assertEquals(mapOf(initial.key to chosen), selection.selections.value)
        assertEquals(initial.ids, controller.request(1, "").items.map { it.sceneId })
        assertTrue(calls.isEmpty())
    }

    @Test
    fun fallbackNoticeDoesNotReplaceIconsOrExpireANewerResult() = runTest {
        val controller = controller()
        response.complete(Result.success(Unit))
        fun tap() = controller.request(1, controller.request(1, "").items.single().clickId)
        val page = tap()
        runCurrent()
        val first = events.single()
        assertTrue(controller.setNotice(first, true))
        assertEquals(page.copy(notice = SceneResult.SENT), controller.request(1, ""))
        assertNull(tap().notice)
        runCurrent()
        val next = events.last()
        assertTrue(controller.setNotice(next, true))
        assertFalse(controller.setNotice(first, false))
        assertEquals(SceneResult.SENT, controller.request(1, "").notice)
        assertTrue(controller.setNotice(next, false))
        assertNull(controller.request(1, "").notice)
        controller.remove(1)
        assertFalse(controller.setNotice(next, true))
    }

    @Test
    fun rejectsOtherTilesRestartsChangedHomesAndRemovedTiles() = runTest {
        val controller = controller()
        fun tap(click: String = "") = controller.request(1, click).items.single().clickId
        val first = tap()
        controller.request(2, first)
        controller().request(1, first)
        current.value = Result.success(data.copy(home = home.copy(id = "2"))).toResultat()
        val second = tap(first)
        controller.remove(1)
        val third = tap(second)
        login.value = LoginState.Success(2)
        assertEquals(SceneTileStatus.LOADING, controller.request(1, third).status)
        current.value = Result.success(data.copy(sessionId = 2)).toResultat()
        tap(third)
        runCurrent()
        assertTrue(calls.isEmpty())
    }

    @Test
    fun rechecksCurrentHomeBeforeDispatchAndDropsLateResults() = runTest {
        val controller = controller()
        fun tap() = controller.request(1, controller.request(1, "").items.single().clickId)
        tap()
        current.value = Result.success(data.copy(home = home.copy(id = "2"))).toResultat()
        runCurrent()
        assertTrue(calls.isEmpty())
        tap()
        runCurrent()
        current.value = Result.success(data).toResultat()
        response.complete(Result.success(Unit))
        runCurrent()
        assertTrue(results.isEmpty())
        assertEquals(listOf("1"), calls)
    }

    @Test
    fun timeoutDoesNotRetryAndNewUserActionCanReportFailure() = runTest {
        val controller = controller()
        val first = controller.request(1, "").items.single().clickId
        controller.request(1, first)
        advanceTimeBy(5_001)
        val timedOut = controller.request(1, first)
        assertEquals(listOf(SceneResult.UNKNOWN), results)
        assertEquals(1, calls.size)
        response.complete(Result.failure(IllegalStateException()))
        controller.request(1, timedOut.items.single().clickId)
        runCurrent()
        assertEquals(listOf(SceneResult.UNKNOWN, SceneResult.FAILURE), results)
        assertEquals(2, calls.size)
    }

    @Test
    fun cancellationRetiresTheClickWithoutPublishingAFailureOrRetrying() = runTest {
        val controller = controller()
        val click = controller.request(1, "").items.single().clickId
        controller.request(1, click)
        response.completeExceptionally(CancellationException("Cancelled"))
        runCurrent()
        val refreshed = controller.request(1, click)
        assertNotEquals(click, refreshed.items.single().clickId)
        runCurrent()
        assertTrue(results.isEmpty())
        assertEquals(1, calls.size)
    }
}
