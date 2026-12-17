package com.github.miwu.data.account

import com.github.miwu.data.account.local.MiotUserDataStore
import com.github.miwu.data.account.local.serializer.MiotUserSerializer
import com.github.miwu.di.AppScope
import com.github.miwu.domain.gateway.DeviceIdProvider
import com.github.miwu.domain.gateway.MiotClientFactory
import com.github.miwu.domain.model.LoginState
import com.github.miwu.domain.repository.AccountRepository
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
        saveUserLocked(user)
    }

    override suspend fun logout(): Result<Unit> = stateMutex.withLock {
        runCatchingSuspend {
            dataStore.updateData { MiotUserSerializer.defaultValue }
            authGeneration++
            currentUser = null
            clientFactory.close()
            withContext(NonCancellable) {
                try {
                    loginProvider.clearSession()
                } finally {
                    mutableLoginState.value = LoginState.LoggedOut
                }
            }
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
            user
        }
        val check = runCatchingSuspend {
            if (user.serviceToken.isBlank() || user.ssecurity.isBlank()) return@runCatchingSuspend false
            val client = stateMutex.withLock {
                if (authGeneration == 0L) clientFactory.createUserClient(user) else null
            }
            client?.getIsServiceTokenValid()?.getOrThrow() ?: false
        }
        val refresh = stateMutex.withLock {
            if (authGeneration != 0L) return
            val error = check.exceptionOrNull()
            when {
                error is MiotAuthException || check.getOrNull() == false -> true
                else -> {
                    currentUser = user
                    mutableLoginState.value = if (error == null) LoginState.Success
                    else LoginState.NetworkError(error.message.orEmpty())
                    false
                }
            }
        }
        if (!refresh) return
        val result = runCatchingSuspend { loginProvider.refreshServiceToken(user).getOrThrow() }
        stateMutex.withLock {
            if (authGeneration != 0L) return
            runCatchingSuspend { saveUserLocked(result.getOrThrow()) }.onFailure { error ->
                if (error is MiotAuthException) {
                    clientFactory.close()
                    mutableLoginState.value = LoginState.Failure(error.message.orEmpty(), error)
                } else {
                    currentUser = user
                    mutableLoginState.value = LoginState.NetworkError(error.message.orEmpty())
                }
            }
        }
    }

    private suspend fun saveUserLocked(user: MiotUser): MiotUser {
        val storedUser = user.copy(deviceId = deviceIdProvider.id)
        dataStore.updateData { storedUser }
        authGeneration++
        if (currentUser != storedUser) clientFactory.close()
        currentUser = storedUser
        mutableLoginState.value = LoginState.Success
        return storedUser
    }
}
