@file:Suppress("UNCHECKED_CAST")

package miwu.support.manager

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import miwu.annotation.Widgets
import miwu.icon.Icons
import miwu.support.api.Cache
import miwu.support.MiwuWidget
import miwu.support.layout.MiwuWidgetLayout
import miwu.support.generated.device.DeviceRegistry
import miwu.miot.att.get.GetAtt
import miwu.miot.client.MiotDeviceClient
import miwu.support.urn.Urn
import miwu.support.translate.TranslateHelper
import miwu.miot.model.att.PropertyList
import miwu.miot.model.spec.SpecAtt
import miwu.miot.model.miot.MiotDevice
import miwu.miot.provider.MiotSpecAttrProvider
import miwu.support.mock.MockMiotDeviceClientBuilder
import miwu.support.mock.DefaultMockMiotDeviceClient
import miwu.support.mock.MockMiotDeviceClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.reflect.KClass

typealias MiwuWidgetClass = Class<out MiwuWidget<*>>

/**
 * Miot 设备管理器实现
 *
 * 负责设备的生命周期管理、属性轮询更新、值更新和动作执行。
 * Widget 的加载和配置委托给 [WidgetLoader] 处理。
 *
 * @param miot 用于调用 MiotDeviceClient 接口，为 null 时使用 mockMiotDeviceClient
 * @param specAttrProvider 用于调用 MiotManager 接口获取设备属性规格
 * @param device 设备详情
 * @param icons 图标资源
 * @param cache 用于缓存设备属性
 * @param translateHelper 翻译帮助器
 * @param dispatcher 用于更新 UI 数据的线程调度器
 * @param callback 用于回调设备初始化状态
 * @param mockMiotDeviceClient 用于模拟设备的构建器
 */
