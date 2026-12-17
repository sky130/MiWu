package com.github.miwu.data.account

import com.github.miwu.data.account.local.MiotUserDataStore
import com.github.miwu.data.account.local.serializer.MiotUserSerializer
import com.github.miwu.domain.gateway.DeviceIdProvider
import com.github.miwu.domain.gateway.MiotClientFactory
import com.github.miwu.domain.model.LoginState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import miwu.miot.client.MiotUserClient
import miwu.miot.exception.MiotAuthException
import miwu.miot.exception.MiotBusinessException
import miwu.miot.model.MiotUser
import miwu.miot.provider.MiotLoginProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import kotlin.coroutines.CoroutineContext

@OptIn(ExperimentalCoroutinesApi::class)
class AccountRepositoryTest {
    private val user = MiotUser("1", "c", 0, "s", "", "pass", "old", "id")
    private val store = Store(user)
    private val login = Login()
    private val clients = Clients()

    @Test
    fun failedLogoutPreservesSessionUntilRetrySucceeds() = runTest {
        val repository = repository()
        runCurrent()
        store.writable = false
        assertTrue(repository.logout().isFailure)
        assertTrue(repository.loginState.value is LoginState.Success)
        assertEquals(user, repository.currentUser)
        assertEquals(user, store.data.value)
        assertEquals(0, clients.closed)
        assertEquals(0, login.cleared)

        store.writable = true
        repository.logout().getOrThrow()
        assertEquals(LoginState.LoggedOut, repository.loginState.value)
        assertNull(repository.currentUser)
        assertEquals(MiotUserSerializer.defaultValue, store.data.value)
        assertEquals(1, clients.closed)
        assertEquals(1, login.cleared)
    }

    @Test
    fun cleanupFailureDoesNotTurnCommittedLogoutIntoFailure() = runTest {
        val repository = repository()
        runCurrent()
        login.clear = { throw IOException("cookie cleanup failed") }

        repository.logout().getOrThrow()

        assertEquals(LoginState.LoggedOut, repository.loginState.value)
        assertNull(repository.currentUser)
        assertEquals(MiotUserSerializer.defaultValue, store.data.value)
        assertEquals(1, clients.closed)
        assertEquals(1, login.cleared)
    }

    @Test
    fun blockedSessionCleanupIsBoundedAfterLogout() = runTest {
        val repository = repository()
        runCurrent()
        login.clear = { awaitCancellation() }

        repository.logout().getOrThrow()

        assertEquals(LoginState.LoggedOut, repository.loginState.value)
        assertNull(repository.currentUser)
        assertEquals(MiotUserSerializer.defaultValue, store.data.value)
        assertEquals(1, login.cleared)
    }

    @Test
    fun logoutCompletesEvenWhenCallerIsCancelled() = runTest {
        val repository = repository()
        runCurrent()
        val gate = CompletableDeferred<Unit>()
        store.updateGate = gate

        val job = launch { repository.logout() }
        runCurrent()
        job.cancel()
        gate.complete(Unit)
        job.join()

        assertEquals(LoginState.LoggedOut, repository.loginState.value)
        assertNull(repository.currentUser)
        assertEquals(MiotUserSerializer.defaultValue, store.data.value)
        assertEquals(1, clients.closed)
        assertEquals(1, login.cleared)
    }

    @Test
    fun repeatedLogoutIsIdempotent() = runTest {
        val repository = repository()
        runCurrent()

        repository.logout().getOrThrow()
        repository.logout().getOrThrow()

        assertEquals(LoginState.LoggedOut, repository.loginState.value)
        assertEquals(1, clients.closed)
        assertEquals(1, login.cleared)
    }

    @Test
    fun refreshKeepsTheSessionAndSigningInAgainReplacesIt() = runTest {
        val repository = repository()
        runCurrent()
        val initial = repository.loginState.value as LoginState.Success
        clients.refresh(user).getOrThrow()
        assertEquals(initial, repository.loginState.value)
        repository.saveUser(user.copy(userId = "2"))
        val next = repository.loginState.value as LoginState.Success
        assertTrue(next.sessionId != initial.sessionId)
    }

