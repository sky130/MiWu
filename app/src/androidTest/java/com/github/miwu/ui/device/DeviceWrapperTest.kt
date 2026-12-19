package com.github.miwu.ui.device

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.FutureTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import miwu.android.R
import miwu.android.icon.generated.icon.AndroidIcons
import miwu.android.translate.AndroidTranslateHelper
import miwu.android.wrapper.base.ViewMiwuWrapper
import miwu.android.wrapper.common.ApplianceReadingWrapper
import miwu.android.wrapper.common.NumberValueControllerWrapper
import miwu.android.wrapper.common.SwitchBarWrapper
import miwu.android.wrapper.fan.FanLevelControllerWrapper
import miwu.android.wrapper.media.MediaMuteWrapper
import miwu.android.wrapper.media.MediaVolumeWrapper
import miwu.dispatchers.DispatcherModule
import miwu.miot.impl.provider.MiotSpecAttrProviderImpl
import miwu.miot.model.spec.SpecAtt
import miwu.support.api.Cache
import miwu.support.generated.wrapper.WrapperRegistry
import miwu.support.layout.MiwuWidgetLayout
import miwu.support.manager.MiotDeviceManager
import miwu.support.manager.WidgetLoader
import miwu.support.mock.MockMiotDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceWrapperTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val manager = object : MiotDeviceManager() {
        override val layout = MiwuWidgetLayout()
        override val state = MutableStateFlow<State>(State.Idle)
        override fun init() = Unit
        override fun stop() = Unit
        override fun updateValue(siid: Int, piid: Int, value: Any) = error("渲染时不应写入")
        override fun doAction(siid: Int, aiid: Int, vararg input: Any) = error("渲染时不应执行动作")
    }
    private val translator = AndroidTranslateHelper

    @Test
    fun lightSwitchReflectsEachClickWithTheDeviceManager() = runBlocking {
        val urn = "urn:miot-spec-v2:device:light:0000A001:test-1:1"
        val service = SpecAtt.Service(
            description = "灯", iid = 2, type = "urn:miot-spec-v2:service:light:00007802",
            properties = listOf(property(1, "on:00000006", "开关", "bool")),
        )
        val cache = object : Cache {
            override suspend fun getSpecAtt(urn: String) = SpecAtt("灯", listOf(service), urn)
            override suspend fun getLanguageMap(urn: String) = emptyMap<String, String>()
            override suspend fun putSpecAtt(urn: String, specAtt: SpecAtt) = Unit
            override suspend fun putLanguageMap(urn: String, map: Map<String, String>) = Unit
        }
        val dispatchers = DispatcherModule()
        val light = requireNotNull(MiotDeviceManager.build(
            miot = null,
            specAttrProvider = MiotSpecAttrProviderImpl(Dispatchers.IO),
            device = MockMiotDevice("灯", "mock-light", "test.light", urn),
            icons = AndroidIcons,
            cache = cache,
            translateHelper = translator,
            uiDispatcher = dispatchers.dispatcherMain(),
            workDispatcher = dispatchers.dispatcherIO(),
        ))
        try {
            light.init()
            withTimeout(5_000) { light.connection.first { it == MiotDeviceManager.Connection.Online } }
            onMain {
                val context = ContextThemeWrapper(instrumentation.targetContext, androidx.appcompat.R.style.Theme_AppCompat)
                val wrappers = buildList {
                    light.layout.HeaderPanel { add(WrapperRegistry.create(context, it)) }
                }
                val wrapper = wrappers.single() as SwitchBarWrapper
                wrapper.init()
                val title = wrapper.view.findViewById<TextView>(R.id.title)
                assertEquals(View.GONE, wrapper.view.findViewById<View>(R.id.sub_title).visibility)
                assertEquals("开启", title.text)
                assertTrue(wrapper.view.performClick())
                assertEquals("关闭", title.text)
                capture("light-on", listOf(wrapper.view))
                assertTrue(wrapper.view.performClick())
                assertEquals("开启", title.text)
                capture("light-off", listOf(wrapper.view))
                wrapper.recycler()
            }
        } finally {
            light.stop()
        }
    }

    @Test
    fun thermostatDistinguishesAutomaticFanSpeedAndTargetTemperature() = onMain {
        val wrappers = render("thermostat:0000A031:linp-th113:1", "thermostat:0000780A", listOf(
            property(1, "on:00000006", "电源开关", "bool"),
            property(3, "fan-level:00000016", "风机档位", "uint8").copy(
                valueList = listOf(SpecAtt.Property.Value("Auto", 0), SpecAtt.Property.Value("High", 3)),
            ),
            property(5, "target-temperature:00000021", "", "float").copy(
                unit = "celsius", valueRange = listOf(5, 35, 0.5),
            ),
        ))
        val power = wrappers.filterIsInstance<SwitchBarWrapper>().single()
        val fan = wrappers.filterIsInstance<FanLevelControllerWrapper>().single()
        val target = wrappers.filterIsInstance<NumberValueControllerWrapper>().single()
        power.onUpdateValue(false)
        assertEquals(View.GONE, power.view.findViewById<View>(R.id.sub_title).visibility)
        fan.onUpdateValue(0)
        assertEquals("自动", fan.view.findViewById<TextView>(R.id.num).text)
        assertEquals("风速", fan.view.findViewById<TextView>(R.id.desc).text)
        target.onUpdateValue(20.5)
        assertEquals("20.5°", target.view.findViewById<TextView>(R.id.num).text)
        assertEquals("目标温度", target.view.findViewById<TextView>(R.id.desc).text)
        assertEquals("调高目标温度", target.view.findViewById<View>(R.id.up).contentDescription)
        wrappers.forEach { it.recycler() }
    }

    @Test
    fun speakerWaitsForReadbackAndRendersVolumeWithoutWriting() = onMain {
        val wrappers = render("speaker:0000A015:xiaomi-qh2p:1", "speaker:0000781C", listOf(
            property(2, "mute:00000040", "静音", "bool"),
            property(1, "volume:00000013", "音量", "uint8").copy(valueRange = listOf(4, 100, 1)),
        ))
        val mute = wrappers.first() as MediaMuteWrapper
        val volume = wrappers.last() as MediaVolumeWrapper
        assertFalse(mute.view.isEnabled)
        val slider = volume.view.findViewById<android.widget.SeekBar>(R.id.seekbar)
        assertFalse(slider.isEnabled)
        mute.onUpdateValue(true)
        volume.onUpdateValue(55)
        assertEquals(55, slider.progress)
        assertTrue(slider.isEnabled)
        assertEquals("已开启", mute.view.findViewById<TextView>(R.id.sub_title).text)
        capture("speaker", wrappers.map { it.view })
        wrappers.forEach { it.recycler() }
    }

    @Test
    fun washerShowsStatusAndTimeWithoutInteractiveControls() = onMain {
        val wrappers = render("washer:0000A01F:mibx5-f30vn:1", "washer:00007834", listOf(
            property(2, "status:00000007", "运行状态", "uint8").copy(
                access = listOf("read", "notify"), valueList = listOf(SpecAtt.Property.Value("洗涤中", 3)),
            ),
            property(10, "left-time:0000003C", "剩余时间", "uint16").copy(access = listOf("read", "notify"), unit = "minutes"),
        ))
        assertEquals(2, wrappers.size)
        wrappers.zip(listOf("洗涤中", "36")).forEach { (wrapper, text) ->
            (wrapper as ApplianceReadingWrapper).onUpdateValue(text)
            assertFalse(wrapper.view.isClickable)
            assertEquals(text, wrapper.view.findViewById<TextView>(R.id.value).text)
        }
        assertEquals("min", wrappers.last().view.findViewById<TextView>(R.id.unit).text)
        capture("washer", wrappers.map { it.view })
        wrappers.forEach { it.recycler() }
    }

    private fun property(id: Int, type: String, label: String, format: String) = SpecAtt.Property(
        listOf("read", "write"), label, format, iid = id, type = "urn:miot-spec-v2:property:$type",
    )

    private fun render(type: String, service: String, properties: List<SpecAtt.Property>): List<ViewMiwuWrapper<*>> {
        val context = ContextThemeWrapper(instrumentation.targetContext, androidx.appcompat.R.style.Theme_AppCompat)
        val urn = "urn:miot-spec-v2:device:$type"
        val device = MockMiotDevice("test", "test", "test", urn).copy(specType = urn)
        val spec = SpecAtt("test", listOf(SpecAtt.Service(
            description = service, iid = 2, properties = properties, type = "urn:miot-spec-v2:service:$service",
        )), urn).apply { initVariable() }
        return WidgetLoader(device, manager, manager.layout, AndroidIcons, translator).loadWidgets(spec).map {
            it.bind()
            checkNotNull(WrapperRegistry.create(context, it.widget)).apply { init() }
        }
    }

    private fun onMain(block: () -> Unit) {
        val task = FutureTask(block)
        instrumentation.runOnMainSync(task)
        task.get()
    }

    private fun capture(name: String, views: List<View>) {
        if (InstrumentationRegistry.getArguments().getString("capture") != "true") return
        val context = views.first().context
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(48, 0, 48, 0)
        }
        for (view in views) root.addView(view, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10 })
        val size = View.MeasureSpec.makeMeasureSpec(454, View.MeasureSpec.EXACTLY)
        root.measure(size, size)
        root.layout(0, 0, 454, 454)
        val bitmap = Bitmap.createBitmap(454, 454, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        root.draw(canvas)
        root.removeAllViews()
        File(context.cacheDir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