class MiotDeviceManagerImpl internal constructor(
    miot: MiotDeviceClient?,
    val specAttrProvider: MiotSpecAttrProvider,
    val device: MiotDevice,
    val icons: Icons,
    val cache: Cache,
    val translateHelper: TranslateHelper,
    val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    val workDispatcher: CoroutineDispatcher = Dispatchers.Default,
    val callback: Callback? = null,
    val mockMiotDeviceClient: MockMiotDeviceClientBuilder = ::DefaultMockMiotDeviceClient
) : MiotDeviceManager() {

    companion object {
        private const val STALE_PROTECTION_BUFFER = 30000L
        private const val REFRESH_INTERVAL = 1000L
    }

    private val widgetHolders = CopyOnWriteArrayList<WidgetLoader.WidgetHolder>()
    private val supportWidget = mutableSetOf<MiwuWidgetClass>()
    private val deviceSpecType = device.specType ?: ""
    private val deviceUrn = Urn.parseFrom(deviceSpecType)
    private val dirtyProperties = ConcurrentHashMap<Pair<Int, Int>, Long>()
    private val latestValues = ConcurrentHashMap<Pair<Int, Int>, Any?>()
    private var propertiesById: Map<Pair<Int, Int>, SpecAtt.Property> = emptyMap()
    private val lifecycleLock = Any()
    private val externalMiot = miot
    private var job = SupervisorJob()
    private var scope = CoroutineScope(job + workDispatcher)
    private var initialized = false
    private var mockMiot: MiotDeviceClient? = null
    private val miot: MiotDeviceClient
        get() = externalMiot ?: synchronized(lifecycleLock) {
            mockMiot ?: mockMiotDeviceClient(
                deviceUrn.name,
                scope,
                specAtt,
                device
            ).apply {
                if (this is MockMiotDeviceClient) onInit()
            }.also { mockMiot = it }
        }
    private lateinit var specAtt: SpecAtt

    override val layout = MiwuWidgetLayout()


    /**
     * 初始化设备管理器
     *
     * 在协程中执行以下操作：
     * 1. 初始化设备（加载支持的 widget 类型）
     * 2. 初始化 widgets（从 SpecAtt 加载并配置）
     * 3. 回调通知设备初始化完成
     * 4. 启动属性轮询
     */
    override fun init() {
        val activeScope = synchronized(lifecycleLock) {
            if (initialized && job.isActive) return
            if (!job.isActive) {
                job = SupervisorJob()
                scope = CoroutineScope(job + workDispatcher)
                mockMiot = null
            }
            initialized = true
            scope
        }
        activeScope.launch {
            initDevice()
            initWidgets()
            withContext(dispatcher) { callback?.onDeviceInitiated() }
            run(activeScope)
        }
    }

    /**
     * 停止设备管理器
     *
     * 取消协程任务，清空布局，回收所有 widget 资源。
     */
    override fun stop() {
        synchronized(lifecycleLock) {
            initialized = false
            job.cancel()
            mockMiot = null
        }
        layout.clear()
        widgetHolders.forEach { it.recycler() }
        widgetHolders.clear()
        dirtyProperties.clear()
        latestValues.clear()
        propertiesById = emptyMap()
    }

    /**
     * 初始化设备
     *
     * 从 [DeviceRegistry] 查找设备类，读取 [Widgets] 注解，填充 [supportWidget] 集合。
     */
    private fun initDevice() {
        val device = DeviceRegistry.registry[deviceUrn.name]?.java ?: return
        val widgetAnnotations =
            device.annotations.firstOrNull { it is Widgets } as? Widgets ?: return
        supportWidget += (widgetAnnotations.widgets as Array<KClass<MiwuWidget<*>>>).map { it.java }
    }

    /**
     * 启动属性轮询
     *
     * 在协程中循环调用 [forEach] 获取最新属性值，间隔为 [REFRESH_INTERVAL] 毫秒。
     */
    private fun run(scope: CoroutineScope) {
        scope.launch {
            while (true) {
                forEach()
                delay(REFRESH_INTERVAL)
            }
        }
    }

    /**
     * 初始化 widgets
     *
     * 获取设备属性规格，初始化变量和语言映射，然后委托 [WidgetLoader] 加载 widgets。
     */
    private suspend fun initWidgets() {
        val att = getAtt() ?: return

        specAtt = att
        propertiesById = att.services
            .asSequence()
            .flatMap { service ->
                service.properties.orEmpty().asSequence().map { property ->
                    (service.iid to property.iid) to property
                }
            }
            .toMap()
        withContext(dispatcher) { callback?.onDeviceAttLoaded(att) }
        cache.putSpecAtt(deviceSpecType, att)

        att.initVariable()
        getLanguageMap()?.let { att.convertLanguage(it) }

        val widgetLoader = WidgetLoader(device, this, supportWidget, layout, icons, translateHelper)
        val holders = widgetLoader.loadWidgets(att)
        widgetHolders.addAll(holders)
        withContext(dispatcher) { holders.forEach { it.bind() } }
    }

    /**
     * 更新指定属性的值
     *
     * 标记属性为脏，更新所有匹配的 widget，然后调用 MiotDeviceClient 设置值。
     * 设置成功后保持脏标记 30 秒，防止飞行中的轮询返回旧值覆盖本地更新。
     *
     * @param siid 服务 ID
     * @param piid 属性 ID
     * @param value 新的属性值
     */
    override fun updateValue(siid: Int, piid: Int, value: Any) {
        scope.launch {
            val key = siid to piid
            val normalizedValue = propertiesById[key]?.normalizeValue(value) ?: value
            val previousValue = latestValues[key]
            dirtyProperties[key] = System.currentTimeMillis()

            notifyValue(siid, piid, normalizedValue)

            val result = miot.set(device, arrayOf(siid to piid to normalizedValue))
            if (result.isSuccess) {
                latestValues[key] = normalizedValue
                scope.launch {
                    delay(STALE_PROTECTION_BUFFER)
                    dirtyProperties.remove(key)
                }
            } else {
                dirtyProperties.remove(key)
                previousValue?.let { notifyValue(siid, piid, it) }
            }
        }
    }

    /**
     * 执行设备动作
     *
     * 调用 MiotDeviceClient 执行动作，然后通知所有匹配的 widget 回调。
     *
     * @param siid 服务 ID
     * @param aiid 动作 ID
     * @param input 动作输入参数
     */
    override fun doAction(siid: Int, aiid: Int, vararg input: Any) {
        scope.launch {
            val result = miot.action(device, siid, aiid, *input).getOrNull() ?: return@launch
            withContext(dispatcher) {
                widgetHolders.forEach { it.widget.dispatchAction(siid, aiid, result) }
            }
        }
    }

    /**
     * 获取设备属性规格
     *
     * 优先从缓存获取，缓存未命中则从网络请求。
     *
     * @return 设备属性规格，获取失败返回 null
     */
    private suspend fun getAtt() =
        cache.getSpecAtt(deviceSpecType)
            ?: device.getSpecAtt(specAttrProvider).getOrNull()

    /**
     * 获取语言映射表
     *
     * 优先从缓存获取，缓存未命中则从网络请求。
     *
     * @return 语言映射表，获取失败返回 null
     */
    private suspend fun getLanguageMap() =
        cache.getLanguageMap(deviceSpecType)
            ?: device.getSpecAttLanguageMap(specAttrProvider).getOrNull()

    /**
     * 轮询获取所有 widget 的最新属性值
     *
     * 收集所有需要读取的属性，调用 MiotDeviceClient 批量获取，然后更新 widget。
     */
    private suspend fun forEach() = withContext(workDispatcher) {
        val attList = mutableSetOf<GetAtt>()
        widgetHolders.forEach { attList.addAll(it.widget.propertyKeys()) }
        if (attList.isEmpty()) return@withContext
        miot.get(device, attList.toTypedArray()).onSuccess {
            update(it.result)
        }
    }

    /**
     * 更新 widget 的属性值
     *
     * 遍历所有 widget，将获取到的属性值更新到对应的 widget。
     * 跳过脏属性（本地已更新但云端未确认的属性），避免覆盖用户刚设置的值。
     *
     * @param list 获取到的属性值列表
     */
    private suspend fun update(list: PropertyList) = withContext(dispatcher) {
        val now = System.currentTimeMillis()

        val iterator = dirtyProperties.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (now - entry.value > STALE_PROTECTION_BUFFER * 2) {
                iterator.remove()
            }
        }

        for (att in list) {
            if (att.code != 0) continue
            val key = att.siid to att.piid
            if (dirtyProperties.containsKey(key)) continue
            val value = att.value?.let { propertiesById[key]?.normalizeValue(it) ?: it } ?: continue
            latestValues[key] = value
            widgetHolders.forEach { it.widget.dispatchProperty(att.siid, att.piid, value) }
        }
    }

    private suspend fun notifyValue(siid: Int, piid: Int, value: Any) = withContext(dispatcher) {
        widgetHolders.forEach { it.widget.dispatchProperty(siid, piid, value) }
    }
}
