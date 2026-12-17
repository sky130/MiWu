package miwu.support.manager

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import miwu.miot.client.MiotDeviceClient
import miwu.miot.model.miot.MiotDevice
import miwu.support.MiwuWidget
import miwu.support.manager.MiotDeviceManager.CommandFailure

internal class CommandExecutor(
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val client: MiotDeviceClient,
    private val device: MiotDevice,
    private val widgets: List<MiwuWidget<*>>,
    private val store: PropertyStore,
    private val poller: PropertyPoller,
    private val isCurrent: () -> Boolean,
    private val onFailure: (CommandFailure) -> Unit,
) {
    fun update(siid: Int, piid: Int, transform: (Any?) -> Any?) {
        val key = siid to piid
        fun publish(value: Any) = widgets.forEach { it.dispatchProperty(siid, piid, value) }
        val job = try {
            store.enqueue(key, transform) { write, previous ->
                scope.launch(start = CoroutineStart.LAZY) {
                    withContext(dispatcher) {
                        if (isCurrent()) store.preview(write)?.let(::publish)
                    }
                    previous?.join()
                    ensureActive()
                    val result = deviceRequest {
                        client.set(device, arrayOf(key to write.value)).getOrThrow()
                    }
                    withContext(dispatcher) {
                        if (!isCurrent()) return@withContext
                        store.complete(write, result.isSuccess)?.let(::publish)
                        result.exceptionOrNull()?.let { onFailure(CommandFailure.Write(siid, piid, it)) }
                        poller.refresh()
                    }
                    if (result.isSuccess) scope.launch {
                        delay(CONFIRM_TIMEOUT)
                        if (store.expire(write)) poller.refresh()
                    }
                }
            }
        } catch (error: IllegalArgumentException) {
            onFailure(CommandFailure.Write(siid, piid, error))
            return
        }
        job?.start()
    }

    fun action(siid: Int, aiid: Int, input: Array<out Any>) {
        scope.launch {
            val result = deviceRequest { client.action(device, siid, aiid, *input).getOrThrow() }
            withContext(dispatcher) {
                if (!isCurrent()) return@withContext
                result.onSuccess { output ->
                    widgets.forEach { it.dispatchAction(siid, aiid, output) }
                    poller.refresh()
                }.onFailure { onFailure(CommandFailure.Action(siid, aiid, it)) }
            }
        }
    }

    private companion object {
        const val CONFIRM_TIMEOUT = 3_000L
    }
}

internal suspend inline fun <T> deviceRequest(crossinline block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (error: Exception) {
    // 单个请求超时时仍需回滚并继续轮询，设备批次取消则直接退出。
    currentCoroutineContext().ensureActive()
    Result.failure(error)
}
