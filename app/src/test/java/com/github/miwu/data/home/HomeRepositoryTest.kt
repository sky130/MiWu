package com.github.miwu.data.home

import com.github.miwu.BuildConfig
import com.github.miwu.domain.gateway.MiotClientFactory
import com.github.miwu.domain.model.DeviceMetadata
import com.github.miwu.domain.model.LoginState
import com.github.miwu.domain.repository.AccountRepository
import com.github.miwu.domain.repository.DeviceMetadataRepository
import com.github.miwu.domain.repository.SettingsRepository
import com.github.miwu.domain.repository.FavoriteDeviceRepository
import com.github.miwu.domain.usecase.device.ResolveDeviceSessionUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import miwu.miot.client.MiotUserClient
import miwu.miot.client.transport.TransportMiotHomeClient
import miwu.miot.model.MiotResponse
import miwu.miot.model.MiotSuccess
import miwu.miot.model.MiotUser
import miwu.miot.model.miot.DeviceList
import miwu.miot.model.miot.HomeList
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.miot.MiotHome
import miwu.miot.model.miot.SceneList
import miwu.miot.model.miot.UserInfo
import miwu.support.mock.MockMiotDevice
import miwu.miot.model.request.GetDevices
import miwu.miot.model.request.GetHome
import miwu.miot.model.request.GetScene
import miwu.miot.model.request.RunNewScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeRepositoryTest {
    private val account = Account()
    private val client = HomeClient()
    private val settings = object : SettingsRepository {
        override var selectedHomeId = 0L
        override var selectedOwnerId = 0L
        override var hasPendingCrash = false
        override var mockModeEnabled = false
    }
    private val metadata = object : DeviceMetadataRepository {
        override val metadata = MutableStateFlow(DeviceMetadata())
        override suspend fun ensureIcons(models: Collection<String>) = error("图标不可用")
        override suspend fun updateRooms(rooms: Map<String, String>) {
            metadata.value = DeviceMetadata(rooms = rooms)
        }

        override suspend fun clear() {
            metadata.value = DeviceMetadata()
        }
    }

    @Test
    fun unavailableHomeCanBeRetriedWhileDevicesDoNotWaitForScenesOrIcons() = runTest {
        client.unavailable = 1L
        val repository = repository()
        runCurrent()
        val homes = checkNotNull(repository.homes.value.getOrNull())
        assertEquals(2, homes.size)
        assertEquals("2", repository.currentHome.value.getOrNull()?.home?.id)
        assertTrue("device-2" in metadata.metadata.value.rooms)

        assertTrue(repository.selectHome(homes.first()).isFailure)
        assertEquals(2L, settings.selectedHomeId)
        client.unavailable = null
        repository.selectHome(homes.first()).getOrThrow()
        client.scenes.completeExceptionally(IllegalStateException("场景不可用"))
        runCurrent()
        val current = checkNotNull(repository.currentHome.value.getOrNull())
        assertTrue(current.devices.any { it.did == "device-1" })
        assertTrue(current.scenes.isEmpty())
        assertEquals(1L, settings.selectedHomeId)
    }

    @Test
    fun mockModeDoesNotExecuteScenesThroughTheRemoteClient() = runTest {
        val scene = scene("mock-scene")
        client.scene = scene
        client.scenes.complete(Unit)
        settings.mockModeEnabled = true
        val repository = repository()
        runCurrent()

        assertTrue(repository.currentHome.value.getOrNull()?.scenes?.contains(scene) == true)
        assertTrue(repository.runScene(scene).isSuccess)
        assertEquals(0, client.runSceneCalls)
    }

    @Test
    fun mockModeAddsGeneratedDevicesToTheCurrentHome() = runTest {
        settings.mockModeEnabled = true
        val repository = repository()
        runCurrent()

        val current = checkNotNull(repository.currentHome.value.getOrNull())
        if (BuildConfig.MOCK_MODE_AVAILABLE) {
            assertTrue(current.devices.any { it.did.startsWith("mock-") })
        } else {
            assertTrue(current.devices.none { it.did.startsWith("mock-") })
        }
    }

    @Test
    fun pullToRefreshRetriesListAndKeepsTheSelectedHomeOnDeviceFailure() = runTest {
        client.failList = true
        val repository = repository()
        runCurrent()
        assertNull(repository.homes.value.getOrNull())
        client.failList = false
        repository.refreshCurrentHome()
        assertEquals("1", repository.currentHome.value.getOrNull()?.home?.id)

        client.unavailable = 1L
        repository.refreshCurrentHome()
        assertEquals(1L, settings.selectedHomeId)
        client.unavailable = null
        repository.refreshCurrentHome()
        assertEquals("1", repository.currentHome.value.getOrNull()?.home?.id)
    }

    @Test
    fun newSelectionWinsAgainstEarlierRefresh() = runTest {
        val repository = repository()
        runCurrent()
        val second = checkNotNull(repository.homes.value.getOrNull()).last()
        val blocked = CompletableDeferred<Unit>()
        client.nextDevices = blocked
        val refresh = launch { repository.refreshCurrentHome() }
        runCurrent()
        repository.selectHome(second).getOrThrow()
        blocked.complete(Unit)
        refresh.join()
        assertEquals(second, repository.currentHome.value.getOrNull()?.home)
        assertEquals(2L, settings.selectedHomeId)
        assertTrue("device-2" in metadata.metadata.value.rooms)
    }

    @Test
    fun changingAccountsClearsOldDevicesBeforeTheNextListArrives() = runTest {
        val repository = repository()
        runCurrent()
        assertEquals("1", repository.currentHome.value.getOrNull()?.home?.id)
        val blocked = CompletableDeferred<Unit>()
        client.nextDevices = blocked
        account.currentUser = checkNotNull(account.currentUser).copy(userId = "2")
        account.loginState.value = LoginState.Success(2)
        runCurrent()
        assertNull(repository.currentHome.value.getOrNull())
        assertTrue(metadata.metadata.value.rooms.isEmpty())
        blocked.complete(Unit)
        runCurrent()
        assertEquals("1", repository.currentHome.value.getOrNull()?.home?.id)
    }

    @Test
    fun mockFavoriteCannotOpenWhenMockModeIsDisabled() = runTest {
        val mock = MockMiotDevice("Mock", "mock-favorite", "mock.model", "urn:miot-spec-v2:device:light:0000A001:test-1:1")
        val favorites = object : FavoriteDeviceRepository {
            override val devices = MutableStateFlow(listOf(mock))
            override fun find(did: String, uid: Long): MiotDevice? = devices.value.firstOrNull { it.did == did }
            override suspend fun add(device: MiotDevice) = Unit
            override suspend fun remove(device: MiotDevice) = Unit
            override suspend fun updateOrder(devices: List<MiotDevice>) = Unit
        }
        val repository = repository()
        runCurrent()
        val resolve = ResolveDeviceSessionUseCase(account, repository, favorites, settings)

        assertNull(resolve(mock.did))
        settings.mockModeEnabled = true
        assertEquals(mock.did, resolve(mock.did)?.device?.did)
    }

    @Test
    fun deviceShortcutRejectsPreviousHomeBeforeAccountChangeIsCollected() = runTest {
        val repository = repository()
        runCurrent()
        val favorites = object : FavoriteDeviceRepository {
            override val devices = MutableStateFlow(emptyList<MiotDevice>())
            override fun find(did: String, uid: Long): MiotDevice? = null
            override suspend fun add(device: MiotDevice) = Unit
            override suspend fun remove(device: MiotDevice) = Unit
            override suspend fun updateOrder(devices: List<MiotDevice>) = Unit
        }
        val resolve = ResolveDeviceSessionUseCase(account, repository, favorites, settings)
        assertEquals(1L, resolve("device-1")?.sessionId)
        account.loginState.value = LoginState.NetworkError("暂时离线", 1)
        assertEquals(1L, resolve("device-1")?.sessionId)
        account.currentUser = checkNotNull(account.currentUser).copy(userId = "2")
        account.loginState.value = LoginState.Success(2)
        assertNull(resolve("device-1"))
        runCurrent()
        assertEquals(2L, resolve("device-1")?.sessionId)
    }

    @Test
    fun lateRefreshAfterLogoutCannotRestoreRoomsOrSelection() = runTest {
        val repository = repository()
        runCurrent()
        val blocked = CompletableDeferred<Unit>()
        client.nextDevices = blocked
        val refresh = launch { repository.refreshCurrentHome() }
        runCurrent()
        account.logout()
        runCurrent()
        blocked.complete(Unit)
        refresh.join()
        assertNull(repository.currentHome.value.getOrNull())
        assertNull(repository.homes.value.getOrNull())
        assertEquals(0L, settings.selectedHomeId)
        assertTrue(metadata.metadata.value.rooms.isEmpty())
    }

    private fun TestScope.repository() = HomeRepositoryImpl(
        account, metadata, settings, HomeDataLoader(StandardTestDispatcher(testScheduler), settings),
        object : MiotClientFactory {
            override fun createHomeClient(user: MiotUser) = client
            override fun createDeviceClient(user: MiotUser) = error("未预期的设备请求")
            override fun createUserClient(user: MiotUser) = object : MiotUserClient {
                override suspend fun getUserInfo() = Result.success(MiotSuccess(UserInfo(1, "", "")))
                override suspend fun getIsServiceTokenValid() = Result.success(true)
            }

            override fun close() = error("家庭仓库不能关闭账号会话")
        },
        backgroundScope,
    )

    private fun scene(id: String) = miwu.miot.model.miot.MiotScene(
        authed = emptyList(),
        createTime = "",
        enable = true,
        iconUrl = "",
        lastEditTime = "",
        name = id,
        sceneAction = miwu.miot.model.miot.MiotScene.SceneAction(emptyList(), 0),
        sceneId = id,
        tags = miwu.miot.model.miot.MiotScene.Tags(),
        templateId = "",
        type = 0,
        version = 0,
    )

    private class Account : AccountRepository {
        override var currentUser: MiotUser? = MiotUser("1", "c", 0, "", "", "pass", "", "")
        override val loginState = MutableStateFlow<LoginState>(LoginState.Success(1))
        override suspend fun saveUser(user: MiotUser) = error("未预期的账号保存")
        override suspend fun logout(): Result<Unit> {
            currentUser = null
            loginState.value = LoginState.LoggedOut
            return Result.success(Unit)
        }
    }

    private class HomeClient : TransportMiotHomeClient() {
        var failList = false
        var unavailable: Long? = null
        var nextDevices: CompletableDeferred<Unit>? = null
        var scene: miwu.miot.model.miot.MiotScene? = null
        var runSceneCalls = 0
        val scenes = CompletableDeferred<Unit>()

        override suspend fun requestHomes(body: GetHome): MiotResponse<HomeList> {
            if (failList) error("无法加载家庭列表")
            return MiotResponse(0, result = HomeList(false, listOf(home("1"), home("2")), ""))
        }

        override suspend fun requestDevices(body: GetDevices): MiotResponse<DeviceList> {
            nextDevices?.also { nextDevices = null }?.await()
            if (body.homeId == unavailable) error("家庭不可用")
            val device = MiotDevice(
                bssid = "", comFlag = 0, did = "device-${body.homeId}", extra = MiotDevice.Extra(),
                freqFlag = false, isOnline = true, latitude = "", longitude = "", mac = "", model = "test",
                specType = "urn:miot-spec-v2:device:light:0000A001:test-1:1",
                name = "test", orderTime = 0, permitLevel = 0, pid = 0, token = "", uid = 1,
            )
            return MiotResponse(0, result = DeviceList(deviceInfo = listOf(device), hasMore = false, maxDid = ""))
        }

        override suspend fun requestScenes(body: GetScene): MiotResponse<SceneList> {
            scenes.await()
            return MiotResponse(0, result = SceneList(0, listOfNotNull(scene)))
        }

        override suspend fun requestRunScene(body: RunNewScene): MiotResponse<JsonElement> {
            runSceneCalls++
            error("未预期的场景请求")
        }

        private fun home(id: String) = MiotHome(
            address = "", background = "", bssid = "", carDid = "", cityId = 0, createTime = 0,
            dids = emptyList(), icon = "", id = id, latitude = 0.0, longitude = 0.0, name = id,
            permitLevel = 0, popupFlag = 0, popupTimeStamp = 0, rooms = emptyList(), shareFlag = 0,
            smartRoomBackground = "", status = 0, tempDids = JsonNull, uid = 1,
        )
    }
}
