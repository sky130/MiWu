package miwu.support.manager

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import miwu.icon.Icons
import miwu.miot.client.MiotDeviceClient
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.spec.SpecAtt
import miwu.miot.provider.MiotSpecAttrProvider
import miwu.support.MiwuWidget
import miwu.support.api.Cache
import miwu.support.layout.MiwuWidgetLayout
import miwu.support.mock.DefaultMockMiotDeviceClient
import miwu.support.mock.MockMiotDeviceClient
import miwu.support.mock.MockMiotDeviceClientBuilder
import miwu.support.translate.TranslateHelper
import miwu.support.urn.Urn

typealias MiwuWidgetClass = Class<out MiwuWidget<*>>

class MiotDeviceManagerImpl internal constructor(
    private val miot: MiotDeviceClient?,
    specAttrProvider: MiotSpecAttrProvider,
    private val device: MiotDevice,
    private val icons: Icons,
    cache: Cache,
    private val translateHelper: TranslateHelper,
    uiDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val callback: Callback? = null,
    private val mockMiotDeviceClient: MockMiotDeviceClientBuilder = ::DefaultMockMiotDeviceClient,
    private val deviceUrn: Urn = Urn.parseFrom(requireNotNull(device.specType)),
) : MiotDeviceManager() {

    // 在主线程点击时立即预览，非 Android 调用方也按顺序处理读写结果。
    private val uiDispatcher = (uiDispatcher as? MainCoroutineDispatcher)?.immediate
        ?: uiDispatcher.limitedParallelism(1)

    private inner class Batch(val generation: Long) {
        val job = SupervisorJob()
        val scope = CoroutineScope(job + workDispatcher)
        val polling = MutableStateFlow(true)
        var session: Session? = null
    }

    private val lifecycleLock = Any()
    private var activeBatch: Batch? = null
    private var generation = 0L
    private val specLoader = SpecLoader(device, specAttrProvider, cache)
    private val emptyLayout = MiwuWidgetLayout()
    private val session get() = synchronized(lifecycleLock) { activeBatch?.session }

    private val mutableState = MutableStateFlow<State>(State.Idle)
    private val mutableConnection = MutableStateFlow<Connection>(Connection.Idle)
    private val mutableFailures = MutableSharedFlow<CommandFailure>(extraBufferCapacity = 16)

    override val state = mutableState.asStateFlow()
    override val connection = mutableConnection.asStateFlow()
    override val failures = mutableFailures.asSharedFlow()
    override val layout get() = (state.value as? State.Ready)?.layout ?: emptyLayout

    override fun init() {
        val batch = synchronized(lifecycleLock) {
            if (activeBatch != null) return
            Batch(++generation).also {
                activeBatch = it
                mutableState.value = State.Loading(it.generation)
            }
        }
        batch.scope.launch { runBatch(batch) }
    }

    override fun pause() = setPolling(false)

    override fun resume() = setPolling(true)

    override fun stop() {
        val batch = synchronized(lifecycleLock) {
            activeBatch.also { reset(State.Idle) }
        }
        batch?.job?.cancel()
    }

    override fun updateValue(siid: Int, piid: Int, value: Any) {
        session?.properties?.update(siid to piid) { value }
    }

    internal override fun updateRelative(
        siid: Int,
        piid: Int,
        current: Any,
        transform: (Any) -> Any?,
    ) {
        session?.properties?.update(siid to piid) { pending -> transform(pending ?: current) }
    }

    override fun doAction(siid: Int, aiid: Int, vararg input: Any) {
        session?.action(siid, aiid, input)
    }

    private suspend fun runBatch(batch: Batch) {
        var session: Session? = null
        try {
            session = Session(batch, specLoader.load())
            session.run()
        } catch (error: CancellationException) {
            finish(batch, State.Idle)
            throw error
        } catch (error: Exception) {
            finish(batch, State.Failed(batch.generation, error))
        } finally {
            batch.job.cancel()
            session?.close()
        }
    }

    private fun publishReady(batch: Batch, session: Session): Boolean = synchronized(lifecycleLock) {
        if (activeBatch !== batch) return false
        batch.session = session
        mutableState.value = State.Ready(batch.generation, session.layout)
        activeBatch === batch
    }

    private fun setPolling(enabled: Boolean) {
        synchronized(lifecycleLock) { activeBatch?.polling?.value = enabled }
    }

    private fun updateConnection(batch: Batch, status: Connection) {
        synchronized(lifecycleLock) {
            if (activeBatch === batch && batch.polling.value) mutableConnection.value = status
        }
    }

    private fun reportFailure(batch: Batch, failure: CommandFailure) {
        synchronized(lifecycleLock) {
            if (activeBatch === batch) mutableFailures.tryEmit(failure)
        }
    }

    private fun finish(batch: Batch, state: State) {
        synchronized(lifecycleLock) {
            if (activeBatch === batch) reset(state)
        }
    }

    private fun reset(state: State) {
        activeBatch = null
        mutableConnection.value = Connection.Idle
        mutableState.value = state
    }

    private fun isCurrent(batch: Batch) = synchronized(lifecycleLock) { activeBatch === batch }

    private inner class Session(private val batch: Batch, private val spec: SpecAtt) {
        val layout = MiwuWidgetLayout()
        private val holders = WidgetLoader(device, this@MiotDeviceManagerImpl, layout, icons, translateHelper)
            .loadWidgets(spec)
        private val client = miot ?: mockMiotDeviceClient(deviceUrn.name, batch.scope, spec, device)
        private val scope = CoroutineScope(batch.job + uiDispatcher)
        private val requests = DeviceRequests(client, device, workDispatcher)
        private val poller = PropertyPoller(requests) { updateConnection(batch, it) }

        val properties = PropertyStore(
            spec = spec,
            widgets = holders.map { it.widget },
            scope = scope,
            requests = requests,
            requestRefresh = poller::refresh,
            onFailure = { reportFailure(batch, it) },
        )

        suspend fun run() {
            if (miot == null && client is MockMiotDeviceClient) initializeMock(client)
            withContext(uiDispatcher) {
                if (!activate()) return@withContext
                batch.polling.collectLatest { enabled ->
                    if (enabled && isCurrent(batch)) poller.run(properties)
                }
            }
        }

        private fun initializeMock(mock: MockMiotDeviceClient) {
            mock.onInit()
            batch.scope.launch {
                mock.failures.collect {
                    reportFailure(batch, CommandFailure.Write(it.siid, it.piid, it.cause))
                }
            }
        }

        private fun activate(): Boolean {
            for (holder in holders) {
                scope.ensureActive()
                holder.bind()
            }
            if (!isCurrent(batch)) return false
            callback?.onDeviceAttLoaded(spec)
            if (!publishReady(batch, this)) return false
            callback?.onDeviceInitiated()
            return true
        }

        fun action(siid: Int, aiid: Int, input: Array<out Any>) {
            scope.launch {
                requests.action(siid, aiid, input).onSuccess { output ->
                    holders.forEach { it.widget.dispatchAction(siid, aiid, output) }
                }.onFailure { error ->
                    val reason = requests.failureReason(error)
                    reportFailure(batch, CommandFailure.Action(siid, aiid, error, reason))
                }
                poller.refresh(Refresh.Immediate)
            }
        }

        suspend fun close() {
            try {
                withContext(NonCancellable + uiDispatcher) {
                    holders.forEach { it.recycler() }
                }
            } finally {
                // 真实客户端由账号会话持有，只有本批次创建的 Mock 需要关闭。
                if (miot == null) client.close()
            }
        }
    }
}
