package miwu.widget

import kotlinx.coroutines.flow.MutableStateFlow
import miwu.layout.WindowOpenerLayout
import miwu.miot.model.spec.SpecAtt
import miwu.miot.model.spec.SpecProperty
import miwu.support.api.WidgetObserver
import miwu.support.layout.MiwuWidgetLayout
import miwu.support.manager.MiotDeviceManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotorDeviceTest {
    private val manager = RecordingManager()
    private val hopoControl = control(1, 0 to "Pause", 1 to "Open", 2 to "Close",
        3 to "Automatic Calibration", 4 to "Quxiao", 5 to "Toggle")
    private val motion = status(1 to "Opening", 2 to "Closing", 0 to "Stop")

    @Test
    fun curtainReadsTheReportedPositionWithoutTreatingTheTargetAsCurrent() {
        val current = position(3).copy(source = 1)
        val target = position(4).copy(type = "urn:miot-spec-v2:property:target-position:0000003A")
        val curtain = SpecAtt.Service(
            description = "Rolling Curtain", iid = 2, properties = listOf(current, target),
            type = "urn:miot-spec-v2:service:curtain:00007816",
        )
        val spec = SpecAtt("Curtain", listOf(curtain), "urn:miot-spec-v2:device:curtain:0000A00C:dooya-mg:1:0000C847")
        val reading = loadDeviceWidgets(spec).single() as MotorReading
        assertEquals(setOf(2 to 3), reading.propertyKeys())
        assertEquals("65", reading.display(65))
        assertFalse(reading.allowWrite)
        val notifyOnly = curtain.copy(properties = listOf(current.copy(access = listOf("notify"))))
        assertTrue(loadDeviceWidgets(spec.copy(services = listOf(notifyOnly))).isEmpty())
    }

    @Test
    fun hopoReadsMotionAndPositionButOnlyWritesTheSelectedDirectionOrPause() {
        val widgets = load(HOPO, hopoControl, position(2), motion)
        val layout = widgets.filterIsInstance<WindowOpenerLayout>().single()
        layout.bind(manager)
        val open = layout.child("open") as MotorDirectionButton
        val close = layout.child("close") as MotorDirectionButton
        assertNull(layout.hangingOpenTitle)
        assertEquals(setOf(2 to 4), layout.propertyKeys())
        assertEquals(setOf(2 to 2, 2 to 4), widgets.flatMap { it.propertyKeys() }.toSet())

        open.click()
        layout.dispatchProperty(2, 4, 1L)
        assertTrue(open.isActiveControl)
        assertFalse(close.isActiveControl)
        open.click()
        close.click()
        layout.dispatchProperty(2, 4, 2)
        assertTrue(close.isActiveControl)
        close.click()
        layout.dispatchProperty(2, 4, 0)
        assertFalse(layout.isActiveControl)
        layout.pause()
        layout.openHanging()
        assertEquals(listOf(1, 0, 2, 0, 0).map { Triple(2, 1, it) }, manager.writes)
    }

    @Test
    fun lumiKeepsFlatAndHangingOpenDistinctAndCanPauseWithoutStatus() {
        val commands = control(2, 1 to "Flat-Open", 2 to "Hanging-Open", 3 to "Pause", 4 to "Close")
        val layout = load(LUMI, commands).single() as WindowOpenerLayout
        layout.bind(manager)
        assertTrue(layout.propertyKeys().isEmpty())
        val flat = layout.child("open") as MotorDirectionButton
        assertEquals("Flat-Open", flat.title)
        assertEquals("Hanging-Open", layout.hangingOpenTitle)
        assertEquals("Pause", layout.pauseTitle)
        flat.click()
        layout.openHanging()
        layout.pause()
        (layout.child("close") as MotorDirectionButton).click()
        assertEquals((1..4).map { Triple(2, 2, it) }, manager.writes)
    }

    @Test
    fun unsafeWindowCommandsLeaveOnlyTheReadableStatus() {
        for (commands in listOf(
            hopoControl.copy(access = listOf("read", "notify")),
            hopoControl.copy(format = "bool"),
            hopoControl.copy(type = "urn:vendor-spec:property:motor-control:00000038"),
            hopoControl.copy(valueList = null),
            control(1, 0 to "Open", 1 to "Close"),
            control(1, 0 to "Pause", 1 to "Toggle", 2 to "Close"),
            control(1, 0 to "Pause", 1 to "Open", 2 to "Close", 3 to "Open"),
            control(1, 0 to "Pause", 1 to "Open", 2 to "Close", 1 to "Calibration"),
        )) {
            assertTrue(load(HOPO, commands, motion).single() is MotorReading)
        }
    }

    @Test
    fun notifyOnlyStatusIsNotPolledAndWritesFollowTheInstanceEnums() {
        val commands = control(8, 7 to "Close", 9 to "Open", 6 to "Pause")
        val layout = load(HOPO, commands, motion.copy(access = listOf("notify"))).single() as WindowOpenerLayout
        assertTrue(layout.propertyKeys().isEmpty())
        layout.bind(manager)
        (layout.child("open") as MotorDirectionButton).click()
        layout.pause()
        assertEquals(listOf(Triple(2, 8, 9), Triple(2, 8, 6)), manager.writes)
    }

    @Test
    fun privateStatusCannotChangeAWindowCommandIntoPause() {
        val vendorStatus = motion.copy(type = "urn:vendor-spec:property:status:00000007")
        val layout = load(HOPO, hopoControl, vendorStatus).single() as WindowOpenerLayout
        assertTrue(layout.propertyKeys().isEmpty())
        layout.bind(manager)
        layout.dispatchProperty(2, 4, 1)
        (layout.child("open") as MotorDirectionButton).click()
        assertEquals(listOf(Triple(2, 1, 1)), manager.writes)
    }

    @Test
    fun genericMotorAndLockingDoorExposeOnlyStatusAndRawPosition() {
        val motor = load(WZ06, control(1, 0 to "Pause"), status(1 to "Idle", 2 to "Busy", 3 to "Delay"),
            position(7), position(6).copy(type = "urn:miot-spec-v2:property:target-position:0000003A",
                access = listOf("read", "write", "notify")),
            property(3, "on:00000006").copy(format = "bool", access = listOf("read", "write", "notify")))
        val door = load(XFL, control(1, 0 to "Open", 1 to "Pause", 2 to "Close"),
            status(1 to "Opening", 2 to "Closing", 4 to "StopClosed", 12 to "Locking", 13 to "Unlocking"),
            position(7))
        for (widgets in listOf(motor, door)) {
            assertEquals(2, widgets.size)
            assertTrue(widgets.all { it is MotorReading && it.allowRead && !it.allowWrite })
            assertEquals(setOf(2 to 4, 2 to 7), widgets.flatMap { it.propertyKeys() }.toSet())
            val position = widgets.single { it.piid == 7 } as MotorReading
            assertEquals("%", position.valueUnit)
            assertEquals("100", position.display(100))
            assertEquals("--", position.display(101))
        }
        val state = door.single { it.piid == 4 } as MotorReading
        assertEquals("Locking", state.display(12))
        assertEquals("--", state.display(99))
        assertEquals("Busy", (motor.single { it.piid == 4 } as MotorReading).display(2))
    }

    @Test
    fun unreadableOrUnspecifiedMotorReadingsAreSkipped() {
        assertTrue(load(WZ06, control(1, 0 to "Pause"), motion.copy(access = listOf("notify")),
            position(7).copy(access = listOf("write"))).isEmpty())
        assertTrue(load(XFL, motion.copy(valueList = null), position(7).copy(unit = "degrees")).isEmpty())
    }

    private fun load(urn: String, vararg properties: SpecProperty) = loadDeviceWidgets(
        SpecAtt("test", listOf(SpecAtt.Service(
            description = "test", iid = 2, properties = properties.toList(),
            type = if (urn == HOPO || urn == LUMI) "urn:miot-spec-v2:service:window-opener:00007889"
                else "urn:miot-spec-v2:service:motor-controller:00007832",
        )), urn)
    )

    private fun property(id: Int, type: String) = SpecProperty(
        access = listOf("read", "notify"), description = type, format = "uint8", iid = id,
        type = "urn:miot-spec-v2:property:$type",
    )

    private fun control(id: Int, vararg values: Pair<Int, String>) = property(id, "motor-control:00000038")
        .copy(access = listOf("write"), valueList = values.map { SpecAtt.Property.Value(it.second, it.first) })

    private fun status(vararg values: Pair<Int, String>) = property(4, "status:00000007")
        .copy(valueList = values.map { SpecAtt.Property.Value(it.second, it.first) })

    private fun position(id: Int) = property(id, "current-position:00000039")
        .copy(unit = "percentage", valueRange = listOf(0, 100, 1))

    private fun MotorReading.display(raw: Any): String? {
        dispatchProperty(siid, piid, raw)
        var label: String? = null
        replayValue(object : WidgetObserver<String> {
            override fun onUpdateValue(value: String) { label = value }
        })
        return label
    }

    private class RecordingManager : MiotDeviceManager() {
        override val state = MutableStateFlow<State>(State.Idle)
        override val layout = MiwuWidgetLayout()
        val writes = mutableListOf<Triple<Int, Int, Any>>()
        override fun init() = Unit
        override fun stop() = Unit
        override fun updateValue(siid: Int, piid: Int, value: Any) {
            writes.add(Triple(siid, piid, value))
        }
        override fun doAction(siid: Int, aiid: Int, vararg input: Any) = error("不应调用动作")
    }

    private companion object {
        const val HOPO = "urn:miot-spec-v2:device:window-opener:0000A043:hopo-hb02:1:0000C825"
        const val LUMI = "urn:miot-spec-v2:device:window-opener:0000A043:lumi-hocn02:1"
        const val WZ06 = "urn:miot-spec-v2:device:motor-controller:0000A01D:miot-wz06:1"
        const val XFL = "urn:miot-spec-v2:device:motor-controller:0000A01D:xfl-v1:1"
    }
}
