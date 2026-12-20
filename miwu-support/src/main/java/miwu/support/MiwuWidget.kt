@file:Suppress("UNCHECKED_CAST")

package miwu.support

import kotlinx.coroutines.CancellationException
import miwu.miot.model.spec.SpecAtt.Property.Value
import miwu.miot.model.spec.SpecService
import miwu.support.api.WidgetObserver
import miwu.support.base.BaseMiwuWidget
import miwu.support.manager.MiotDeviceManager
import miwu.support.translate.TranslateHelper
import miwu.support.unit.ValueUnit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import java.util.logging.Level
import java.util.logging.Logger

abstract class MiwuWidget<T>() : BaseMiwuWidget<T>() {
    lateinit var translateHelper: TranslateHelper
    private val properties = CopyOnWriteArraySet<Pair<Int, Int>>()
    private val propertyValues = ConcurrentHashMap<Pair<Int, Int>, Any>()
    private val actions = CopyOnWriteArraySet<Pair<Int, Int>>()

    @Volatile
    private var _miotDeviceManager: MiotDeviceManager? = null
    private val miotDeviceManager: MiotDeviceManager
        get() = _miotDeviceManager ?: error("MiotDeviceManager not initialized")
    private val observers = CopyOnWriteArraySet<WidgetObserver<T>>()
    @Volatile
    private var currentValue: PublishedValue<T>? = null

    private class PublishedValue<T>(val value: T)

    protected val value get() = currentValue?.value
    // 完成规格绑定后再筛选，避免无效候选参与布局、轮询和空态判断。
    internal open val isAvailable: Boolean get() = true
    internal open val isActiveControl: Boolean get() = false

    override val siid get() = field.siid
    override val piid get() = field.piid
    override val aiid get() = field.aiid
    override val actionName get() = field.actionName
    override val serviceName get() = field.serviceName
    override val propertyName get() = field.propertyName
    override val description get() = field.desc
    override val serviceDescription get() = field.serviceDesc
    override val defaultValue get() = checkNotNull(defaultValueOrNull) { "$propertyName 未绑定枚举值" }
    override val valueRange get() = checkNotNull(valueRangeOrNull) { "$propertyName 没有可用范围" }
    override val valueStep get() = checkNotNull(valueStepOrNull) { "$propertyName 没有可用步长" }
    override val valueOriginUnit get() = field.valueOriginUnit
    override val valueUnit by lazy { ValueUnit.from(field.valueOriginUnit) }
    // 只翻译展示副本，命令匹配仍使用规格的原始 description 和 value。
    override val valueList: List<Value> by lazy {
        field.valueList.map { item ->
            item.copy().apply {
                descriptionTranslation = translateHelper.translateValue(propertyName, item.description, item.descriptionTranslation)
            }
        }
    }
    override val allowWrite get() = field.allowWrite
    override val allowRead get() = field.allowRead
    override val allowNotify get() = field.allowNotify
    override val deviceType get() = field.deviceType
    override val Icons get() = field.icons
    override val descriptionTranslation by lazy {
        val origin = description.ifBlank { propertyName.ifBlank { actionName } }
        if (defaultValueOrNull != null) translateHelper.translateValue(propertyName, origin, field.descTranslation)
        else translateHelper.translate(origin, field.descTranslation)
    }
    override val serviceDescriptionTranslation by lazy {
        translateHelper.translate(serviceDescription.ifBlank { serviceName }, field.serviceDescTranslation)
    }

    protected fun serviceLabel(service: SpecService) =
        translateHelper.translate(service.description.ifBlank { service.name }, service.descriptionTranslation)

    /**
     * 更新 Property
     *
     * @param value 要更新的数据
     *
     * @see [MiotDeviceManager.updateValue]
     */
    fun update(value: T) {
        miotDeviceManager.updateValue(siid, piid, value as Any)
    }

    /** 连续操作时基于已入队的目标值计算下一次写入。 */
    protected fun updateRelative(transform: (Any) -> Any?) {
        if (!allowWrite) return
        val current = value ?: return
        miotDeviceManager.updateRelative(siid, piid, current, transform)
    }

