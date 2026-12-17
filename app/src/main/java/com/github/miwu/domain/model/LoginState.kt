package com.github.miwu.domain.model

sealed interface LoginState {
    val sessionId: Long? get() = null

    data object Loading : LoginState
    data object LoggedOut : LoginState
    data class Success(override val sessionId: Long) : LoginState
    data class NetworkError(val message: String, override val sessionId: Long) : LoginState
    data class Failure(val message: String, val cause: Throwable? = null) : LoginState
}
