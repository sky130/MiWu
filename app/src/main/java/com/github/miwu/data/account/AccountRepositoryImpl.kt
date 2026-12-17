package com.github.miwu.data.account

import com.github.miwu.data.account.local.MiotUserDataStore
import com.github.miwu.data.account.local.serializer.MiotUserSerializer
import com.github.miwu.di.AppScope
import com.github.miwu.domain.gateway.DeviceIdProvider
import com.github.miwu.domain.gateway.MiotClientFactory
import com.github.miwu.domain.model.LoginState
import com.github.miwu.domain.repository.AccountRepository
import com.github.miwu.utils.Logger
import com.github.miwu.utils.runCatchingSuspend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import miwu.miot.exception.MiotAuthException
import miwu.miot.model.MiotUser
import miwu.miot.provider.MiotLoginProvider
import org.koin.core.annotation.Singleton

@Singleton
class AccountRepositoryImpl(
    private val loginProvider: MiotLoginProvider,
    private val dataStore: MiotUserDataStore,
    private val deviceIdProvider: DeviceIdProvider,
    private val clientFactory: MiotClientFactory,
    @AppScope applicationScope: CoroutineScope,
) : AccountRepository {
    private val logger = Logger()
    private val stateMutex = Mutex()
    private var authGeneration = 0L

    @Volatile
    override var currentUser: MiotUser? = null
        private set

    private val mutableLoginState = MutableStateFlow<LoginState>(LoginState.Loading)
    override val loginState = mutableLoginState.asStateFlow()

    init {
        // 只有本仓库写入账号，避免保存或刷新凭证后再次触发启动校验。
        applicationScope.launch { restoreUser() }
    }

    override suspend fun saveUser(user: MiotUser): MiotUser = stateMutex.withLock {
        val stored = user.copy(deviceId = deviceIdProvider.id)
        dataStore.updateData { stored }
        openSession(stored, ++authGeneration)
        currentUser = stored
        mutableLoginState.value = LoginState.Success(authGeneration)
        stored
    }

    override suspend fun logout(): Result<Unit> = withContext(NonCancellable) {
        stateMutex.withLock {
            if (mutableLoginState.value == LoginState.LoggedOut) {
                return@withLock Result.success(Unit)
            }

            val writeResult = runCatchingSuspend {
                dataStore.updateData { MiotUserSerializer.defaultValue }
            }
            writeResult.exceptionOrNull()?.let { error ->
                return@withLock Result.failure(error)
            }

            invalidateSession()
            mutableLoginState.value = LoginState.LoggedOut

            // 本地凭证已经落盘清空，传输层清理失败不应再反向报告退出失败。
            val cleanupResult = runCatchingSuspend {
                withTimeoutOrNull(LOGOUT_CLEANUP_TIMEOUT_MILLIS) {
                    loginProvider.clearSession()
                } ?: error("Logout session cleanup timed out")
            }
            cleanupResult.onFailure {
                logger.warn("Logout session cleanup failed: {}", it.javaClass.simpleName)
            }
            Result.success(Unit)
        }
    }

    private suspend fun restoreUser() {
        val stored = runCatchingSuspend { dataStore.data.first().copy(deviceId = deviceIdProvider.id) }
        val user = stateMutex.withLock {
            if (authGeneration != 0L) return
            val user = stored.getOrElse {
                mutableLoginState.value = LoginState.Failure(it.message.orEmpty(), it)
                return
            }
            if (user.userId.isBlank() || user.cUserId.isBlank() || user.passToken.isBlank()) {
                mutableLoginState.value = LoginState.LoggedOut
                return
            }
            openSession(user, authGeneration)
            user
        }
        val check = runCatchingSuspend {
            if (user.serviceToken.isBlank() || user.ssecurity.isBlank()) return@runCatchingSuspend false
            clientFactory.createUserClient(user).getIsServiceTokenValid().getOrThrow()
        }
        if (check.exceptionOrNull() is MiotAuthException || check.getOrNull() == false) {
            refreshUser(user, 0L, restoring = true)
            return
        }
        stateMutex.withLock {
            if (authGeneration != 0L) return
            currentUser = user
            mutableLoginState.value = check.exceptionOrNull()?.let { LoginState.NetworkError(it.message.orEmpty(), authGeneration) }
                ?: LoginState.Success(authGeneration)
        }
    }

    private fun openSession(user: MiotUser, generation: Long) {
        clientFactory.openSession(user) { refreshUser(it, generation) }
    }

    private suspend fun refreshUser(
        user: MiotUser,
        generation: Long,
        restoring: Boolean = false,
    ): Result<MiotUser> = runCatchingSuspend {
        stateMutex.withLock { check(generation == authGeneration) }
        val result = runCatchingSuspend { loginProvider.refreshServiceToken(user).getOrThrow() }
        stateMutex.withLock {
            check(generation == authGeneration)
            val refreshed = result.getOrThrow()
            check(refreshed.userId == user.userId)
            dataStore.updateData { refreshed }
            if (restoring) openSession(refreshed, generation)
            currentUser = refreshed
            mutableLoginState.value = LoginState.Success(authGeneration)
            refreshed
        }
    }.onFailure { error ->
        stateMutex.withLock {
            if (generation != authGeneration) return@withLock
            if (error is MiotAuthException) {
                invalidateSession()
                mutableLoginState.value = LoginState.Failure(error.message.orEmpty(), error)
            } else if (restoring) {
                currentUser = user
                mutableLoginState.value = LoginState.NetworkError(error.message.orEmpty(), authGeneration)
            }
        }
    }

    private fun invalidateSession() {
        authGeneration++
        currentUser = null
        clientFactory.close()
    }

    private companion object {
        const val LOGOUT_CLEANUP_TIMEOUT_MILLIS = 2_000L
    }
}
