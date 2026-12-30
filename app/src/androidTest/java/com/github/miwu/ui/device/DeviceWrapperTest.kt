package com.github.miwu.ui.device

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.view.ContextThemeWrapper
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.FutureTask
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import miwu.android.R
import miwu.android.icon.generated.icon.AndroidIcons
import miwu.android.translate.AndroidTranslateHelper
import miwu.android.wrapper.base.ViewMiwuWrapper
import miwu.android.wrapper.common.ApplianceReadingWrapper
import miwu.android.wrapper.common.IntSeekbarWrapper
import miwu.android.wrapper.common.ModeButtonWrapper
import miwu.android.wrapper.common.NumberValueControllerWrapper
import miwu.android.wrapper.common.SwitchBarWrapper
import miwu.android.wrapper.common.SwitchButtonWrapper
import miwu.android.wrapper.fan.FanLevelControllerWrapper
import miwu.android.wrapper.media.MediaMuteWrapper
import miwu.android.wrapper.media.MediaVolumeWrapper
import miwu.miot.model.spec.SpecAtt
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
    fun lightSwitchReflectsEachClickWithTheDeviceManager() {
        val urn = "urn:miot-spec-v2:device:light:0000A001:test-1:1"
        val service = SpecAtt.Service(
            description = "灯", iid = 2, type = "urn:miot-spec-v2:service:light:00007802",
            properties = listOf(property(1, "on:00000006", "开关", "bool")),
        )
        withMockDevice(urn, service) { light, context ->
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
        val controls = buildList { manager.layout.ControlPanel { add(it.propertyName) } }
        assertEquals(listOf("target-temperature", "fan-level"), controls)
        power.onUpdateValue(false)
        assertEquals(View.GONE, power.view.findViewById<View>(R.id.sub_title).visibility)
        val slider = fan.view.findViewById<SeekBar>(R.id.seekbar)
        val auto = fan.view.findViewById<TextView>(R.id.auto)
        val width = View.MeasureSpec.makeMeasureSpec(374, View.MeasureSpec.EXACTLY)
        val height = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        fan.view.measure(width, height)
        target.view.measure(width, height)
        fan.view.layout(0, 0, fan.view.measuredWidth, fan.view.measuredHeight)
        assertEquals("AUTO", auto.text)
        assertEquals(0, auto.left)
        assertEquals(fan.view.width, slider.width)
        assertEquals(target.view.findViewById<View>(R.id.up).measuredWidth, auto.measuredWidth)
        assertEquals(slider.measuredHeight, auto.measuredHeight)
        assertEquals(target.view.measuredHeight, slider.measuredHeight)
        assertEquals("风速", slider.contentDescription)
        assertEquals("风速 · 自动", auto.contentDescription)
        assertFalse(auto.isEnabled)
        assertFalse(slider.isEnabled)
        fan.onUpdateValue(0)
        assertTrue(auto.isSelected)
        assertTrue(slider.isEnabled)
        fan.onUpdateValue(3)
        assertFalse(auto.isSelected)
        fan.recycler()
        assertFalse(auto.hasOnClickListeners())
        fan.init()
        assertTrue(auto.hasOnClickListeners())
        val number = target.view.findViewById<TextView>(R.id.num)
        assertEquals(View.GONE, target.view.findViewById<View>(R.id.desc).visibility)
        for ((value, text) in listOf(20.5 to "20.5°", 24.0 to "24°")) {
            target.onUpdateValue(value)
            target.view.measure(width, height)
            target.view.layout(0, 0, target.view.measuredWidth, target.view.measuredHeight)
            assertEquals(text, number.text)
            assertEquals("温度 $text", number.contentDescription)
            val bounds = Rect()
            number.paint.getTextBounds(text, 0, text.length, bounds)
            assertEquals(target.view.height / 2f, number.y + number.baseline + bounds.exactCenterY(), 1f)
        }
        assertEquals("调低目标温度", target.view.findViewById<View>(R.id.down).contentDescription)
        assertEquals("调高目标温度", target.view.findViewById<View>(R.id.up).contentDescription)
        wrappers.forEach { it.recycler() }
    }

    @Test
    fun humidifierKeepsThreeDpGapAndLowersTheValueAndLabelTogether() = onMain {
        val wrappers = render("humidifier:0000A00E:zjcskj-v1:1", "humidifier:00007818", listOf(
            property(5, "target-humidity:00000022", "目标湿度", "uint8").copy(
                unit = "percentage", valueRange = listOf(40, 90, 5),
            ),
        ))
        val target = wrappers.filterIsInstance<NumberValueControllerWrapper>().single()
        target.onUpdateValue(55)
        val view = target.view
        view.measure(
            View.MeasureSpec.makeMeasureSpec(374, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        val number = view.findViewById<TextView>(R.id.num)
        val label = target.view.findViewById<TextView>(R.id.desc)
        assertEquals(View.VISIBLE, label.visibility)
        assertEquals("湿度", label.text)
        assertEquals("55%", number.text)
        assertEquals("调高目标湿度", view.findViewById<View>(R.id.up).contentDescription)
        fun bounds(text: TextView) = Rect().apply {
            text.paint.getTextBounds(text.text.toString(), 0, text.length(), this)
            offset(0, text.y.toInt() + text.baseline)
        }
        val gap = (3 * view.resources.displayMetrics.density).roundToInt()
        assertEquals(gap, bounds(label).top - bounds(number).bottom)
        assertTrue((bounds(label).bottom + bounds(number).top) / 2 > view.height / 2)
        target.onUpdateValue(60)
        assertEquals(gap, bounds(label).top - bounds(number).bottom)
        wrappers.forEach { it.recycler() }
    }

    @Test
    fun fanIconStaysAlignedAcrossTrackWidthsAndLevelCounts() = onMain {
        val speed = property(1, "fan-level:00000016", "风速", "uint8")
        val levels = (1..5).map { SpecAtt.Property.Value("Level$it", it) }
        val wrappers = render("fan:0000A005:test-1:1", "fan:00007808", listOf(
            speed.copy(valueList = levels),
            speed.copy(iid = 2, valueList = levels.take(3) + SpecAtt.Property.Value("Auto", 0)),
            speed.copy(iid = 3, valueRange = listOf(1, 100, 1)),
        ))
        val icons = wrappers.filterIsInstance<FanLevelControllerWrapper>().map { fan ->
            fan.onUpdateValue(1)
            val slider = fan.view.findViewById<SeekBar>(R.id.seekbar)
            val dp = slider.resources.displayMetrics.density
            fan.view.measure(
                View.MeasureSpec.makeMeasureSpec((187 * dp).roundToInt(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            fan.view.layout(0, 0, fan.view.measuredWidth, fan.view.measuredHeight)
            val bitmap = Bitmap.createBitmap(slider.width, slider.height, Bitmap.Config.ARGB_8888)
            slider.draw(Canvas(bitmap))
            val columns = (0 until slider.width).filter { x ->
                (0 until slider.height).any { y ->
                    val pixel = bitmap.getPixel(x, y)
                    Color.blue(pixel) - Color.red(pixel) > 100
                }
            }
            bitmap.recycle()
            assertEquals(25f * dp, (columns.first() + columns.last() + 1) / 2f, 2f)
            columns
        }
        assertEquals(3, icons.size)
        assertEquals(1, icons.distinct().size)
        wrappers.forEach { it.recycler() }
    }

    @Test
    fun fanAutoTurnsBlueAndDimsTheLastManualLevel() = onMain {
        val speed = property(1, "fan-level:00000016", "风速", "uint8").copy(
            valueList = listOf("Auto", "Low", "Medium", "High").mapIndexed { i, name ->
                SpecAtt.Property.Value(name, i)
            },
        )
        val fan = render("fan:0000A005:test-1:1", "fan:00007808", listOf(speed))
            .single() as FanLevelControllerWrapper
        val view = fan.view
        val auto = view.findViewById<TextView>(R.id.auto)
        val height = view.resources.getDimensionPixelSize(R.dimen.miot_control_height)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(3 * height, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val blue = view.context.getColor(R.color.highlight)
        val gray = view.context.getColor(R.color.gray)
        val levelWidth = (view.width - auto.width) / 3
        fun checkColors(level: Int, automatic: Boolean) {
            fan.onUpdateValue(level)
            view.draw(canvas)
            val button = bitmap.getPixel(auto.width / 2, height / 10)
            fun slot(index: Int) = bitmap.getPixel(auto.width + index * levelWidth + levelWidth / 2, height / 2)
            assertEquals(if (automatic) blue else Color.WHITE, button)
            assertEquals(if (automatic) Color.WHITE else blue, auto.currentTextColor)
            assertEquals(slot(0), slot(1))
            assertEquals(gray, slot(2))
            if (automatic) {
                val contrast = ColorUtils.calculateContrast(slot(1), gray)
                assertTrue(contrast > 1.0 && contrast < ColorUtils.calculateContrast(Color.WHITE, gray))
            } else {
                assertEquals(Color.WHITE, slot(1))
            }
        }
        checkColors(2, automatic = false)
        checkColors(0, automatic = true)
        checkColors(2, automatic = false)
        bitmap.recycle()
        fan.recycler()
    }

    @Test
    fun fanDividersOnlyCoverTheMiddleThirdOfTheTrack() = onMain {
        val speed = property(1, "fan-level:00000016", "风速", "uint8").copy(
            valueList = (1..3).map { SpecAtt.Property.Value("Level$it", it) },
        )
        val fan = render("fan:0000A005:test-1:1", "fan:00007808", listOf(speed))
            .single() as FanLevelControllerWrapper
        fan.onUpdateValue(3)
        val slider = fan.view.findViewById<SeekBar>(R.id.seekbar)
        val height = slider.resources.getDimensionPixelSize(R.dimen.miot_control_height)
        slider.layout(0, 0, 3 * height, height)
        val bitmap = Bitmap.createBitmap(slider.width, height, Bitmap.Config.ARGB_8888)
        slider.draw(Canvas(bitmap))
        for (x in listOf(height, 2 * height)) {
            val fill = bitmap.getPixel(x, height / 6)
            val divider = (0 until height).filter { y -> bitmap.getPixel(x, y) != fill }
            assertEquals(height / 3f, divider.first().toFloat(), 1f)
            assertEquals(2 * height / 3f, divider.last() + 1f, 1f)
        }
        bitmap.recycle()
        fan.recycler()
    }

    @Test
    fun fanSliderSnapsToManualLevelsAndRestoresTheLastOneAfterAuto() {
        val speeds = property(3, "fan-level:00000016", "风速", "uint8").copy(
            valueList = listOf(
                SpecAtt.Property.Value("Auto", 9), SpecAtt.Property.Value("Low", 0),
                SpecAtt.Property.Value("Medium", 3), SpecAtt.Property.Value("High", 7),
            ),
        )
        val service = SpecAtt.Service(
            description = "风扇", iid = 2, type = "urn:miot-spec-v2:service:fan:00007808",
            properties = listOf(speeds),
        )
        withMockDevice("urn:miot-spec-v2:device:fan:0000A005:test-1:1", service) { device, context ->
            val fan = buildList {
                device.layout.ControlPanel { add(WrapperRegistry.create(context, it)) }
            }.single() as FanLevelControllerWrapper
            fan.init()
            val slider = fan.view.findViewById<SeekBar>(R.id.seekbar)
            val auto = fan.view.findViewById<View>(R.id.auto)
            val dp = slider.resources.displayMetrics.density
            fan.view.measure(
                View.MeasureSpec.makeMeasureSpec((187 * dp).roundToInt(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            fan.view.layout(0, 0, fan.view.measuredWidth, fan.view.measuredHeight)
            val middle = (auto.width + slider.width) / 2f
            val last = slider.width - slider.paddingRight.toFloat()
            fun touch(action: Int, x: Float) {
                val event = MotionEvent.obtain(0L, 0L, action, x, slider.height / 2f, 0)
                try {
                    fan.view.dispatchTouchEvent(event)
                } finally {
                    event.recycle()
                }
            }
            assertEquals(2, slider.max)
            assertTrue(auto.isSelected)
            val firstCell = auto.width / 2f
            touch(MotionEvent.ACTION_DOWN, firstCell)
            assertTrue(auto.isPressed)
            touch(MotionEvent.ACTION_CANCEL, firstCell)
            assertTrue(auto.isSelected)
            touch(MotionEvent.ACTION_DOWN, middle)
            touch(MotionEvent.ACTION_UP, middle)
            assertEquals(1, slider.progress)
            assertFalse(auto.isSelected)
            assertTrue(auto.performClick())
            assertTrue(auto.isSelected)
            assertEquals(1, slider.progress)
            touch(MotionEvent.ACTION_DOWN, middle)
            touch(MotionEvent.ACTION_MOVE, last)
            assertEquals(2, slider.progress)
            touch(MotionEvent.ACTION_CANCEL, last)
            assertTrue(auto.isSelected)
            assertEquals(1, slider.progress)
            assertTrue(auto.performClick())
            assertFalse(auto.isSelected)
            assertEquals(1, slider.progress)
            touch(MotionEvent.ACTION_DOWN, middle)
            touch(MotionEvent.ACTION_MOVE, firstCell)
            touch(MotionEvent.ACTION_UP, firstCell)
            assertEquals(0, slider.progress)
            assertFalse(auto.isSelected)
            fan.recycler()
        }
    }

    @Test
    fun fanSliderRespectsRangesAndReadOnlyLevels() = onMain {
        val range = property(2, "fan-level:00000016", "风速", "uint8").copy(valueRange = listOf(1, 100, 1))
        val readOnly = range.copy(iid = 3, valueRange = null, access = listOf("read"),
            valueList = listOf(SpecAtt.Property.Value("Low", 1), SpecAtt.Property.Value("High", 3)))
        val stepped = range.copy(iid = 4, valueRange = listOf(10, 54, 10))
        val wrappers = render("fan:0000A005:test-1:1", "fan:00007808", listOf(range, readOnly, stepped))
        val fans = wrappers.filterIsInstance<FanLevelControllerWrapper>()
        val sliders = fans.map { it.view.findViewById<SeekBar>(R.id.seekbar) }
        fans[0].onUpdateValue(36)
        fans[1].onUpdateValue(3)
        fans[2].onUpdateValue(40)
        assertEquals(listOf(99, 1, 4), sliders.map { it.max })
        assertEquals(listOf(35, 1, 3), sliders.map { it.progress })
        assertEquals(listOf(true, false, true), sliders.map { it.isEnabled })
        for (fan in fans) {
            assertEquals(View.GONE, fan.view.findViewById<View>(R.id.auto).visibility)
            fan.view.measure(
                View.MeasureSpec.makeMeasureSpec(374, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            val cardHeight = fan.view.resources.getDimensionPixelSize(R.dimen.miot_control_height)
            assertEquals(cardHeight, fan.view.measuredHeight)
        }
        capture("fan-ranges", fans.map { it.view })
        wrappers.forEach { it.recycler() }
    }

    @Test
    fun fanUsesFineSpeedAndKeepsOscillationIndependentOfWindMode() {
        val service = SpecAtt.Service(
            description = "Fan", iid = 2, type = "urn:miot-spec-v2:service:fan:00007808",
            properties = listOf(
                property(2, "fan-level:00000016", "Fan Level", "uint8").copy(
                    valueList = (1..4).map { SpecAtt.Property.Value("Level$it", it) },
                ),
                property(3, "mode:00000008", "Mode", "uint8").copy(
                    valueList = listOf(SpecAtt.Property.Value("Straight Wind", 0), SpecAtt.Property.Value("Natural Wind", 1)),
                ),
                property(4, "horizontal-swing:00000017", "Horizontal Swing", "bool"),
                property(10, "speed-level:00000023", "Speed Level", "uint8").copy(valueRange = listOf(1, 100, 1)),
            ),
        )
        withMockDevice("urn:miot-spec-v2:device:fan:0000A005:dmaker-p10:2", service) { device, context ->
            val wrappers = buildList {
                device.layout.Body { add(checkNotNull(WrapperRegistry.create(context, it))) }
                device.layout.ControlPanel { add(checkNotNull(WrapperRegistry.create(context, it))) }
            }
            wrappers.forEach { it.init() }
            try {
                val fan = wrappers.filterIsInstance<FanLevelControllerWrapper>().single()
                val slider = fan.view.findViewById<SeekBar>(R.id.seekbar)
                assertEquals(99, slider.max)
                assertEquals(59, slider.progress)
                assertEquals(View.GONE, fan.view.findViewById<View>(R.id.auto).visibility)
                val swing = wrappers.filterIsInstance<SwitchButtonWrapper>().single().onClickView
                val modes = wrappers.filterIsInstance<ModeButtonWrapper>()
                val natural = modes.single { it.descriptionTranslation == "自然风" }.onClickView
                assertTrue(natural.performClick())
                assertTrue(swing.performClick())
                assertTrue(natural.isSelected && swing.isSelected)
                assertEquals(1, modes.count { it.onClickView.isSelected })
                assertEquals(59, slider.progress)
            } finally {
                wrappers.forEach { it.recycler() }
            }
        }
    }

    @Test
    fun projectorBrightnessSnapsToStepsAndRestoresAfterCancel() {
        val brightness = property(1, "brightness:0000000D", "Brightness", "uint8").copy(
            valueRange = listOf(10, 100, 10), unit = "percentage",
        )
        val service = SpecAtt.Service(
            description = "Projector", iid = 2, type = "urn:miot-spec-v2:service:projector:00007840",
            properties = listOf(brightness),
        )
        withMockDevice("urn:miot-spec-v2:device:projector:0000A02C:dangb-dbs9um:1:0000D0EB", service) { device, context ->
            val wrapper = buildList {
                device.layout.ControlPanel { add(WrapperRegistry.create(context, it)) }
            }.single() as IntSeekbarWrapper
            wrapper.init()
            try {
                val slider = wrapper.view.findViewById<SeekBar>(R.id.seekbar)
                slider.layout(0, 0, 360, 120)
                fun touch(action: Int, x: Float) {
                    val event = MotionEvent.obtain(0L, 0L, action, x, 60f, 0)
                    try {
                        slider.dispatchTouchEvent(event)
                    } finally {
                        event.recycle()
                    }
                }
                assertEquals(10, slider.keyProgressIncrement)
                assertEquals(10, slider.progress)
                for (end in listOf(MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP)) {
                    touch(MotionEvent.ACTION_DOWN, 20f)
                    touch(MotionEvent.ACTION_MOVE, 148f)
                    assertEquals(40, slider.progress)
                    touch(end, 148f)
                    assertEquals(if (end == MotionEvent.ACTION_CANCEL) 10 else 40, slider.progress)
                }
            } finally {
                wrapper.recycler()
            }
        }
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
