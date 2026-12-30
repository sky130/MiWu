package miwu.support.manager

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerializationException
import miwu.miot.client.MiotDeviceClient
import miwu.miot.exception.MiotAuthException
import miwu.miot.exception.MiotBusinessException
import miwu.miot.exception.MiotDeviceException
import miwu.miot.exception.MiotRequestException
import miwu.miot.model.miot.MiotDevice
import miwu.support.manager.MiotDeviceManager.CommandFailure.Reason
import miwu.support.mock.base.BaseMockMiotDeviceClient

internal sealed interface WriteResult {
    data object Accepted : WriteResult
    data class Rejected(val cause: Throwable) : WriteResult
    data class Unknown(val cause: Throwable) : WriteResult
}

/** 请求只执行一次。收到受理回执和读到设备的新状态是两件事。 */
internal class DeviceRequests(
    private val client: MiotDeviceClient,
    private val device: MiotDevice,
    private val workDispatcher: CoroutineDispatcher,
) {
    suspend fun read(keys: Set<PropertyKey>) = request {
        withTimeout(3_000) {
            client.get(device, keys.toTypedArray()).getOrThrow().result.associateBy { it.siid to it.piid }
        }
    }

    suspend fun write(key: PropertyKey, value: Any): WriteResult {
        val result = request {
            withTimeout(5_000) { client.set(device, arrayOf(key to value)).getOrThrow() }
        }
        val error = result.exceptionOrNull() ?: return WriteResult.Accepted
        return when (failureReason(error)) {
            Reason.Rejected -> WriteResult.Rejected(error)
            Reason.Unconfirmed -> WriteResult.Unknown(error)
        }
    }

    suspend fun action(siid: Int, aiid: Int, input: Array<out Any>) = request {
        client.action(device, siid, aiid, *input).getOrThrow()
    }

    fun failureReason(error: Throwable): Reason {
        // 只认明确的拒绝。业务码 0 但缺少 result 时，设备可能已经执行。
        for (cause in generateSequence(error) { it.cause }) {
            when (cause) {
                is MiotBusinessException -> if (cause.code != 0) return Reason.Rejected
                is MiotAuthException, is MiotRequestException, is MiotDeviceException -> return Reason.Rejected
            }
        }
        // Mock 通过 require 和 check 拒绝非法输入。
        if (client is BaseMockMiotDeviceClient && error !is CancellationException && error !is SerializationException) {
            if (error is IllegalArgumentException || error is IllegalStateException) return Reason.Rejected
        }
        return Reason.Unconfirmed
    }

    private suspend fun <T> request(block: suspend () -> T): Result<T> = withContext(workDispatcher) {
        try {
            Result.success(block())
        } catch (error: Exception) {
            // 页面退出和主动废弃的请求继续传播取消，单次网络超时则交给调用方处理。
            currentCoroutineContext().ensureActive()
            Result.failure(error)
        }
    }
}
