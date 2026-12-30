package miwu.support.manager

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import miwu.icon.Icons
import miwu.miot.client.MiotDeviceClient
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.spec.SpecAtt
import miwu.miot.provider.MiotSpecAttrProvider
import miwu.support.MiwuWidget
import miwu.support.api.Cache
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
        val reason: Reason

        /** 未能确认结果时，设备可能已执行命令，不应自动重试。 */
        enum class Reason { Rejected, Unconfirmed }

        data class Write(
            val siid: Int,
            val piid: Int,
            override val cause: Throwable,
            override val reason: Reason = Reason.Rejected,
        ) : CommandFailure

        data class Action(
            val siid: Int,
            val aiid: Int,
            override val cause: Throwable,
            override val reason: Reason = Reason.Rejected,
        ) : CommandFailure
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
     * 执行初始化 [init] 之后，可在这里获取初始化结果。
     */
    abstract val layout: MiwuWidgetLayout

    /** 初始化 Manager，创建布局并开始读取设备状态。 */
    abstract fun init()

    /** 结束 Manager，释放并回收所有 [MiwuWidget]。 */
    abstract fun stop()

    /**
     * 先向绑定的 [MiwuWidget] 发布本地目标值，再提交写入。
     * 只有明确拒绝才立即回滚。可读属性以回读为准，超时不会自动重发。
     * 连续开关仅保留最后一个待发送目标，电机和档位指令按顺序执行。
     */
    abstract fun updateValue(siid: Int, piid: Int, value: Any)

    internal open fun updateRelative(
        siid: Int,
        piid: Int,
        current: Any,
        transform: (Any) -> Any?,
    ) {
        transform(current)?.takeIf { it != current }?.let { updateValue(siid, piid, it) }
    }

    /** 执行设备动作。 */
    abstract fun doAction(siid: Int, aiid: Int, vararg input: Any)

    companion object {
        /**
         * 构建 [MiotDeviceManager]。
         *
         * 设备没有有效规格，或真实设备客户端不可用时返回 null。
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
        ): MiotDeviceManager? = build(
            miot = miot,
            specAttrProvider = specAttrProvider,
            device = device,
            icons = icons,
            cache = cache,
            translateHelper = translateHelper,
            uiDispatcher = dispatcher,
            workDispatcher = Dispatchers.Default,
            callback = callback,
            forceMock = forceMock,
        )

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

            val urn = specType.removePrefix(MOCK_PREFIX)
            val deviceUrn = runCatching { Urn.parseFrom(urn) }.getOrNull() ?: return null
            if (deviceUrn.type != "device") return null

            return MiotDeviceManagerImpl(
                miot = if (useMock) null else miot,
                specAttrProvider = specAttrProvider,
                device = if (isMockDevice) device.copy(specType = urn) else device,
                icons = icons,
                cache = cache,
                translateHelper = translateHelper,
                uiDispatcher = uiDispatcher,
                workDispatcher = workDispatcher,
                callback = callback,
                mockMiotDeviceClient = MockRegistry::createMockClient,
                deviceUrn = deviceUrn,
            )
        }
    }

    interface Callback {
        fun onDeviceInitiated()

        fun onDeviceAttLoaded(specAtt: SpecAtt) = Unit
    }
}
