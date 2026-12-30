package miwu.support.mock

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import miwu.annotation.basic.MockClient
import miwu.miot.att.get.GetAtt
import miwu.miot.att.set.SetAtt
import miwu.miot.att.set.piid
import miwu.miot.att.set.siid
import miwu.miot.att.set.value
import miwu.miot.model.MiotSuccess
import miwu.miot.model.att.Property
import miwu.miot.model.att.PropertyList
import miwu.miot.model.spec.SpecAtt
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.spec.SpecAction
import miwu.miot.model.spec.SpecProperty
import miwu.miot.utils.runCatchingSuspend
import miwu.support.mock.base.BaseMockMiotDeviceClient

/**
 * 模拟设备属性值的存储，使用 `(siid, piid)` 作为属性索引。
 *
 * 实现使用并发 Map，设备状态机可以在属性写入任务、动作请求和轮询读取之间安全回读。
 */
typealias MockStore = MutableMap<Pair<Int, Int>, Any>

typealias MockAction = MutableMap<Pair<Int, Int>, MockActionHook>

typealias MockActionHook = suspend (action: SpecAction, store: MockStore, input: Array<out Any>) -> Any?

typealias MockProperty = MutableMap<Pair<Int, Int>, MockPropertyHook>

typealias MockPropertyHook = suspend (property: SpecProperty, store: MockStore, origin: Any) -> Unit

typealias MockMiotDeviceClientBuilder = (deviceType: String, mockScope: CoroutineScope, specAtt: SpecAtt, device: MiotDevice) -> BaseMockMiotDeviceClient

data class MockFailure(
    val siid: Int,
    val piid: Int,
    val cause: Throwable,
)

/**
 * 一个设备规格服务的 Mock 操作入口。
 *
 * 每个实例对应一个真实的 service IID。这样可以区分三路开关等同名服务，
 * 状态机也可以把动作和属性写回到同一个服务实例。
 */
class MockService internal constructor(
    private val client: MockMiotDeviceClient,
    val spec: SpecAtt.Service,
) {
    val iid get() = spec.iid
    val name get() = spec.name

    fun property(name: String): SpecProperty? = spec.properties.orEmpty().firstOrNull { it.name == name }

    fun action(name: String): SpecAction? = spec.actions.orEmpty().firstOrNull { it.name == name }

    fun propertyKey(name: String): GetAtt? = property(name)?.let { spec.iid to it.iid }

    fun update(name: String, value: Any?) {
        propertyKey(name)?.let { client.update(it, value) }
    }

    fun registerProperty(name: String, hook: MockPropertyHook) {
        client.registerProperty(spec.iid, name, hook)
    }

    fun registerAction(name: String, hook: MockActionHook) {
        client.registerAction(spec.iid, name, hook)
    }
}

/**
 * 用于在测试中模拟 [miwu.miot.client.MiotDeviceClient] 的设备客户端。
 *
 * 所有写入和动作只更新内部状态。默认属性写入会立即回读，注册了行为的属性
 * 会由独立任务驱动状态过渡。状态机任务被同一属性的新写入取消，旧任务完成时
 * 不能清理或覆盖新任务。
 */
