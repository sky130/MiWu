package com.github.miwu.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.miwu.domain.usecase.account.LoginUseCase
import com.github.miwu.utils.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import miwu.miot.exception.MiotNetworkException
import miwu.miot.exception.MiotTimeoutException
import org.koin.core.annotation.KoinViewModel

@KoinViewModel
class LoginViewModel(
    private val loginUseCase: LoginUseCase,
) : ViewModel() {
    private val logger = Logger()
    private val mutableUiState = MutableStateFlow(LoginUiState())
    private val mutableEvent = MutableStateFlow<Event?>(null)
    private val mutableUser = MutableStateFlow("")
    private val mutablePassword = MutableStateFlow("")
    private val mutableShowQrCode = MutableStateFlow(true)
    private var loginJob: Job? = null

    val user = mutableUser.asStateFlow()
    val password = mutablePassword.asStateFlow()
    val uiState = mutableUiState.asStateFlow()
    val event = mutableEvent.asStateFlow()
    val showQrCode = mutableShowQrCode.asStateFlow()

    init {
        requestQRCodeLogin()
    }

    fun onUserChanged(value: CharSequence?) {
        mutableUser.value = value?.toString().orEmpty()
    }

    fun onPasswordChanged(value: CharSequence?) {
        mutablePassword.value = value?.toString().orEmpty()
    }

    fun changeDisplayMode() {
        loginJob?.cancel()
        mutableEvent.value = null
        mutableUiState.value = LoginUiState()
        mutableShowQrCode.value = !showQrCode.value
        if (showQrCode.value) requestQRCodeLogin()
    }

    fun requestClassicLogin() {
        if (showQrCode.value || uiState.value.isLoading) return
        startLogin(qr = false)
    }

    fun requestQRCodeLogin() {
        if (!showQrCode.value) return
        startLogin(qr = true)
    }

    private fun startLogin(qr: Boolean) {
        loginJob?.cancel()
        mutableEvent.value = null
        mutableUiState.value = LoginUiState(isLoading = !qr)
        loginJob = viewModelScope.launch {
            try {
                if (qr) {
                    val code = loginUseCase.generateQrCode().getOrThrow()
                    mutableUiState.value = LoginUiState(qr = QrState.Waiting(code.content))
                    loginUseCase.loginByQrCode(
                        pollUrl = code.pollUrl,
                        waitTimeoutMillis = code.waitTimeoutMillis,
                    ).getOrThrow()
                } else {
                    loginUseCase.loginByPassword(user.value, password.value).getOrThrow()
                }
                ensureActive()
                mutableUiState.value = LoginUiState()
                mutableEvent.value = Event.LoginSuccess
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()
                logger.warn("Login failed: {}", e.javaClass.simpleName)
                val reason = when (e) {
                    is LoginUseCase.QrWaitTimeout -> Failure.Timeout
                    is MiotTimeoutException -> if (qr) Failure.Timeout else Failure.Network
                    is MiotNetworkException -> Failure.Network
                    else -> Failure.Other
                }
                if (qr) mutableUiState.value = LoginUiState(qr = QrState.Failed(reason))
                else {
                    mutableUiState.value = LoginUiState()
                    mutableEvent.value = Event.LoginFailure(reason)
                }
            }
        }
    }

    fun consumeEvent(event: Event) {
        mutableEvent.compareAndSet(event, null)
    }

    data class LoginUiState(
        val isLoading: Boolean = false,
        val qr: QrState = QrState.Generating,
    )

    sealed interface QrState {
        data object Generating : QrState
        class Waiting(val data: String) : QrState
        data class Failed(val reason: Failure) : QrState
    }

    enum class Failure { Timeout, Network, Other }

    sealed interface Event {
        data object LoginSuccess : Event
        data class LoginFailure(val reason: Failure) : Event
    }
}
