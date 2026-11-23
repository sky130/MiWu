package com.github.miwu.data.account

import com.github.miwu.data.account.local.MiotUserDataStore
import com.github.miwu.data.account.local.serializer.MiotUserSerializer
import com.github.miwu.di.AppScope
import com.github.miwu.domain.gateway.MiotClientFactory
import com.github.miwu.domain.gateway.DeviceIdProvider
import com.github.miwu.domain.model.LoginState
import com.github.miwu.domain.repository.AccountRepository
import com.github.miwu.utils.Logger
import com.github.miwu.utils.throwIfCancelled
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.MissingFieldException
import miwu.miot.exception.MiotAuthException
import miwu.miot.exception.MiotBusinessException
import miwu.miot.model.MiotUser
import miwu.miot.provider.MiotLoginProvider
import org.koin.core.annotation.Named
import org.koin.core.annotation.Singleton

@Singleton
@OptIn(ExperimentalSerializationApi::class)
class AccountRepositoryImpl(
    private val loginProvider: MiotLoginProvider,
    private val dataStore: MiotUserDataStore,
    private val deviceIdProvider: DeviceIdProvider,
    private val clientFactory: MiotClientFactory,
    @AppScope applicationScope: CoroutineScope,
) : AccountRepository {
    private val logger = Logger()
    private val stateMutex = Mutex()

    /** Invalidates in-flight token checks when the account changes or is cleared. */
    @Volatile
    private var authGeneration = 0L

    @Volatile
    override var currentUser: MiotUser? = null
        private set(value) {
            field = value
        }

    private val mutableLoginState = MutableStateFlow<LoginState>(LoginState.Loading)
    override val loginState: StateFlow<LoginState> = mutableLoginState.asStateFlow()

    init {
        dataStore.data
            .onEach(::validateStoredUser)
            .catch { error ->
                if (error is CancellationException) throw error
                logger.error("observe user storage failure, {}", error.stackTraceToString())
                currentUser = null
                mutableLoginState.emit(LoginState.Failure(error.message ?: "unknown", error))
            }
            .launchIn(applicationScope)
    }

    override suspend fun saveUser(user: MiotUser): MiotUser = stateMutex.withLock {
        authGeneration += 1
        saveUserLocked(user)
    }

    override suspend fun logout() = stateMutex.withLock {
        authGeneration += 1
        loginProvider.clearSession()
        clientFactory.close()
        currentUser = null
        try {
            dataStore.updateData { MiotUserSerializer.defaultValue }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            logger.error("clear user storage failure, {}", error.stackTraceToString())
        }
        mutableLoginState.emit(LoginState.LoggedOut)
    }

    private suspend fun validateStoredUser(storedUser: MiotUser) {
        val generation = authGeneration
        mutableLoginState.emit(LoginState.Loading)
        val user = storedUser.copy(deviceId = deviceIdProvider.id)
        if (generation != authGeneration) return
        if (!user.hasCredentials()) {
            currentUser = null
            mutableLoginState.emit(LoginState.LoggedOut)
            return
        }

        currentUser = user
        val tokenCheck = clientFactory.createUserClient(user).use { client ->
            client.getIsServiceTokenValid()
                .throwIfCancelled()
        }
        if (generation != authGeneration) return
        tokenCheck.fold(
            onSuccess = { mutableLoginState.emit(LoginState.Success) },
            onFailure = { error ->
                if (error is MiotBusinessException) {
                    refreshToken(user, generation)
                } else {
                    mutableLoginState.emit(error.toLoginState())
                }
            },
        )
    }

    private suspend fun refreshToken(user: MiotUser, generation: Long) {
        loginProvider.refreshServiceToken(user)
            .onSuccess { refreshedUser ->
                stateMutex.withLock {
                    if (generation == authGeneration) saveUserLocked(refreshedUser)
                }
            }
            .onFailure { error ->
                if (error is CancellationException) throw error
                if (generation != authGeneration) return@onFailure
                logger.error("refresh user token failure, {}", error.stackTraceToString())
                mutableLoginState.emit(error.toLoginState())
            }
    }

    private suspend fun saveUserLocked(user: MiotUser): MiotUser {
        val storedUser = user.copy(deviceId = deviceIdProvider.id)
        dataStore.updateData { storedUser }
        currentUser = storedUser
        mutableLoginState.emit(LoginState.Success)
        return storedUser
    }

    private fun Throwable.toLoginState(): LoginState =
        if (this is MiotAuthException || this is MiotBusinessException || this is MissingFieldException) {
            LoginState.Failure(message ?: "unknown", this)
        } else {
            LoginState.NetworkError(message ?: "unknown")
        }

    private fun MiotUser.hasCredentials(): Boolean =
        userId.isNotEmpty() && cUserId.isNotEmpty() && passToken.isNotEmpty()
}
