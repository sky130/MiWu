package com.github.miwu.domain.usecase.account

import miwu.dispatchers.IoDispatcher
import com.github.miwu.domain.repository.AccountRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import miwu.miot.exception.MiotBusinessException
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
        loginProvider.generateLoginQrCode().rethrowCancellation().mapCatching { response ->
            val qrCode = response.toQrCode() ?: throw MiotBusinessException(
                response.code,
                "Generate login QR code failed: " +
                    (response.description.ifBlank { response.desc.ifBlank { "invalid response" } }),
            )
            QrCodeData(qrCode.data, qrCode.loginUrl)
        }
    }

    suspend fun loginByQrCode(loginUrl: String): Result<MiotUser> = withContext(ioDispatcher) {
        loginProvider.loginByQrCode(loginUrl).rethrowCancellation().saveAuthenticatedUser()
    }

    private suspend fun Result<MiotUser>.saveAuthenticatedUser(): Result<MiotUser> {
        val user = getOrElse { return Result.failure(it) }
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

    data class QrCodeData(
        val data: String,
        val loginUrl: String,
    )
}
