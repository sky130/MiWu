package miwu.widget

import java.lang.reflect.Proxy
import kotlinx.coroutines.flow.MutableStateFlow
import miwu.annotation.LayoutBindingKind.PROPERTY
import miwu.icon.Icons
import miwu.icon.NoneIcon
import miwu.miot.model.spec.SpecAtt
import miwu.support.MiwuLayout
import miwu.support.MiwuWidget
import miwu.support.MiwuWrapper
import miwu.support.api.WidgetObserver
import miwu.support.layout.LayoutChildBinding
import miwu.support.layout.MiwuWidgetLayout
import miwu.support.manager.MiotDeviceManager
import miwu.support.manager.WidgetLoader
import miwu.support.mock.MockMiotDevice
import miwu.support.translate.TranslateHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceControlTest {
    private val manager = RecordingManager()

    @Test
    fun incompatibleControlsDoNotPreventOtherDeviceControlsFromLoading() {
        val missingRange = property("brightness", 2)
        val invalidRange = property("color-temperature", 3).copy(valueRange = listOf(5000, 2000, 100))
        val wrongFormat = property("on", 4).copy(format = "string")
        val power = property("on", 5).copy(format = "bool")
        val widgets = load(service("light", 2, listOf(missingRange, invalidRange, wrongFormat, power)))
        val control = widgets.single() as SwitchBar
        control.toggle()
        control.dispatchProperty(2, 5, "bad")
        assertFalse(control.canToggle)
        control.dispatchProperty(2, 5, true)
        assertTrue(manager.writes.isEmpty())
        control.toggle()
        assertEquals(listOf(Triple(2, 5, false)), manager.writes)
    }

    @Test
    fun seekbarAlignsToItsOwnRangeAndRestoresUpdatesAfterDragging() {
        val brightness = property("brightness", 2).copy(valueRange = listOf(1L, 101L, 5L))
        val slider = load(service("light", 4, listOf(brightness))).single() as IntSeekbar
        val primary = mutableListOf<Int>()
        val extra = mutableListOf<Any>()
        val wrapper = object : MiwuWrapper<Int>(slider) {
            override fun initWrapper() = Unit
            override fun onUpdateValue(value: Int) { primary.add(value) }
            override fun onUpdateValue(siid: Int, piid: Int, value: Any) { extra.add(value) }
        }
        slider.registerProperty(4, 3)
        wrapper.init()
        wrapper.stopUpdate()
        slider.dispatchProperty(4, 2, 6L)
        slider.dispatchProperty(4, 2, 11L)
        slider.dispatchProperty(4, 3, true)
        assertTrue(primary.isEmpty())
        wrapper.continueUpdate()
        wrapper.continueUpdate()
        assertEquals(listOf(11), primary)
        assertEquals(listOf(true), extra)
        slider.setProgress(12)
        slider.setProgress(24)
        assertEquals(listOf(Triple(4, 2, 26)), manager.writes)
        wrapper.recycler()
    }

    @Test
    fun readOnlyButtonsAndUnknownTemperaturesCannotWrite() {
        val temperature = property("target-temperature", 2).copy(format = "float", valueRange = listOf(16, 30, 0.5))
        val mode = property("mode", 3, 1 to "Auto").copy(access = listOf("read"))
        val power = property("on", 4).copy(format = "bool", access = listOf("read"))
        val widgets = load(service("air-conditioner", 2, listOf(temperature, mode, power)))
        val control = widgets.filterIsInstance<NumberValueController>().single()
        control.increase()
        control.dispatchProperty(2, 2, "bad")
        control.decrease()
        val button = widgets.filterIsInstance<SwitchButton>().single()
        button.dispatchProperty(2, 4, false)
        button.toggle()
        widgets.filterIsInstance<ModeButton>().single().select()
        assertTrue(manager.writes.isEmpty())
        control.dispatchProperty(2, 2, 29.5)
        control.increase()
        control.dispatchProperty(2, 2, 30)
        control.increase()
        assertEquals(listOf(Triple(2, 2, 30.0)), manager.writes)
    }

    @Test
    fun fanOnlyWritesOnExplicitChangesAndSkipsMissingLevels() {
        val levels = property("fan-level", 2, 5 to "High", 1 to "Low", 3 to "Medium")
        val controller = load(service("fan", 7, listOf(levels))).single() as FanLevelController
        controller.increase()
        controller.dispatchProperty(7, 2, 1)
        assertEquals(1, controller.replayed())
        assertEquals(5, controller.maxLevel)
        controller.decrease()
        assertTrue(manager.writes.isEmpty())
        controller.increase()
        controller.dispatchProperty(7, 2, 5)
        controller.increase()
        controller.decrease()
        assertEquals(listOf(Triple(7, 2, 3), Triple(7, 2, 3)), manager.writes)
    }

    @Test
    fun fanSliderSelectsDeclaredValuesAndIgnoresDuplicatesAndReadOnlyControls() {
        val levels = property("fan-level", 6, 7 to "High", 0 to "Auto", 2 to "Low", 2 to "Low")
        val readOnly = levels.copy(iid = 9, access = listOf("read"))
        val (fan, locked) = load(service("fan", 4, listOf(levels, readOnly))).filterIsInstance<FanLevelController>()
        assertEquals(listOf(7, 0, 2), fan.options.map { it.value })
        assertEquals(0, fan.automatic)
        assertEquals(1, fan.lastManualIndex)
        assertEquals(2, fan.manualLevel(0))
        assertEquals(7, fan.manualLevel(1))
        assertNull(fan.manualIndex(0))
        assertNull(fan.manualLevel(2))
        fan.select(7)
        fan.dispatchProperty(4, 6, 0)
        fan.select(0)
        fan.select(1)
        locked.dispatchProperty(4, 9, 0)
        locked.select(7)
        assertTrue(manager.writes.isEmpty())
        fan.select(7)
        assertEquals(listOf(Triple(4, 6, 7)), manager.writes)
    }

    @Test
    fun fanSliderDoesNotAssumeZeroIsAutomatic() {
        val gear = property("fan-level", 2, 0 to "Level1", 1 to "Level2")
        val auto = property("fan-level", 4, 0 to "Low", 9 to "Auto", 5 to "High")
        val (manual, mixed) = load(service("fan", 2, listOf(gear, auto))).filterIsInstance<FanLevelController>()
        assertNull(manual.automatic)
        assertEquals(0, manual.manualLevel(0))
        assertEquals(9, mixed.automatic)
        assertEquals(1, mixed.manualIndex(5))
        mixed.dispatchProperty(2, 4, 0)
        mixed.select(9)
        assertEquals(listOf(Triple(2, 4, 9)), manager.writes)
    }

    @Test
    fun fanSliderMapsRangeStepsFromTheLowerBoundWithoutExceedingTheMaximum() {
        val range = property("fan-level", 2).copy(valueList = null, valueRange = listOf(3, 40, 5))
        val fan = load(service("fan", 2, listOf(range))).single() as FanLevelController
        assertEquals(7, fan.lastManualIndex)
        assertEquals(38, fan.manualLevel(7))
        assertEquals(3, fan.manualIndex(18))
        assertNull(fan.manualLevel(8))
        assertNull(fan.manualIndex(40))
        fan.dispatchProperty(2, 2, 8)
        fan.select(9)
        fan.select(40)
        fan.select(18)
        assertEquals(listOf(Triple(2, 2, 18)), manager.writes)
    }

    @Test
    fun fanHonorsRangeStepAndReadOnlyLevels() {
        val level = property("fan-level", 2).copy(valueList = null, valueRange = listOf(10, 50, 10))
        val readOnly = level.copy(iid = 6, access = listOf("read"))
        val (first, second) = load(service("fan", 2, listOf(level, readOnly))).filterIsInstance<FanLevelController>()
        first.dispatchProperty(2, 2, 40)
        second.dispatchProperty(2, 6, 40)
        first.increase()
        second.decrease()
        assertFalse(second.canDecrease)
        assertEquals(listOf(Triple(2, 2, 50)), manager.writes)
    }

    @Test
    fun vacuumActionsShareStatusWithoutReadingSuctionModeOrSendingCommandsOnReplay() {
        val status = property("status", 1, 5 to "Go Charging", 7 to "Sweeping")
        val mode = property("mode", 2, 7 to "Silent")
        val (sweep, charge) = load(
            service("vacuum", 4, listOf(mode, status), "start-sweep"),
            service("battery", 6, emptyList(), "start-charge"),
        ).filterIsInstance<VacuumButton>()
        for (button in listOf(sweep, charge)) {
            assertEquals(setOf(4 to 1), button.propertyKeys())
            button.dispatchProperty(4, 1, 7)
            button.dispatchProperty(4, 2, 5)
        }
        assertEquals(true, sweep.replayed())
        assertEquals(false, charge.replayed())
        charge.dispatchProperty(4, 1, 5)
        assertEquals(true, charge.replayed())
        assertTrue(manager.actions.isEmpty())
        charge.click()
        assertEquals(listOf(6 to 1), manager.actions)
    }

    @Test
    fun vacuumOnlyUsesModeWhenItDescribesActivity() {
        val mode = property("mode", 3, 4 to "Mopping")
        val button = load(service("vacuum", 2, listOf(mode), "start-sweep")).single() as VacuumButton
        assertEquals(setOf(2 to 3), button.propertyKeys())
        button.dispatchProperty(2, 3, 4)
        assertEquals(true, button.replayed())
        val suction = property("mode", 3, 4 to "Silent")
        val other = load(service("vacuum", 2, listOf(suction), "start-sweep")).single()
        assertTrue(other.propertyKeys().isEmpty())
    }

    @Test
    fun vacuumPrefersPauseAndBatteryDockAndDisplaysTheActualStatus() {
        val status = property("status", 2, 1 to "Idle", 5 to "Sweeping", 6 to "Paused")
        val mode = property("mode", 9, 1 to "Silent", 2 to "Strong")
        val sweep = vacuumAction(1, "start-sweep")
        val pause = vacuumAction(7, "pause-sweeping")
        val alternateDock = vacuumAction(3, "stop-and-gocharge")
        val vacuum = service("vacuum", 2, listOf(mode, status)).copy(actions = listOf(
            sweep, vacuumAction(2, "stop-sweeping"), pause, alternateDock,
        ))
        val battery = service("battery", 3, emptyList()).copy(actions = listOf(vacuumAction(8, "start-charge")))
        val widgets = loadDeviceWidgets(SpecAtt("test", listOf(vacuum, battery),
            "urn:miot-spec-v2:device:vacuum:0000A006:xiaomi-pv32gl:2"))

        assertEquals(setOf(2 to 2), widgets.filterIsInstance<StatusText>().single().propertyKeys())
        val buttons = widgets.filterIsInstance<VacuumButton>()
        assertEquals(listOf("start-sweep", "pause-sweeping", "start-charge"), buttons.map { it.actionName })
        buttons.forEach { it.bind(manager) }
        buttons[1].dispatchProperty(2, 2, 6)
        assertEquals(true, buttons[1].replayed())
        assertTrue(manager.actions.isEmpty())
        buttons.forEach { it.click() }
        assertEquals(listOf(2 to 1, 2 to 7, 3 to 8), manager.actions)
    }

    @Test
    fun vacuumOnlyFallsBackToCommandsItCanCallWithoutArguments() {
        val sweep = vacuumAction(1, "start-sweep").copy(`in` = listOf(9))
        val stop = vacuumAction(2, "stop-sweeping")
        val dock = vacuumAction(3, "stop-and-gocharge")
        val vacuum = service("vacuum", 2, emptyList()).copy(actions = listOf(sweep, stop, dock))
        val battery = service("battery", 3, emptyList()).copy(actions = listOf(
            vacuumAction(1, "start-charge").copy(`in` = listOf(2)),
        ))
        val widgets = loadDeviceWidgets(SpecAtt("test", listOf(vacuum, battery),
            "urn:miot-spec-v2:device:vacuum:0000A006:dji-romo:1"))
        val buttons = widgets.filterIsInstance<VacuumButton>()

        assertEquals(listOf("stop-sweeping", "stop-and-gocharge"), buttons.map { it.actionName })
        buttons.forEach { button ->
            button.bind(manager)
            button.click()
        }
        assertEquals(listOf(2 to 2, 2 to 3), manager.actions)
    }

    private fun vacuumAction(id: Int, name: String) =
        SpecAtt.Action(name, id, emptyList(), emptyList(), "urn:miot-spec-v2:action:$name:00002800")

    @Test
    fun vacuumCleanerUsesOnlyArgumentFreeDustCollectionPair() {
        val status = property("status", 2, 1 to "Idle", 6 to "DustCollection")
        val vacuum = service("vacuum-cleaner", 2, listOf(status)).copy(actions = listOf(
            SpecAtt.Action("start-dust-arrest", 1, emptyList(), emptyList(), "urn:miot-spec-v2:action:start-dust-arrest:00002800"),
            SpecAtt.Action("stop-dust-arrest", 2, emptyList(), emptyList(), "urn:miot-spec-v2:action:stop-dust-arrest:00002801"),
        ))
        val spec = SpecAtt("test", listOf(vacuum), "urn:miot-spec-v2:device:vacuum-cleaner:0000A06B:xiaomi-g40m:2").apply { initVariable() }
        val button = loadDeviceWidgets(spec).filterIsInstance<DustCollectionButton>().single()
        button.bind(manager)
        assertFalse(button.canPress)
        button.press()
        button.dispatchProperty(2, 2, 1)
        assertTrue(button.canPress)
        assertEquals("开始集尘", button.title)
        button.press()
        button.dispatchProperty(2, 2, 6)
        assertTrue(button.replayed() == true)
        assertEquals("停止集尘", button.title)
        button.press()
        button.dispatchProperty(2, 2, 99)
        assertFalse(button.canPress)
        button.press()
        assertEquals(listOf(2 to 1, 2 to 2), manager.actions)
        assertTrue(manager.writes.isEmpty())

        val actions = vacuum.actions.orEmpty()
        val withInput = vacuum.copy(actions = listOf(actions.first(), actions.last().copy(`in` = listOf(4))))
        assertTrue(loadDeviceWidgets(spec.copy(services = listOf(withInput))).none { it is DustCollectionButton })
    }

    @Test
    fun automaticDustCollectionWritesOnlyTheStandardWritableSwitch() {
        val auto = property("auto-dust-arrest", 4).copy(
            format = "bool", type = "urn:miot-spec-v2:property:auto-dust-arrest:000002CB",
        )
        val service = service("vacuum-cleaner", 2, listOf(
            auto, auto.copy(iid = 5, access = listOf("read")), auto.copy(iid = 6, source = 1),
            auto.copy(iid = 7, type = "urn:miot-spec-v2:property:auto-dust-arrest:00000001"),
        ))
        val button = loadDeviceWidgets(spec(service)).filterIsInstance<SwitchButton>().single()
        button.bind(manager)
        button.dispatchProperty(2, 4, false)
        button.toggle()
        assertEquals(listOf(Triple(2, 4, true)), manager.writes)
        assertTrue(manager.actions.isEmpty())
    }

    private fun <T> MiwuWidget<T>.replayed(): T? {
        var replayed: T? = null
        replayValue(object : WidgetObserver<T> {
            override fun onUpdateValue(value: T) {
                replayed = value
            }
        })
        return replayed
    }

    private class Panel : MiwuLayout<Int>()
    private class Controls : MiwuLayout<Int>()

    @Test
    fun nestedControlsFollowTheParentInstanceAndSkipMissingBindings() {
        val power = property("on", 7).copy(format = "bool")
        val anchor = service("light", 4, listOf(power, property("mode", 1)))
        val spec = spec(anchor.copy(iid = 2), anchor)
        val parent = Panel()
        loader(spec.type).attachChildren(parent, anchor, spec, mapOf(
            Panel::class to listOf(LayoutChildBinding("controls", "light", "mode", PROPERTY, ::Controls)),
            Controls::class to listOf(
                LayoutChildBinding("power", "light", "on", PROPERTY, ::SwitchBar),
                LayoutChildBinding("missing", "light", "brightness", PROPERTY, ::IntSeekbar),
            ),
        ))
        parent.bind(manager)
        parent.initialize()
        val controls = checkNotNull(parent.childAs<Controls>("controls"))
        val button = checkNotNull(controls.childAs<SwitchBar>("power"))
        assertEquals(setOf(4 to 1, 4 to 7), parent.propertyKeys())
        assertNull(controls.child("missing"))
        assertNull(controls.childAs<IntSeekbar>("power"))
        parent.dispatchProperty(2, 7, true)
        assertNull(button.replayed())
        parent.dispatchProperty(4, 7, true)
        button.toggle()
        assertEquals(listOf(Triple(4, 7, false)), manager.writes)
        parent.recycler()
        assertNull(button.replayed())
    }

    @Test
    fun circularLayoutIsRejectedBeforeAttachingChildren() {
        val anchor = service("light", 4, listOf(property("mode", 1)))
        val spec = spec(anchor)
        val parent = Panel()
        assertThrows(IllegalStateException::class.java) {
            loader(spec.type).attachChildren(parent, anchor, spec, mapOf(
                Panel::class to listOf(LayoutChildBinding("controls", "light", "mode", PROPERTY, ::Controls)),
                Controls::class to listOf(LayoutChildBinding("panel", "light", "mode", PROPERTY, ::Panel)),
            ))
        }
        assertTrue(parent.children.isEmpty())
    }

    private fun spec(vararg services: SpecAtt.Service) = SpecAtt(
        "test", services.toList(), "urn:miot-spec-v2:device:${services.first().name}:0000A000:test-1:1",
    )

    private fun load(vararg services: SpecAtt.Service): List<MiwuWidget<*>> {
        val spec = spec(*services)
        return loader(spec.type).loadWidgets(spec).map {
            it.bind()
            it.widget
        }
    }

    private fun loader(type: String): WidgetLoader {
        val device = MockMiotDevice("test", "test", "test", type).copy(specType = type)
        val icons = Proxy.newProxyInstance(Icons::class.java.classLoader, arrayOf(Icons::class.java)) { _, _, _ ->
            NoneIcon
        } as Icons
        val translator = object : TranslateHelper {
            override fun translate(origin: String) = origin
        }
        val supported = setOf(
            FanController::class.java, VacuumButton::class.java, IntSeekbar::class.java,
            ColorTemperatureSeekbar::class.java, NumberValueController::class.java,
            ModeButton::class.java, SwitchBar::class.java, SwitchButton::class.java,
        )
        return WidgetLoader(device, manager, supported, manager.layout, icons, translator)
    }

    private fun property(name: String, id: Int, vararg values: Pair<Int, String>) = SpecAtt.Property(
        access = listOf("read", "write"), description = name, format = "uint8", iid = id,
        type = "urn:miot-spec-v2:property:$name:00000001",
        valueList = values.map { (number, description) -> SpecAtt.Property.Value(description, number) },
    )

    private fun service(name: String, id: Int, properties: List<SpecAtt.Property>, action: String? = null) =
        SpecAtt.Service(
            description = name, iid = id, properties = properties, type = "urn:miot-spec-v2:service:$name:00007800",
            actions = action?.let {
                listOf(SpecAtt.Action(it, 1, emptyList(), emptyList(), "urn:miot-spec-v2:action:$it:00002800"))
            },
        )

    private class RecordingManager : MiotDeviceManager() {
        override val state = MutableStateFlow<State>(State.Idle)
        override val layout = MiwuWidgetLayout()
        val writes = mutableListOf<Triple<Int, Int, Any>>()
        val actions = mutableListOf<Pair<Int, Int>>()

        override fun init() = Unit
        override fun stop() = Unit

        override fun updateValue(siid: Int, piid: Int, value: Any) {
            writes.add(Triple(siid, piid, value))
        }

        override fun doAction(siid: Int, aiid: Int, vararg input: Any) {
            actions.add(siid to aiid)
        }
    }
}