    @Test
    fun businessFailureDoesNotRefreshOrDiscardCredentials() = runTest {
        clients.check = Result.failure(MiotBusinessException(123, "业务错误"))
        val repository = repository()
        runCurrent()
        assertEquals(0, login.refreshed)
        assertEquals(user, repository.currentUser)
        assertEquals(user, store.data.value)
    }

    @Test
    fun lateRefreshCannotRestoreLoggedOutAccount() = runTest {
        clients.check = Result.failure(MiotAuthException.tokenExpired())
        val result = CompletableDeferred<Result<MiotUser>>()
        login.refresh = { result.await() }
        val repository = repository()
        runCurrent()
        assertEquals(1, login.refreshed)
        repository.logout().getOrThrow()
        result.complete(Result.success(user.copy(serviceToken = "new")))
        runCurrent()
        assertNull(repository.currentUser)
        assertEquals(MiotUserSerializer.defaultValue, store.data.value)
        assertEquals(LoginState.LoggedOut, repository.loginState.value)
    }

    @Test
    fun invalidTokenRefreshesOnceAndRejectsPreviousAccountAfterReplacement() = runTest {
        clients.check = Result.success(false)
        val repository = repository()
        runCurrent()
        assertEquals(1, login.refreshed)
        val refreshed = user.copy(serviceToken = "new")
        assertEquals(refreshed, store.data.value)
        assertEquals(refreshed, repository.currentUser)
        val previous = clients.refresh
        val replacement = user.copy(userId = "2")
        repository.saveUser(replacement)
        assertTrue(previous(refreshed).isFailure)
        assertEquals(1, login.refreshed)
        assertEquals(replacement, store.data.value)
        assertEquals(replacement, repository.currentUser)
    }

    private fun TestScope.repository() = AccountRepositoryImpl(
        login, store, object : DeviceIdProvider { override val id = "id" }, clients, backgroundScope,
    )

    private class Store(initial: MiotUser) : MiotUserDataStore {
        var writable = true
        var updateGate: CompletableDeferred<Unit>? = null
        override val data = MutableStateFlow(initial)

        override suspend fun updateData(transform: suspend (MiotUser) -> MiotUser): MiotUser {
            updateGate?.await()
            if (!writable) throw IOException("写入失败")
            return transform(data.value).also { data.value = it }
        }
    }

    private class Clients : MiotClientFactory {
        var closed = 0
        var check = Result.success(true)
        lateinit var refresh: suspend (MiotUser) -> Result<MiotUser>

        override fun openSession(user: MiotUser, refresh: suspend (MiotUser) -> Result<MiotUser>) {
            this.refresh = refresh
        }

        override fun createUserClient(user: MiotUser) = object : MiotUserClient {
            override suspend fun getIsServiceTokenValid() = check
            override suspend fun getUserInfo() = error("未预期读取用户信息")
        }

        override fun createHomeClient(user: MiotUser) = error("未预期读取家庭")
        override fun createDeviceClient(user: MiotUser) = error("未预期读取设备")
        override fun close() {
            closed++
        }
    }

    private class Login : MiotLoginProvider {
        var cleared = 0
        var refreshed = 0
        var clear: suspend () -> Unit = {}
        var refresh: suspend (MiotUser) -> Result<MiotUser> = { Result.success(it.copy(serviceToken = "new")) }

        override suspend fun clearSession() {
            cleared++
            clear()
        }

        override suspend fun refreshServiceToken(miotUser: MiotUser): Result<MiotUser> {
            refreshed++
            return refresh(miotUser)
        }

        override suspend fun generateLoginQrCode() = error("未预期生成二维码")
        override suspend fun login(user: String, pwd: String) = error("未预期登录")
        override suspend fun loginByQrCode(pollUrl: String) = error("未预期扫码登录")
        override suspend fun loginByQrCode(
            pollUrl: String,
            onSuccess: suspend CoroutineScope.(MiotUser) -> Unit,
            onTimeout: suspend CoroutineScope.() -> Unit,
            onFailure: suspend CoroutineScope.(Throwable?) -> Unit,
            context: CoroutineContext,
        ) = error("未预期回调登录")
    }
}
