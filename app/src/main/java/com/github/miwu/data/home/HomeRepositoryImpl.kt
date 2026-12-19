package com.github.miwu.data.home

import com.github.miwu.di.AppScope
import com.github.miwu.domain.gateway.MiotClientFactory
import com.github.miwu.domain.model.HomeData
import com.github.miwu.domain.model.LoginState
import com.github.miwu.domain.model.SceneLoadState
import com.github.miwu.domain.model.SceneTarget
import com.github.miwu.domain.repository.AccountRepository
import com.github.miwu.domain.repository.DeviceMetadataRepository
import com.github.miwu.domain.repository.HomeRepository
import com.github.miwu.domain.repository.ResultState
import com.github.miwu.domain.repository.SettingsRepository
import com.github.miwu.utils.Logger
import com.github.miwu.utils.runCatchingSuspend
import fr.haan.resultat.Resultat
import fr.haan.resultat.toResultat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import miwu.miot.client.MiotHomeClient
import miwu.miot.model.miot.MiotHome
import miwu.miot.model.miot.MiotScene
import miwu.miot.model.miot.UserInfo
import org.koin.core.annotation.Singleton

@Singleton
class HomeRepositoryImpl(
    private val accountRepository: AccountRepository,
    private val metadataRepository: DeviceMetadataRepository,
    private val settingsRepository: SettingsRepository,
    private val homeDataLoader: HomeDataLoader,
    private val clientFactory: MiotClientFactory,
    @AppScope private val applicationScope: CoroutineScope,
) : HomeRepository {
    private val logger = Logger()
    private val mutex = Mutex()
    private var session: Session? = null

    private class Session(
        val sessionId: Long,
        val userId: String,
        val client: MiotHomeClient,
        val scope: CoroutineScope,
    ) {
        var revision = 0L
        var homes = emptyList<MiotHome>()
        var current: HomeData? = null
    }

    private class Request(val owner: Session, val revision: Long, val homes: List<MiotHome>)

    private val mutableHomes = MutableStateFlow<Resultat<List<MiotHome>>>(Resultat.loading())
    override val homes: ResultState<List<MiotHome>> = mutableHomes.asStateFlow()
    private val mutableCurrentHome = MutableStateFlow<Resultat<HomeData>>(Resultat.loading())
    override val currentHome: ResultState<HomeData> = mutableCurrentHome.asStateFlow()
    private val mutableUserInfo = MutableStateFlow(EMPTY_USER_INFO)
    override val userInfo = mutableUserInfo.asStateFlow()

    init {
        accountRepository.loginState.onEach(::onLoginStateChanged).launchIn(applicationScope)
    }

    override suspend fun selectHome(home: MiotHome): Result<Unit> = load(selected = home)

    override suspend fun refreshHomes() {
        load(refreshList = true)
    }

    override suspend fun refreshCurrentHome() {
        load()
    }

    override suspend fun runScene(scene: MiotScene, expected: SceneTarget?): Result<Unit> = runCatchingSuspend {
        val (client, home) = mutex.withLock {
            val active = checkNotNull(session?.takeIf { it.isCurrent() })
            val data = checkNotNull(currentHome.value.getOrNull())
            check(expected == null || data.sceneTarget() == expected) { "场景所属家庭或账号已变化" }
            check(scene in data.scenes) { "场景不属于当前家庭" }
            active.client to data.home
        }
        client.runScene(home, scene).getOrThrow()
    }

    private suspend fun onLoginStateChanged(state: LoginState) = mutex.withLock {
        if (state != accountRepository.loginState.value || state == LoginState.Loading) return@withLock
        val previous = session
        if (previous != null && previous.sessionId == state.sessionId) return@withLock
        previous?.scope?.cancel()
        session = null
        val user = accountRepository.currentUser?.takeUnless {
            state == LoginState.LoggedOut || state is LoginState.Failure
        }
        if (user == null || previous != null) {
            mutableHomes.value = Resultat.loading()
            mutableCurrentHome.value = Resultat.loading()
            mutableUserInfo.value = EMPTY_USER_INFO
            metadataRepository.clear()
            if (user == null || previous?.userId != user.userId) {
                settingsRepository.selectedHomeId = 0L
                settingsRepository.selectedOwnerId = 0L
            }
        }
        if (user == null || state != accountRepository.loginState.value) return@withLock

        val context = applicationScope.coroutineContext
        val scope = CoroutineScope(context + SupervisorJob(context[Job]))
        val active = Session(checkNotNull(state.sessionId), user.userId, clientFactory.createHomeClient(user), scope)
        session = active
        scope.launch {
            val info = runCatchingSuspend {
                clientFactory.createUserClient(user).getUserInfo().getOrThrow().result
            }.getOrNull() ?: return@launch
            mutex.withLock { if (active.isCurrent()) mutableUserInfo.value = info }
        }
        scope.launch { load(expected = active) }
        Unit
    }

    private fun Session.isCurrent() = session === this && accountRepository.loginState.value.sessionId == sessionId &&
        accountRepository.currentUser?.userId == userId

    private fun Request.checkCurrent() = check(owner.isCurrent() && owner.revision == revision) {
        "家庭请求已失效"
    }

    private suspend fun load(
        selected: MiotHome? = null,
        refreshList: Boolean = false,
        expected: Session? = null,
    ): Result<Unit> = runCatchingSuspend {
        val request = mutex.withLock {
            val current = checkNotNull(session?.takeIf { it.isCurrent() })
            check(expected == null || expected === current && current.revision == 0L)
            if (selected != null) check(selected in current.homes) { "家庭不属于当前账号" }
            if (selected == null) mutableCurrentHome.value = Resultat.loading()
            Request(current, ++current.revision, current.homes)
        }
        val active = request.owner
        val result = runCatchingSuspend {
            val homes = if (refreshList || request.homes.isEmpty()) {
                val response = active.client.getHomes().getOrThrow().result
                mutex.withLock {
                    request.checkCurrent()
                    active.homes = (response.homes + response.shareHomes.orEmpty()).distinctBy { it.id }
                    mutableHomes.value = Result.success(active.homes).toResultat()
                    active.homes
                }
            } else request.homes
            request.loadDevices(homes, selected)
        }
        mutex.withLock {
            request.checkCurrent()
            val loaded = result.getOrElse { error ->
                if (active.homes.isEmpty()) {
                    mutableHomes.value = Result.failure<List<MiotHome>>(error).toResultat()
                }
                val previous = active.current?.takeIf { selected != null }
                mutableCurrentHome.value = if (previous != null) Result.success(previous).toResultat()
                    else Result.failure<HomeData>(error).toResultat()
                throw error
            }
            val data = loaded.data
            settingsRepository.selectedHomeId = data.home.id.toLong()
            settingsRepository.selectedOwnerId = data.home.uid
            metadataRepository.updateRooms(loaded.roomByDevice)
            request.checkCurrent()
            active.current = data
            mutableCurrentHome.value = Result.success(data).toResultat()
            loadDetails(active, data)
        }
    }.onFailure { logger.warn("加载家庭失败：{}", it.javaClass.simpleName) }

    private suspend fun Request.loadDevices(homes: List<MiotHome>, selected: MiotHome?): HomeDataLoader.LoadedHome {
        val candidates = mutex.withLock {
            checkCurrent()
            val preferred = homes.firstOrNull { it.id == settingsRepository.selectedHomeId.toString() }
            when {
                selected != null -> listOf(selected)
                preferred == null -> homes
                owner.current != null -> listOf(preferred)
                else -> listOf(preferred) + (homes - preferred)
            }
        }
        // 只在首次加载失败时尝试其他家庭，下拉刷新不会改变已选家庭。
        var failure: Throwable? = null
        for (home in candidates) {
            mutex.withLock { checkCurrent() }
            val result = runCatchingSuspend { homeDataLoader.load(owner.client, home, owner.sessionId) }
            result.getOrNull()?.let { return it }
            failure = result.exceptionOrNull()
        }
        throw failure ?: IllegalStateException("没有可用家庭")
    }

    private fun loadDetails(active: Session, data: HomeData) {
        active.scope.launch {
            runCatchingSuspend { metadataRepository.ensureIcons(data.devices.map { it.model }) }
                .onFailure { logger.warn("加载图标失败：{}", it.javaClass.simpleName) }
        }
        active.scope.launch {
            val scenes = runCatchingSuspend { homeDataLoader.loadScenes(active.client, data.home) }
            mutex.withLock {
                if (active.isCurrent() && active.current === data) {
                    val updated = data.copy(
                        scenes = scenes.getOrNull().orEmpty(),
                        sceneLoadState = if (scenes.isSuccess) SceneLoadState.READY else SceneLoadState.ERROR,
                    )
                    active.current = updated
                    if (currentHome.value.getOrNull() != null) {
                        mutableCurrentHome.value = Result.success(updated).toResultat()
                    }
                }
            }
        }
    }

    private companion object {
        val EMPTY_USER_INFO = UserInfo(-1, "", "")
    }
}