abstract class MockMiotDeviceClient(
    val mockScope: CoroutineScope,
    val specAtt: SpecAtt,
    device: MiotDevice,
) : BaseMockMiotDeviceClient(device), MockClient {
    private val stateLock = Any()
    private val properties = specAtt.services.flatMap { service ->
        service.properties.orEmpty().map { property -> (service.iid to property.iid) to property }
    }.toMap()
    private val actions = specAtt.services.flatMap { service ->
        service.actions.orEmpty().map { action -> (service.iid to action.iid) to action }
    }.toMap()
    private val mockStore: MockStore = ConcurrentHashMap<Pair<Int, Int>, Any>().apply {
        properties.forEach { (key, property) -> put(key, property.getDefaultValue()) }
    }
    private val mockAction: MockAction = ConcurrentHashMap()
    private val mockProperty: MockProperty = ConcurrentHashMap()
    private val mockJob = mutableMapOf<Pair<Int, Int>, Job>()
    private val mutableFailures = MutableSharedFlow<MockFailure>(extraBufferCapacity = 16)
    val failures: SharedFlow<MockFailure> = mutableFailures.asSharedFlow()

    /** 子类在这里注册属性钩子、动作钩子并写入初始状态。 */
    abstract fun onInit()

    /** 返回规格中指定名称的所有服务实例，支持同名多路服务。 */
    @MockFun
    fun services(serviceName: String): List<MockService> = specAtt.services
        .filter { it.name == serviceName }
        .map { MockService(this, it) }

    /** 按 service IID 返回 Mock 服务。 */
    @MockFun
    fun service(serviceIid: Int): MockService? = specAtt.services
        .firstOrNull { it.iid == serviceIid }
        ?.let { MockService(this, it) }

    /** 为同名服务的所有实例注册属性行为。 */
    @MockFun
    fun registerProperty(serviceName: String, propertyName: String, propertyHook: MockPropertyHook) {
        services(serviceName).forEach { it.registerProperty(propertyName, propertyHook) }
    }

    /** 为指定服务实例注册属性行为。 */
    @MockFun
    fun registerProperty(serviceIid: Int, propertyName: String, propertyHook: MockPropertyHook) {
        val property = specAtt.services
            .firstOrNull { it.iid == serviceIid }
            ?.properties
            .orEmpty()
            .firstOrNull { it.name == propertyName }
            ?: return
        mockProperty[serviceIid to property.iid] = propertyHook
    }

    /** 为同名服务的所有实例注册动作行为。 */
    @MockFun
    fun registerAction(serviceName: String, actionName: String, actionHook: MockActionHook) {
        services(serviceName).forEach { it.registerAction(actionName, actionHook) }
    }

    /** 为指定服务实例注册动作行为。 */
    @MockFun
    fun registerAction(serviceIid: Int, actionName: String, actionHook: MockActionHook) {
        val action = specAtt.services
            .firstOrNull { it.iid == serviceIid }
            ?.actions
            .orEmpty()
            .firstOrNull { it.name == actionName }
            ?: return
        mockAction[serviceIid to action.iid] = actionHook
    }

    @MockFun
    fun getProperty(serviceName: String, propertyName: String): SpecProperty? = specAtt.services
        .firstOrNull { it.name == serviceName }
        ?.properties
        ?.firstOrNull { it.name == propertyName }

    @MockFun
    fun getAction(serviceName: String, actionName: String): SpecAction? = specAtt.services
        .firstOrNull { it.name == serviceName }
        ?.actions
        ?.firstOrNull { it.name == actionName }

    @MockFun
    fun getProperty(serviceIid: Int, propertyName: String): SpecProperty? = specAtt.services
        .firstOrNull { it.iid == serviceIid }
        ?.properties
        ?.firstOrNull { it.name == propertyName }

    @MockFun
    fun getAction(serviceIid: Int, actionName: String): SpecAction? = specAtt.services
        .firstOrNull { it.iid == serviceIid }
        ?.actions
        ?.firstOrNull { it.name == actionName }

    /** 更新内部状态。传入 null 或未知属性时忽略，避免状态机写入无效键。 */
    @MockManager
    fun <T> update(att: GetAtt, value: T?) {
        if (value == null || att !in properties) return
        mockStore[att] = value as Any
    }

    /** 按服务名称和属性名称查找属性索引。重复服务取第一个实例。 */
    @MockFun
    infix fun String.with(propertyName: String): GetAtt = services(this)
        .firstOrNull()
        ?.propertyKey(propertyName)
        ?: (-1 to -1)

    override suspend fun onGet(att: Array<out GetAtt>): Result<MiotSuccess<PropertyList>> =
        runCatchingSuspend {
            MiotSuccess(
                result = att.map { key ->
                    Property(
                        did = miotDevice.did,
                        iid = "",
                        siid = key.first,
                        piid = key.second,
                        value = mockStore[key],
                        code = if (key in properties) 0 else UNKNOWN_PROPERTY_CODE,
                        updateTime = null,
                        exeTime = 0,
                    )
                }.let(::ArrayList),
            )
        }

    override suspend fun onSet(att: Array<out SetAtt>): Result<Unit> = runCatchingSuspend {
        val writes = att.map { entry ->
            val key = entry.siid to entry.piid
            val property = properties[key]
                ?: throw IllegalArgumentException("未知 Mock 属性 $key")
            require("write" in property.access) { "Mock 属性 $key 不可写入" }
            key to (property to normalizeWrite(property, entry.value))
        }

        synchronized(stateLock) {
            writes.forEach { (key, propertyAndValue) ->
                mockJob.remove(key)?.cancel()
                val property = propertyAndValue.first
                val value = propertyAndValue.second
                val hook = mockProperty[key]
                if (hook == null) {
                    mockStore[key] = value
                    return@forEach
                }
                val job = mockScope.launch(start = CoroutineStart.LAZY) {
                    try {
                        hook(property, mockStore, value)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        mutableFailures.tryEmit(MockFailure(key.first, key.second, error))
                    }
                }
                mockJob[key] = job
                job.invokeOnCompletion {
                    synchronized(stateLock) {
                        if (mockJob[key] === job) mockJob.remove(key)
                    }
                }
                job.start()
            }
        }
    }

    private fun normalizeWrite(property: SpecProperty, origin: Any): Any {
        val rawNumber = origin.toNumberOrNull()
        val range = property.parsedValueRange
        if (range != null) {
            require(rawNumber != null && rawNumber in range.min.toDouble()..range.max.toDouble()) {
                "Mock 属性 ${property.name} 超出范围"
            }
        }
        val normalized = property.normalizeValue(origin)
        when (property.format) {
            "bool" -> require(normalized is Boolean) { "Mock 属性 ${property.name} 类型错误" }
            "uint8", "uint16", "uint32", "uint64", "int8", "int16", "int32", "int64" -> {
                val number = normalized as? Number
                require(number != null && number.toDouble().isFinite() &&
                    (!property.format.startsWith("uint") || number.toDouble() >= 0.0)
                ) { "Mock 属性 ${property.name} 类型错误" }
            }

            "float" -> require((normalized as? Number)?.toDouble()?.isFinite() == true) {
                "Mock 属性 ${property.name} 类型错误"
            }
        }
        property.valueList?.takeIf { it.isNotEmpty() }?.let { values ->
            val number = normalized as? Number
            require(number != null && values.any { it.value.toDouble() == number.toDouble() }) {
                "Mock 属性 ${property.name} 不支持该枚举值"
            }
        }
        return normalized
    }

    private fun Any.toNumberOrNull(): Double? = when (this) {
        is Number -> toDouble()
        is String -> toDoubleOrNull()
        else -> null
    }

    override suspend fun onAction(siid: Int, aiid: Int, vararg input: Any): Result<Any?> =
        runCatchingSuspend {
            val key = siid to aiid
            val action = actions[key]
                ?: throw IllegalArgumentException("未知 Mock 动作 $key")
            mockAction[key]?.invoke(action, mockStore, input)
        }

    override fun close() {
        synchronized(stateLock) {
            mockJob.values.toList().forEach(Job::cancel)
            mockJob.clear()
        }
    }

    @DslMarker
    annotation class MockFun

    @DslMarker
    annotation class MockManager

    private companion object {
        const val UNKNOWN_PROPERTY_CODE = -1
    }
}
