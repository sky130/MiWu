package miwu.widget

import java.lang.reflect.Proxy
import kotlinx.coroutines.flow.MutableStateFlow
import miwu.icon.Icons
import miwu.icon.NoneIcon
import miwu.miot.model.spec.SpecAtt
import miwu.support.MiwuWidget
import miwu.support.layout.MiwuWidgetLayout
import miwu.support.manager.MiotDeviceManager
import miwu.support.manager.WidgetLoader
import miwu.support.mock.MockMiotDevice
import miwu.support.translate.TranslateHelper

/** 按生产注册表和页面加载顺序绑定，不连接真实设备。 */
internal fun loadDeviceWidgets(spec: SpecAtt): List<MiwuWidget<*>> {
    val device = MockMiotDevice("test", "test", "test", spec.type).copy(specType = spec.type)
    val manager = object : MiotDeviceManager() {
        override val state = MutableStateFlow<State>(State.Idle)
        override val layout = MiwuWidgetLayout()
        override fun init() = Unit
        override fun stop() = Unit
        override fun updateValue(siid: Int, piid: Int, value: Any) = error("未预期的写入 $siid/$piid")
        override fun doAction(siid: Int, aiid: Int, vararg input: Any) = error("未预期的动作 $siid/$aiid")
    }
    val icons = Proxy.newProxyInstance(Icons::class.java.classLoader, arrayOf(Icons::class.java)) { _, _, _ ->
        NoneIcon
    } as Icons
    val translator = object : TranslateHelper {
        override fun translate(origin: String) = origin
    }
    return WidgetLoader(device, manager, manager.layout, icons, translator).loadWidgets(spec).map {
        it.bind()
        it.widget
    }
}
