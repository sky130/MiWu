package com.github.miwu.domain.usecase.account

import miwu.dispatchers.IoDispatcher
import com.github.miwu.domain.repository.AccountRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
            QrCodeData(qrCode.data, qrCode.loginUrl)
        }
    }

    suspend fun loginByQrCode(loginUrl: String): Result<MiotUser> = withContext(ioDispatcher) {
        // 只限制本次扫码等待，收到凭证后允许正常完成本地保存。
        val result = withTimeoutOrNull(QR_WAIT_MILLIS) {
            loginProvider.loginByQrCode(loginUrl).rethrowCancellation()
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

    class QrCodeData(
        val data: String,
        val loginUrl: String,
    )

    private companion object {
        const val QR_WAIT_MILLIS = 5 * 60 * 1_000L
    }
}
