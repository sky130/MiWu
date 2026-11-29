package miwu.support.manager

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import miwu.annotation.Widgets
import miwu.icon.Icons
import miwu.miot.client.MiotDeviceClient
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.spec.SpecAtt
import miwu.miot.provider.MiotSpecAttrProvider
import miwu.miot.utils.runCatchingSuspend
import miwu.support.MiwuWidget
import miwu.support.api.Cache
import miwu.support.generated.device.DeviceRegistry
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

    companion object {
        private const val STALE_PROTECTION_BUFFER = 30_000L
        private const val REFRESH_INTERVAL = 1_000L
    }

    private class Batch(val generation: Long, dispatcher: CoroutineDispatcher) {
        val job = SupervisorJob()
        val scope = CoroutineScope(job + dispatcher)
        var loaded: Loaded? = null
    }

    private class Loaded(
        val layout: MiwuWidgetLayout,
        val holders: List<WidgetLoader.WidgetHolder>,
        val properties: Map<Pair<Int, Int>, SpecAtt.Property>,
        val client: MiotDeviceClient,
    ) {
        val values = mutableMapOf<Pair<Int, Int>, PropertyState>()

        fun dispatchProperty(key: Pair<Int, Int>, value: Any) {
            holders.forEach { it.widget.dispatchProperty(key.first, key.second, value) }
        }
    }

    private class PropertyState {
        var confirmed: Any? = null
        var revision = 0L
        var isProtected = false
        var write: Job? = null
    }

    private val deviceSpecType = requireNotNull(device.specType)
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

    override fun stop() {
        val previous = synchronized(lifecycleLock) {
            val batch = activeBatch
            activeBatch = null
            mutableState.value = State.Idle
            batch
        }
        previous?.job?.cancel()
    }

    private suspend fun runBatch(batch: Batch) {
        var holders = emptyList<WidgetLoader.WidgetHolder>()
        var ownedClient: MiotDeviceClient? = null
        try {
            val spec = loadSpec()
            val layout = MiwuWidgetLayout()
            val loader = WidgetLoader(device, this, supportedWidgets(), layout, icons, translateHelper)
            holders = loader.loadWidgets(spec)
            val client = miot ?: mockMiotDeviceClient(deviceUrn.name, batch.scope, spec, device).also {
                ownedClient = it
                if (it is MockMiotDeviceClient) it.onInit()
            }
            val properties = buildMap {
                for (service in spec.services) {
                    service.properties.orEmpty().forEach { put(service.iid to it.iid, it) }
                }
            }
            val loaded = Loaded(layout, holders, properties, client)

            val published = withContext(dispatcher) {
                for (holder in loaded.holders) {
                    ensureActive()
                    holder.bind()
                }
                synchronized(lifecycleLock) {
                    if (activeBatch !== batch) return@synchronized false
                    callback?.onDeviceAttLoaded(spec)
                    if (activeBatch !== batch) return@synchronized false
                    batch.loaded = loaded
                    mutableState.value = State.Ready(batch.generation, loaded.layout)
                    if (activeBatch === batch) callback?.onDeviceInitiated()
                    true
                }
            }
            if (!published) return

            batch.scope.launch {
                while (true) {
                    poll(batch, loaded)
                    delay(REFRESH_INTERVAL)
                }
            }
            awaitCancellation()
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
            mutableState.value = state
        }
    }

    private fun supportedWidgets(): Set<MiwuWidgetClass> {
        val device = DeviceRegistry.registry[deviceUrn.name]?.java ?: return emptySet()
        val widgets = device.getAnnotation(Widgets::class.java) ?: return emptySet()
        return widgets.widgets.mapTo(mutableSetOf()) { it.java.asSubclass(MiwuWidget::class.java) }
    }

    private suspend fun loadSpec(): SpecAtt {
        val cached = cache.getSpecAtt(deviceSpecType)
        val spec = cached ?: specAttrProvider.getSpecAtt(deviceSpecType).getOrThrow()
        val language = cache.getLanguageMap(deviceSpecType)
            ?: device.getSpecAttLanguageMap(specAttrProvider).getOrElse {
                if (it is CancellationException) throw it
                null
            }
        currentCoroutineContext().ensureActive()
        if (cached == null) cache.putSpecAtt(deviceSpecType, spec)

        // 翻译会修改规格字段，避免两个批次同时改动缓存返回的对象。
        return spec.copy(services = spec.services.map { service ->
            service.copy(
                properties = service.properties?.map { property ->
                    property.copy(valueList = property.valueList?.map { it.copy() })
                },
                actions = service.actions?.map { it.copy() },
            )
        }).apply {
            initVariable()
            language?.let(::convertLanguage)
        }
    }

    override fun updateValue(siid: Int, piid: Int, value: Any) {
        val key = siid to piid
        val write = synchronized(lifecycleLock) {
            val batch = activeBatch ?: return
            val loaded = batch.loaded ?: return
            val property = loaded.values.getOrPut(key, ::PropertyState)
            val normalized = loaded.properties[key]?.normalizeValue(value) ?: value
            val revision = ++property.revision
            val previous = property.write
            property.isProtected = true

            // 同一属性顺序写入，只有最新请求可以撤销或解除乐观更新。
            batch.scope.launch(start = CoroutineStart.LAZY) {
                withContext(dispatcher) {
                    synchronized(lifecycleLock) {
                        if (activeBatch === batch && property.revision == revision) {
                            loaded.dispatchProperty(key, normalized)
                        }
                    }
                }
                previous?.join()
                ensureActive()
                val result = runCatchingSuspend {
                    loaded.client.set(device, arrayOf(key to normalized)).getOrThrow()
                }
                val protect = withContext(dispatcher) {
                    synchronized(lifecycleLock) {
                        if (activeBatch !== batch) return@synchronized false
                        if (result.isSuccess) property.confirmed = normalized
                        if (property.revision != revision) return@synchronized false
                        property.write = null
                        if (result.isFailure) {
                            property.isProtected = false
                            property.confirmed?.let { loaded.dispatchProperty(key, it) }
                        }
                        result.isSuccess
                    }
                }
                if (protect) batch.scope.launch {
                    delay(STALE_PROTECTION_BUFFER)
                    synchronized(lifecycleLock) {
                        if (property.revision == revision) property.isProtected = false
                    }
                }
            }.also { property.write = it }
        }
        write.start()
    }

    override fun doAction(siid: Int, aiid: Int, vararg input: Any) {
        val (batch, loaded) = synchronized(lifecycleLock) {
            val batch = activeBatch ?: return
            batch to (batch.loaded ?: return)
        }
        batch.scope.launch {
            val result = runCatchingSuspend { loaded.client.action(device, siid, aiid, *input).getOrThrow() }
            if (result.isFailure) return@launch
            withContext(dispatcher) {
                synchronized(lifecycleLock) {
                    if (activeBatch === batch) loaded.holders.forEach {
                        it.widget.dispatchAction(siid, aiid, result.getOrNull())
                    }
                }
            }
        }
    }

    private suspend fun poll(batch: Batch, loaded: Loaded) {
        val keys = loaded.holders.flatMapTo(linkedSetOf()) { it.widget.propertyKeys() }
        val revisions = synchronized(lifecycleLock) {
            if (activeBatch !== batch) return
            keys.filter { loaded.values[it]?.isProtected != true }
                .associateWith { loaded.values[it]?.revision ?: 0L }
        }
        if (revisions.isEmpty()) return
        val response = runCatchingSuspend { loaded.client.get(device, revisions.keys.toTypedArray()).getOrThrow() }
            .getOrNull() ?: return
        withContext(dispatcher) {
            synchronized(lifecycleLock) {
                if (activeBatch !== batch) return@synchronized
                for (att in response.result) {
                    if (att.code != 0) continue
                    val rawValue = att.value ?: continue
                    val key = att.siid to att.piid
                    val revision = revisions[key] ?: continue
                    val property = loaded.values.getOrPut(key, ::PropertyState)
                    if (property.revision != revision) continue
                    val value = loaded.properties[key]?.normalizeValue(rawValue) ?: rawValue
                    property.confirmed = value
                    loaded.dispatchProperty(key, value)
                }
            }
        }
    }
}