    /**
     * 指定 siid 和 piid 更新 Property
     *
     * @param siid siid
     * @param piid piid
     * @param value 要更新的数据
     *
     * @see [MiotDeviceManager.updateValue]
     */
    fun update(siid: Int, piid: Int, value: Any) {
        miotDeviceManager.updateValue(siid, piid, value)
    }

    /**
     * 执行 Action
     *
     * @param input Action 的输入
     *
     * @see [MiotDeviceManager.doAction]
     */
    fun action(vararg input: Any) {
        miotDeviceManager.doAction(siid, aiid, *input)
    }

    /**
     * 执行指定 Action
     *
     * @param siid siid
     * @param aiid aiid
     * @param input Action 的输入
     *
     * @see [MiotDeviceManager.doAction]
     */
    fun action(siid: Int, aiid: Int, vararg input: Any) {
        miotDeviceManager.doAction(siid, aiid, *input)
    }

    /** 一个 Wrapper 渲染失败时，其他订阅者和设备命令仍须继续。 */
    private inline fun notifyObservers(notify: (WidgetObserver<T>) -> Unit) {
        for (observer in observers) {
            try {
                notify(observer)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Logger.getLogger(javaClass.name).log(Level.WARNING, "组件回调失败", error)
            }
        }
    }

    protected fun publishValue(value: T) {
        currentValue = PublishedValue(value)
        notifyObservers { it.onUpdateValue(value) }
    }

    internal fun replayValue(observer: WidgetObserver<T>) {
        currentValue?.let { observer.onUpdateValue(it.value) }
        propertyValues.forEach { (key, value) ->
            if (key in properties) observer.onUpdateValue(key.first, key.second, value)
        }
    }

    protected open fun onBoundValue(value: Any) = publishValue(value as T)

    protected open fun onPropertyChanged(siid: Int, piid: Int, value: Any) = Unit

    protected open fun onActionCompleted(siid: Int, aiid: Int, output: Any?) = Unit

    internal open fun propertyKeys(): Set<Pair<Int, Int>> = buildSet {
        addAll(properties)
        if (allowRead && piid >= 0) add(siid to piid)
    }

    internal open fun dispatchProperty(siid: Int, piid: Int, value: Any) {
        // 同一属性可能被多个组件先后订阅，每个组件独立判断首次值。
        val key = siid to piid
        val primary = this.siid == siid && this.piid == piid
        val registered = key in properties
        if (!primary && !registered) return
        if (propertyValues.put(key, value) == value) return
        onPropertyChanged(siid, piid, value)
        if (primary && allowRead) onBoundValue(value)
        if (registered) notifyObservers { it.onUpdateValue(siid, piid, value) }
    }

    internal open fun dispatchAction(siid: Int, aiid: Int, output: Any?) {
        if ((this.siid != siid || this.aiid != aiid) && siid to aiid !in actions) return
        onActionCompleted(siid, aiid, output)
        notifyObservers { it.onActionCallback(siid, aiid, output) }
    }
    /**
     * 注册 Property，使得可以监听 Property 的变化
     *
     * @param siid siid
     * @param piid piid
     */
    fun registerProperty(siid: Int, piid: Int) {
        val key = siid to piid
        if (!properties.add(key)) return
        propertyValues[key]?.let { value ->
            onPropertyChanged(siid, piid, value)
            notifyObservers { it.onUpdateValue(siid, piid, value) }
        }
    }

    /**
     * 注册 Action, 可以获取 Action 的回调
     *
     * @param siid siid
     * @param aiid aiid
     */
    fun registerAction(siid: Int, aiid: Int) {
        actions.add(siid to aiid)
    }

    /**
     * 绑定 [MiotDeviceManager]
     *
     * @param manager [MiotDeviceManager]
     */
    open fun bind(manager: MiotDeviceManager) {
        _miotDeviceManager = manager
    }

    internal open fun initialize() = init()

    /**
     * 添加 Observer
     *
     * @param observer 观察者
     */
    fun addObserver(observer: WidgetObserver<T>) {
        observers.add(observer)
    }

    internal fun removeObserver(observer: WidgetObserver<T>) {
        observers.remove(observer)
    }

    /**
     * 回收该 Widget
     */
    open fun recycler() {
        _miotDeviceManager = null
        observers.clear()
        currentValue = null
        propertyValues.clear()
        properties.clear()
        actions.clear()
    }
}
