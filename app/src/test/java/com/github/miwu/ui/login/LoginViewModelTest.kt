package com.github.miwu.ui.login

import com.github.miwu.domain.model.LoginState
import com.github.miwu.domain.repository.AccountRepository
import com.github.miwu.domain.usecase.account.LoginUseCase
import com.github.miwu.ui.login.LoginViewModel.Failure
import com.github.miwu.ui.login.LoginViewModel.QrState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import miwu.miot.exception.MiotBusinessException
import miwu.miot.exception.MiotConnectionException
import miwu.miot.exception.MiotTimeoutException
import miwu.miot.model.MiotUser
import miwu.miot.model.login.LoginQrCode
import miwu.miot.provider.MiotLoginProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.coroutines.CoroutineContext

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val provider = FakeLoginProvider()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun returningToPageKeepsCodeAndSwitchingModeCancelsPoll() = runTest(dispatcher) {
        val vm = LoginViewModel(LoginUseCase(provider, UnusedAccount, dispatcher))
        runCurrent()
        assertEquals("scan", (vm.uiState.first().qr as QrState.Waiting).data)
        assertEquals("poll", provider.pollUrl)
        repeat(2) { assertTrue(vm.uiState.first().qr is QrState.Waiting) }
        assertEquals(1, provider.generated)
        vm.changeDisplayMode()
        advanceUntilIdle()
        assertEquals(1, provider.cancelled)
        assertNull(vm.event.value)
        assertEquals(false, vm.showQrCode.value)
    }

    @Test
    fun networkRetriesStopAndManualRetryEndsWithScanTimeout() = runTest(dispatcher) {
        provider.failure = MiotConnectionException("offline")
        val vm = LoginViewModel(LoginUseCase(provider, UnusedAccount, dispatcher))
        advanceUntilIdle()
        assertEquals(3, provider.generated)
        assertEquals(QrState.Failed(Failure.Network), vm.uiState.value.qr)

        provider.failure = null
        vm.requestQRCodeLogin()
        runCurrent()
        assertTrue(vm.uiState.value.qr is QrState.Waiting)
        advanceUntilIdle()
        assertEquals(4, provider.generated)
        assertEquals(QrState.Failed(Failure.Timeout), vm.uiState.value.qr)
    }

    @Test
    fun usesServerTimeoutForQrPolling() = runTest(dispatcher) {
        provider.timeoutSeconds = 2
        val vm = LoginViewModel(LoginUseCase(provider, UnusedAccount, dispatcher))
        runCurrent()
        assertEquals("scan", (vm.uiState.value.qr as QrState.Waiting).data)
        assertEquals("poll", provider.pollUrl)
        advanceTimeBy(1_999)
        runCurrent()
        assertTrue(vm.uiState.value.qr is QrState.Waiting)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(QrState.Failed(Failure.Timeout), vm.uiState.value.qr)
    }

    @Test
    fun transportTimeoutIsShownAsQrTimeout() = runTest(dispatcher) {
        provider.pollFailure = MiotTimeoutException("Login")
        val vm = LoginViewModel(LoginUseCase(provider, UnusedAccount, dispatcher))
        advanceUntilIdle()
        assertEquals(QrState.Failed(Failure.Timeout), vm.uiState.value.qr)
    }

    @Test
    fun businessFailureDoesNotRegenerateQrCode() = runTest(dispatcher) {
        provider.failure = MiotBusinessException(-42, "rejected")
        val vm = LoginViewModel(LoginUseCase(provider, UnusedAccount, dispatcher))
        advanceUntilIdle()
        assertEquals(1, provider.generated)
        assertEquals(QrState.Failed(Failure.Other), vm.uiState.value.qr)
    }

    private class FakeLoginProvider : MiotLoginProvider {
        var generated = 0
        var cancelled = 0
        var failure: Throwable? = null
        var pollFailure: Throwable? = null
        var timeoutSeconds: Int? = null
        var pollUrl: String? = null

        override suspend fun generateLoginQrCode(): Result<LoginQrCode> {
            generated++
            failure?.let { return Result.failure(it) }
            return Result.success(
                LoginQrCode(
                    code = 0,
                    loginUrl = "scan",
                    lp = "poll",
                    timeout = timeoutSeconds,
                )
            )
        }

        override suspend fun loginByQrCode(pollUrl: String): Result<MiotUser> {
            this.pollUrl = pollUrl
            pollFailure?.let { return Result.failure(it) }
            return try {
                awaitCancellation()
            } finally {
                cancelled++
            }
        }

        override suspend fun login(user: String, pwd: String) = error("未预期账号登录")
        override suspend fun refreshServiceToken(miotUser: MiotUser) = error("未预期刷新令牌")
        override suspend fun loginByQrCode(
            pollUrl: String,
            onSuccess: suspend CoroutineScope.(MiotUser) -> Unit,
            onTimeout: suspend CoroutineScope.() -> Unit,
            onFailure: suspend CoroutineScope.(Throwable?) -> Unit,
            context: CoroutineContext,
        ) = error("未预期回调登录")
    }

    private object UnusedAccount : AccountRepository {
        override val currentUser: MiotUser? = null
        override val loginState = MutableStateFlow<LoginState>(LoginState.LoggedOut)
        override suspend fun saveUser(user: MiotUser) = error("未预期保存账号")
        override suspend fun logout() = error("未预期退出登录")
    }
}
