package com.github.miwu.domain.usecase.account

import com.github.miwu.domain.repository.AccountRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import miwu.dispatchers.IoDispatcher
import miwu.miot.common.QR_LOGIN_WAIT_TIMEOUT_MILLIS
import miwu.miot.exception.MiotBusinessException
import miwu.miot.exception.MiotConnectionException
import miwu.miot.exception.MiotTimeoutException
import miwu.miot.model.MiotUser
import miwu.miot.provider.MiotLoginProvider
import org.koin.core.annotation.Factory

@Factory
class LoginUseCase(
    private val loginProvider: MiotLoginProvider,
    private val accountRepository: AccountRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun loginByPassword(user: String, password: String): Result<MiotUser> =
        withContext(ioDispatcher) {
            loginProvider.login(user, password).rethrowCancellation().saveAuthenticatedUser()
        }

    suspend fun generateQrCode(): Result<QrCodeData> = withContext(ioDispatcher) {
        var result = loginProvider.generateLoginQrCode().rethrowCancellation()
        for (backoff in listOf(500L, 1_000L)) {
            val error = result.exceptionOrNull()
            if (error !is MiotConnectionException && error !is MiotTimeoutException) break
            delay(backoff)
            result = loginProvider.generateLoginQrCode().rethrowCancellation()
        }
        result.mapCatching { response ->
            val qrCode = response.toQrCode() ?: throw MiotBusinessException(
                response.code,
                "Generate login QR code failed: " +
                    (response.description.ifBlank { response.desc.ifBlank { "invalid response" } }),
            )
            QrCodeData(
                content = qrCode.content,
                pollUrl = qrCode.pollUrl,
                waitTimeoutMillis = qrCode.timeoutSeconds?.times(1_000L)
                    ?: QR_LOGIN_WAIT_TIMEOUT_MILLIS,
            )
        }
    }

    suspend fun loginByQrCode(
        pollUrl: String,
        waitTimeoutMillis: Long = QR_LOGIN_WAIT_TIMEOUT_MILLIS,
    ): Result<MiotUser> = withContext(ioDispatcher) {
        // 只限制本次扫码等待，收到凭证后允许正常完成本地保存。
        val result = withTimeoutOrNull(waitTimeoutMillis) {
            loginProvider.loginByQrCode(pollUrl).rethrowCancellation()
        } ?: return@withContext Result.failure(QrWaitTimeout())
        result.saveAuthenticatedUser()
    }

    private suspend fun Result<MiotUser>.saveAuthenticatedUser(): Result<MiotUser> {
        val user = getOrElse { return Result.failure(it) }
        currentCoroutineContext().ensureActive()
        return try {
            Result.success(accountRepository.saveUser(user))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            Result.failure(error)
        }
    }

    private fun <T> Result<T>.rethrowCancellation(): Result<T> =
        onFailure { if (it is CancellationException) throw it }

    class QrWaitTimeout : Exception()

    data class QrCodeData(
        val content: String,
        val pollUrl: String,
        val waitTimeoutMillis: Long,
    )
}
