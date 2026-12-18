package miwu.support.manager

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import miwu.icon.Icons
import miwu.miot.client.MiotDeviceClient
import miwu.miot.model.spec.SpecAtt
import miwu.miot.model.miot.MiotDevice
import miwu.miot.provider.MiotSpecAttrProvider
import miwu.support.api.Cache
import miwu.support.MiwuWidget
import miwu.support.generated.mock.MockRegistry
import miwu.support.layout.MiwuWidgetLayout
import miwu.support.mock.MOCK_PREFIX
import miwu.support.translate.TranslateHelper
import miwu.support.urn.Urn

abstract class MiotDeviceManager {

    sealed interface State {
        data object Idle : State
        data class Loading(val generation: Long) : State
        data class Ready(val generation: Long, val layout: MiwuWidgetLayout) : State
        data class Failed(val generation: Long, val cause: Throwable) : State
    }

    sealed interface Connection {
        data object Idle : Connection
        data object Online : Connection
        data class Degraded(val errors: Map<Pair<Int, Int>, Throwable>) : Connection
        data class Unavailable(val cause: Throwable) : Connection
    }

    sealed interface CommandFailure {
        val cause: Throwable
        data class Write(val siid: Int, val piid: Int, override val cause: Throwable) : CommandFailure
        data class Action(val siid: Int, val aiid: Int, override val cause: Throwable) : CommandFailure
    }

    abstract val state: StateFlow<State>
    open val connection: StateFlow<Connection> = MutableStateFlow(Connection.Idle)
    open val failures: Flow<CommandFailure> = emptyFlow()

    /** 暂停属性轮询，保留页面布局和已提交的命令。 */
    open fun pause() = Unit

    open fun resume() = Unit

    /**
     * [MiwuWidget] 的布局容器
     *
     * 执行初始化 [init] 之后, 可在这里获取初始化结果
     */
    abstract val layout: MiwuWidgetLayout

    /**
     * 初始化 [MiotDeviceManager] 和创建 [MiwuWidgetLayout], 并且开始遍历获取服务器上的设备信息
     */
    abstract fun init()

    /**
     * 结束 [MiotDeviceManager] 的运行, 释放并回收所有 [MiwuWidget]
     *
     * 如果要结束使用 [MiotDeviceManager], 必须执行该方法, 否则可能会造成内存泄露
     */
    abstract fun stop()

    /**
     * 向服务器请求, 更新设备的数据, 同时向绑定的 [MiwuWidget] 推送新属性
     *
     * @param siid 服务实例 ID
     * @param piid 属性实例 ID
     * @param value 属性值
     */
    abstract fun updateValue(siid: Int, piid: Int, value: Any)

    internal open fun updateRelative(siid: Int, piid: Int, current: Any, transform: (Any) -> Any?) {
        transform(current)?.takeIf { it != current }?.let { updateValue(siid, piid, it) }
    }

    /**
     * 向服务器请求, 执行设备动作
     *
     * @param siid 服务实例 ID
     * @param aiid 动作实例 ID
     * @param input 动作参数
     */
    abstract fun doAction(siid: Int, aiid: Int, vararg input: Any)

    companion object {
        /**
         * 构建 [MiotDeviceManager]
         *
         * @param miot 用于调用 MiotClient 接口
         * @param specAttrProvider 用于调用 MiotManager 接口
         * @param device 设备详情
         * @param icons 图标库
         * @param cache 用于缓存设备属性
         * @param translateHelper 用于翻译
         * @param dispatcher 用于更新 UI 数据的线程
         * @param callback 用于回调设备初始化状态
         *
         * @return 设备没有有效规格时返回 null
         */
        fun build(
            miot: MiotDeviceClient?,
            specAttrProvider: MiotSpecAttrProvider,
            device: MiotDevice,
            icons: Icons,
            cache: Cache,
            translateHelper: TranslateHelper,
            dispatcher: CoroutineDispatcher = Dispatchers.Default,
            callback: Callback? = null,
            forceMock: Boolean = false,
        ): MiotDeviceManager? {
            return build(
                miot, specAttrProvider, device, icons, cache, translateHelper,
                dispatcher, Dispatchers.Default, callback, forceMock
            )
        }

        fun build(
            miot: MiotDeviceClient?,
            specAttrProvider: MiotSpecAttrProvider,
            device: MiotDevice,
            icons: Icons,
            cache: Cache,
            translateHelper: TranslateHelper,
            uiDispatcher: CoroutineDispatcher,
            workDispatcher: CoroutineDispatcher,
            callback: Callback? = null,
            forceMock: Boolean = false,
        ): MiotDeviceManager? {
            val specType = device.specType ?: return null
            val isMockDevice = specType.startsWith(MOCK_PREFIX)
            val useMock = forceMock || isMockDevice
            if (!useMock && miot == null) return null
            val device =
                if (isMockDevice) device.copy(specType = specType.substring(MOCK_PREFIX.length))
                else device
            val deviceUrn = runCatching { Urn.parseFrom(requireNotNull(device.specType)) }
                .getOrNull()?.takeIf { it.type == "device" } ?: return null
            return MiotDeviceManagerImpl(
                if (useMock) null else miot,
                specAttrProvider,
                device,
                icons,
                cache,
                translateHelper,
                uiDispatcher,
                workDispatcher,
                callback,
                MockRegistry::createMockClient,
                deviceUrn
            )
        }
    }

    interface Callback {
        fun onDeviceInitiated()

        fun onDeviceAttLoaded(specAtt: SpecAtt) = Unit
    }
}
