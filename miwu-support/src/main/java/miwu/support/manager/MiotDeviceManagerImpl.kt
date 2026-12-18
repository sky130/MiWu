package miwu.support.manager

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import miwu.icon.Icons
import miwu.miot.client.MiotDeviceClient
import miwu.miot.model.miot.MiotDevice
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
    val specAttrProvider: MiotSpecAttrProvider,
    val device: MiotDevice,
    val icons: Icons,
    val cache: Cache,
    val translateHelper: TranslateHelper,
    val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    val workDispatcher: CoroutineDispatcher = Dispatchers.Default,
    val callback: Callback? = null,
    val mockMiotDeviceClient: MockMiotDeviceClientBuilder = ::DefaultMockMiotDeviceClient,
    private val deviceUrn: Urn = Urn.parseFrom(requireNotNull(device.specType)),
) : MiotDeviceManager() {

    private class Batch(val generation: Long, dispatcher: CoroutineDispatcher) {
        val job = SupervisorJob()
        val scope = CoroutineScope(job + dispatcher)
        val polling = MutableStateFlow(true)
        var commands: CommandExecutor? = null
    }

    private val mutableFailures = MutableSharedFlow<CommandFailure>(extraBufferCapacity = 16)
    override val failures = mutableFailures.asSharedFlow()
    private val mutableConnection = MutableStateFlow<Connection>(Connection.Idle)
    override val connection = mutableConnection.asStateFlow()
    private val specLoader = SpecLoader(device, specAttrProvider, cache)
    private val lifecycleLock = Any()
    private var activeBatch: Batch? = null
    private var generation = 0L
    private val emptyLayout = MiwuWidgetLayout()
    private val mutableState = MutableStateFlow<State>(State.Idle)
    override val state = mutableState.asStateFlow()
    override val layout get() = (state.value as? State.Ready)?.layout ?: emptyLayout

    override fun init() {
        val batch = synchronized(lifecycleLock) {
            if (activeBatch != null) return
            Batch(++generation, workDispatcher).also {
                activeBatch = it
                mutableState.value = State.Loading(it.generation)
            }
        }
        batch.scope.launch { runBatch(batch) }
    }

    override fun pause() {
        synchronized(lifecycleLock) { activeBatch?.polling?.value = false }
    }

    override fun resume() {
        synchronized(lifecycleLock) { activeBatch?.polling?.value = true }
    }

    override fun stop() {
        val previous = synchronized(lifecycleLock) {
            val batch = activeBatch
            activeBatch = null
            mutableConnection.value = Connection.Idle
            mutableState.value = State.Idle
            batch
        }
        previous?.job?.cancel()
    }

    private suspend fun runBatch(batch: Batch) {
        var holders = emptyList<WidgetLoader.WidgetHolder>()
        var ownedClient: MiotDeviceClient? = null
        try {
            val spec = specLoader.load()
            val layout = MiwuWidgetLayout()
            val loader = WidgetLoader(device, this, layout, icons, translateHelper)
            holders = loader.loadWidgets(spec)
            val client = miot ?: mockMiotDeviceClient(deviceUrn.name, batch.scope, spec, device).also {
                ownedClient = it
                if (it is MockMiotDeviceClient) {
                    it.onInit()
                    batch.scope.launch {
                        it.failures.collect { failure ->
                            if (isCurrent(batch)) {
                                mutableFailures.tryEmit(
                                    MiotDeviceManager.CommandFailure.Write(failure.siid, failure.piid, failure.cause),
                                )
                            }
                        }
                    }
                }
            }
            val widgets = holders.map { it.widget }
            val store = PropertyStore(spec, widgets)
            val poller = PropertyPoller(dispatcher, client, device, store) { status ->
                synchronized(lifecycleLock) {
                    if (activeBatch === batch && batch.polling.value) mutableConnection.value = status
                }
            }
            val commands = CommandExecutor(
                batch.scope, dispatcher, client, device, widgets, store, poller,
                isCurrent = { isCurrent(batch) },
                onFailure = { if (isCurrent(batch)) mutableFailures.tryEmit(it) },
            )
            withContext(dispatcher) {
                for (holder in holders) {
                    ensureActive()
                    holder.bind()
                }
                if (!isCurrent(batch)) return@withContext
                callback?.onDeviceAttLoaded(spec)
                synchronized(lifecycleLock) {
                    if (activeBatch !== batch) return@withContext
                    batch.commands = commands
                    mutableState.value = State.Ready(batch.generation, layout)
                }
                if (isCurrent(batch)) callback?.onDeviceInitiated()
            }
            batch.polling.collectLatest { enabled ->
                if (enabled && isCurrent(batch)) poller.run()
            }
        } catch (error: CancellationException) {
            finish(batch, State.Idle)
            throw error
        } catch (error: Exception) {
            finish(batch, State.Failed(batch.generation, error))
        } finally {
            batch.job.cancel()
            try {
                withContext(NonCancellable + dispatcher) { holders.forEach { it.recycler() } }
            } finally {
                ownedClient?.close()
            }
        }
    }

    private fun finish(batch: Batch, state: State) {
        synchronized(lifecycleLock) {
            if (activeBatch !== batch) return
            activeBatch = null
            mutableConnection.value = Connection.Idle
            mutableState.value = state
        }
    }

    private fun isCurrent(batch: Batch) = synchronized(lifecycleLock) { activeBatch === batch }

    private val commands get() = synchronized(lifecycleLock) { activeBatch?.commands }

    override fun updateValue(siid: Int, piid: Int, value: Any) {
        commands?.update(siid, piid) { value }
    }

    internal override fun updateRelative(siid: Int, piid: Int, current: Any, transform: (Any) -> Any?) {
        commands?.update(siid, piid) { pending -> transform(pending ?: current) }
    }

    override fun doAction(siid: Int, aiid: Int, vararg input: Any) {
        commands?.action(siid, aiid, input)
    }
}
