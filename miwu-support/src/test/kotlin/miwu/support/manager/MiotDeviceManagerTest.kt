package miwu.support.manager

import java.lang.reflect.Proxy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import miwu.icon.Icons
import miwu.icon.NoneIcon
import miwu.layout.AirerLayout
import miwu.layout.CurtainLayout
import miwu.miot.att.get.GetAtt
import miwu.miot.att.set.SetAtt
import miwu.miot.model.MiotSuccess
import miwu.miot.model.att.Property
import miwu.miot.model.att.PropertyList
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.spec.SpecAtt
import miwu.miot.provider.MiotSpecAttrProvider
import miwu.support.MiwuLayout
import miwu.support.MiwuWidget
import miwu.support.api.Cache
import miwu.support.api.WidgetObserver
import miwu.support.manager.MiotDeviceManager.CommandFailure
import miwu.support.manager.MiotDeviceManager.Connection
import miwu.support.manager.MiotDeviceManager.State
import miwu.support.mock.base.BaseMockMiotDeviceClient
import miwu.support.translate.TranslateHelper
import miwu.widget.FanLevelController
import miwu.widget.MotorDirectionButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MiotDeviceManagerTest {
    @Test
    fun forceMockBuildWorksWithoutARealDeviceClient() = runTest {
        val spec = motorSpec()
        val device = MiotDevice(
            bssid = "", comFlag = 0, did = "device", extra = MiotDevice.Extra(),
            freqFlag = false, isOnline = true, latitude = "", longitude = "", mac = "",
            model = "test.motor", name = "Motor", orderTime = 0, permitLevel = 0,
            pid = 0, specType = spec.type, token = "", uid = 1,
        )
        val dispatcher = StandardTestDispatcher(testScheduler)
        val manager = requireNotNull(MiotDeviceManager.build(
            miot = null,
            specAttrProvider = TestSpecProvider { Result.success(spec) },
            device = device,
            icons = noIcons,
            cache = TestCache,
            translateHelper = IdentityTranslator,
            uiDispatcher = dispatcher,
            workDispatcher = dispatcher,
            forceMock = true,
        ))

        manager.init()
        runCurrent()
        assertTrue(manager.state.value is State.Ready)
        manager.stop()
        runCurrent()
    }

    @Test
    fun motorControlsCoordinateWithoutAndroidAndShareOnePropertyRead() = runTest {
        val variants = listOf(
            Triple("curtain", CurtainLayout::class, listOf("open", "close")),
            Triple("airer", AirerLayout::class, listOf("up", "down")),
        )
        for ((type, layoutClass, names) in variants) {
            withDevice(motorSpec(type)) { manager, client ->
                val parent = (manager.state.value as State.Ready).controls().single() as MiwuLayout<*>
                assertEquals(layoutClass, parent::class)
                assertEquals(names, parent.children.keys.toList())
                val first = parent.child(names[0]) as MotorDirectionButton
                val second = parent.child(names[1]) as MotorDirectionButton
                assertEquals(MOTOR, first.siid to first.piid)
                assertEquals(MOTOR, second.siid to second.piid)
                assertEquals(listOf(MOTOR, STATUS), client.reads.single().sortedBy { it.second })

                val firstValues = first.observeValues()
                val secondValues = second.observeValues()
                first.click()
                runCurrent()
                client.values[STATUS] = 0
                advanceTimeBy(1_000)
                runCurrent()
                assertEquals(true, firstValues.last())

                first.click()
                second.click()
                runCurrent()
                assertEquals(listOf(MOTOR to 0, MOTOR to 2, MOTOR to 1), client.writes)

                client.values[STATUS] = 1
                advanceTimeBy(1_000)
                runCurrent()
                assertEquals(false, firstValues.last())
                assertEquals(true, secondValues.last())
            }
        }
    }

    @Test
    fun failedLoadDoesNotPollAndCanBeRetried() = runTest {
        val spec = motorSpec()
        val failure = IllegalStateException("规格暂时不可用")
        var attempts = 0
        withDevice(spec, readSpec = {
            if (++attempts == 1) Result.failure(failure) else Result.success(spec)
        }) { manager, client ->
            val failed = manager.state.value as State.Failed
            assertSame(failure, failed.cause)
            assertTrue(client.reads.isEmpty())

            manager.init()
            runCurrent()

            val ready = manager.state.value as State.Ready
            assertTrue(ready.generation > failed.generation)
            assertTrue(ready.controls().single() is CurtainLayout)
            assertEquals(2, attempts)
            assertEquals(1, client.reads.size)
        }
    }

    @Test
    fun oldSpecCompletionDoesNotReplaceRestartedDeviceLayout() = runTest {
        val spec = motorSpec()
        val oldLoad = CompletableDeferred<Result<SpecAtt>>()
        var attempts = 0
        withDevice(spec, readSpec = {
            // 模拟收到取消信号后仍会返回的设备规格请求。
            if (++attempts == 1) withContext(NonCancellable) { oldLoad.await() }
            else Result.success(spec)
        }) { manager, client ->
            try {
                val loading = manager.state.value as State.Loading
                manager.stop()
                assertSame(State.Idle, manager.state.value)

                manager.init()
                runCurrent()
                val ready = manager.state.value as State.Ready
                assertTrue(ready.generation > loading.generation)
                assertEquals(2, attempts)

                oldLoad.complete(Result.success(motorSpec(serviceId = 9)))
                runCurrent()
                assertSame(ready, manager.state.value)
                assertEquals(MOTOR.first, ready.controls().single().siid)
                assertEquals(1, client.reads.size)
            } finally {
                oldLoad.complete(Result.success(spec))
            }
        }
    }

    @Test
    fun stopReleasesBoundChildrenAndRestartCreatesNewOnes() = runTest {
        withDevice(motorSpec()) { manager, client ->
            val before = (manager.state.value as State.Ready).controls().single() as CurtainLayout
            val beforeOpen = before.child("open") as MotorDirectionButton

            manager.stop()
            runCurrent()
            assertThrows(IllegalStateException::class.java) { beforeOpen.click() }

            manager.init()
            runCurrent()
            val after = (manager.state.value as State.Ready).controls().single() as CurtainLayout
            val afterOpen = after.child("open") as MotorDirectionButton
            assertNotSame(beforeOpen, afterOpen)
            afterOpen.click()
            runCurrent()
            assertEquals(listOf(MOTOR to 0), client.writes)
        }
    }

    @Test
    fun failureOfAnEarlierWriteDoesNotRollBackTheNewerValue() = runTest {
        withDevice(motorSpec()) { manager, client ->
            val firstWrite = CompletableDeferred<Result<Unit>>()
            val secondWrite = CompletableDeferred<Result<Unit>>()
            client.write = { if (it.second == 0) firstWrite.await() else secondWrite.await() }
            val parent = (manager.state.value as State.Ready).controls().single() as CurtainLayout
            val values = parent.observeValues()

            manager.updateValue(MOTOR.first, MOTOR.second, 0)
            runCurrent()
            manager.updateValue(MOTOR.first, MOTOR.second, 1)
            runCurrent()
            assertEquals(1, values.last())
            assertEquals(listOf(MOTOR to 0), client.writes)

            firstWrite.complete(Result.failure(IllegalStateException("设备拒绝第一次写入")))
            runCurrent()
            assertEquals(1, values.last())
            assertEquals(listOf(MOTOR to 0, MOTOR to 1), client.writes)

            secondWrite.complete(Result.success(Unit))
            runCurrent()
            assertEquals(1, values.last())
        }
    }

    @Test
    fun earlierWriteTimeoutDoesNotEndProtectionForNewerWrite() = runTest {
        withDevice(motorSpec()) { manager, client ->
            val parent = (manager.state.value as State.Ready).controls().single() as CurtainLayout
            val values = parent.observeValues()
            manager.updateValue(MOTOR.first, MOTOR.second, 0)
            runCurrent()
            advanceTimeBy(2_000)

            manager.updateValue(MOTOR.first, MOTOR.second, 1)
            runCurrent()
            advanceTimeBy(1_500)
            runCurrent()
            assertEquals(listOf(MOTOR to 0, MOTOR to 1), client.writes)
            assertEquals(1, values.last())

            advanceTimeBy(3_000)
            runCurrent()
            assertEquals(client.values[MOTOR], values.last())
        }
    }

    @Test
    fun confirmedWriteAllowsAnImmediateChangeFromAnotherController() = runTest {
        withDevice(motorSpec()) { manager, client ->
            val values = (manager.state.value as State.Ready).controls().single().observeValues()
            client.values[MOTOR] = 0
            manager.updateValue(MOTOR.first, MOTOR.second, 0)
            runCurrent()
            client.values[MOTOR] = 1
            advanceTimeBy(1_000)
            runCurrent()
            assertEquals(1, values.last())
        }
    }

    @Test
    fun pauseStopsReadsAndResumeRefreshesTheSameLayoutOnce() = runTest {
        withDevice(motorSpec()) { manager, client ->
            val layout = manager.layout
            manager.pause()
            advanceTimeBy(60_000)
            assertEquals(1, client.reads.size)
            manager.resume()
            manager.resume()
            runCurrent()
            assertSame(layout, manager.layout)
            assertEquals(2, client.reads.size)
            advanceTimeBy(30_000)
            assertTrue(client.reads.size < 16)
        }
    }

    @Test
    fun readFailuresBackOffAndPartialReadsKeepWorking() = runTest {
        withDevice(motorSpec()) { manager, client ->
            val values = (manager.state.value as State.Ready).controls().single().observeValues()
            client.failure = IllegalStateException("网络不可用")
            advanceTimeBy(6_000)
            assertEquals(3, client.reads.size)
            assertTrue(manager.connection.value is Connection.Unavailable)
            client.failure = null
            client.denied = STATUS
            client.values[MOTOR] = 1
            advanceTimeBy(1_000)
            runCurrent()
            assertEquals(1, values.last())
            assertEquals(setOf(STATUS), (manager.connection.value as Connection.Degraded).errors.keys)
            client.denied = null
            advanceTimeBy(1_000)
            runCurrent()
            assertSame(Connection.Online, manager.connection.value)
        }
    }

    @Test
    fun rapidLevelChangesUseTheQueuedTargetBeforePreview() = runTest {
        val level = motorProperty("fan-level", 1, listOf("Off", "Low", "Medium", "High", "Max"), listOf("read", "write"))
        val service = SpecAtt.Service(description = "fan", iid = 2, properties = listOf(level),
            type = "urn:miot-spec-v2:service:fan:00007808")
        val spec = SpecAtt("fan", listOf(service), "urn:miot-spec-v2:device:fan:0000A005:test-1:1")
        withDevice(spec) { manager, client ->
            val controller = buildList<MiwuWidget<*>> { manager.layout.Header { add(it) } }.single() as FanLevelController
            controller.increase()
            controller.increase()
            controller.increase()
            runCurrent()
            assertEquals(listOf(MOTOR to 3, MOTOR to 4), client.writes)
        }
    }

    @Test
    fun aTimedOutRequestRollsBackAndResumesReadingItsProperty() = runTest {
        withDevice(motorSpec()) { manager, client ->
            val values = (manager.state.value as State.Ready).controls().single().observeValues()
            val failures = mutableListOf<CommandFailure>()
            backgroundScope.launch { manager.failures.toList(failures) }
            client.write = { withTimeout(100) { awaitCancellation() } }
            manager.updateValue(MOTOR.first, MOTOR.second, 0)
            advanceTimeBy(101)
            assertEquals(listOf(0, 2), values)
            assertTrue(failures.single().cause is TimeoutCancellationException)
            client.values[MOTOR] = 1
            advanceTimeBy(1_000)
            assertEquals(1, values.last())
        }
    }

    @Test
    fun lateChildSubscriptionReceivesAnUnchangedValueOnce() = runTest {
        withDevice(motorSpec()) { manager, _ ->
            val layout = (manager.state.value as State.Ready).controls().single() as CurtainLayout
            val child = layout.child("open") as MotorDirectionButton
            val received = mutableListOf<Any>()
            child.addObserver(object : WidgetObserver<Boolean> {
                override fun onUpdateValue(siid: Int, piid: Int, value: Any) {
                    received.add(value)
                }
            })
            child.registerProperty(STATUS.first, STATUS.second)
            advanceTimeBy(2_500)
            assertEquals(listOf(2), received)
        }
    }

    @Test
    fun movingMotorKeepsPollingEvenWhenItsStatusDoesNotChange() = runTest {
        withDevice(motorSpec()) { _, client ->
            client.values[STATUS] = 0
            advanceTimeBy(10_500)
            assertEquals(11, client.reads.size)
        }
    }

    @Test
    fun failedCommandsReportErrorsAndReadOnlyPropertiesAreNotWritten() = runTest {
        withDevice(motorSpec()) { manager, client ->
            val values = (manager.state.value as State.Ready).controls().single().observeValues()
            val failures = mutableListOf<CommandFailure>()
            backgroundScope.launch { manager.failures.toList(failures) }
            runCurrent()
            val failure = IllegalStateException("设备拒绝操作")
            client.write = { Result.failure(failure) }
            manager.updateValue(MOTOR.first, MOTOR.second, 0)
            runCurrent()
            assertEquals(listOf(0, 2), values)
            manager.doAction(2, 3)
            runCurrent()
            manager.updateValue(STATUS.first, STATUS.second, 1)
            runCurrent()
            assertEquals(3, failures.size)
            assertSame(failure, failures.first().cause)
            assertTrue(failures[1] is CommandFailure.Action)
            assertTrue(failures.last() is CommandFailure.Write)
            assertEquals(listOf(MOTOR to 0), client.writes)
            assertTrue(manager.state.value is State.Ready)
        }
    }

    private fun State.Ready.controls(): List<MiwuWidget<*>> = buildList {
        layout.ControlPanel { add(it) }
    }

    private fun <T> MiwuWidget<T>.observeValues(): List<T> = mutableListOf<T>().also { values ->
        addObserver(object : WidgetObserver<T> {
            override fun onUpdateValue(value: T) {
                values.add(value)
            }
        })
    }

    private fun TestScope.withDevice(
        spec: SpecAtt,
        readSpec: suspend () -> Result<SpecAtt> = { Result.success(spec) },
        test: (MiotDeviceManager, TestClient) -> Unit,
    ) {
        val device = MiotDevice(
            bssid = "", comFlag = 0, did = "device", extra = MiotDevice.Extra(),
            freqFlag = false, isOnline = true, latitude = "", longitude = "", mac = "",
            model = "test.motor", name = "Motor", orderTime = 0, permitLevel = 0,
            pid = 0, specType = spec.type, token = "", uid = 1,
        )
        val client = TestClient(device)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val manager = requireNotNull(MiotDeviceManager.build(
            client, TestSpecProvider(readSpec), device, noIcons, TestCache, IdentityTranslator,
            dispatcher, dispatcher,
        ))
        try {
            manager.init()
            runCurrent()
            test(manager, client)
        } finally {
            manager.stop()
            runCurrent()
        }
    }

    private class TestClient(device: MiotDevice) : BaseMockMiotDeviceClient(device) {
        val values = mutableMapOf(MOTOR to 2, STATUS to 2)
        val reads = mutableListOf<List<GetAtt>>()
        val writes = mutableListOf<SetAtt>()
        var failure: Throwable? = null
        var denied: PropertyKey? = null
        var write: suspend (SetAtt) -> Result<Unit> = { Result.success(Unit) }

        override suspend fun onGet(att: Array<out GetAtt>): Result<MiotSuccess<PropertyList>> {
            reads.add(att.toList())
            failure?.let { return Result.failure(it) }
            val properties = att.mapTo(PropertyList()) { (siid, piid) ->
                Property(miotDevice.did, "$siid.$piid", siid, piid, values[siid to piid],
                    if (denied == (siid to piid)) -1 else 0, exeTime = 0)
            }
            return Result.success(MiotSuccess(properties))
        }

        override suspend fun onAction(siid: Int, aiid: Int, vararg input: Any): Result<Any?> =
            Result.failure(IllegalStateException("动作执行失败"))

        override suspend fun onSet(att: Array<out SetAtt>): Result<Unit> = att.single().let {
            writes.add(it)
            write(it)
        }
    }

    private class TestSpecProvider(private val readSpec: suspend () -> Result<SpecAtt>) : MiotSpecAttrProvider {
        override suspend fun getSpecAtt(urn: String) = readSpec()
        override suspend fun getSpecMultiLanguage(urn: String) = unsupported()
        override suspend fun getSpecAttWithLanguage(urn: String, languageCode: String) = unsupported()
        override fun getSpecAttLanguageMap(language: String, languageCode: String) = unsupported()
        override suspend fun getIconUrl(model: String) = unsupported()
        override suspend fun getDevices() = unsupported()
        override suspend fun getServices() = unsupported()
        override suspend fun getActions() = unsupported()
        override suspend fun getProperties() = unsupported()

        private fun unsupported(): Result<Nothing> = Result.failure(UnsupportedOperationException())
    }

    private object TestCache : Cache {
        override suspend fun getSpecAtt(urn: String): SpecAtt? = null
        override suspend fun putSpecAtt(urn: String, specAtt: SpecAtt) = Unit
        override suspend fun getLanguageMap(urn: String): Map<String, String> = emptyMap()
        override suspend fun putLanguageMap(urn: String, map: Map<String, String>) = Unit
    }

    private object IdentityTranslator : TranslateHelper {
        override fun translate(origin: String) = origin
    }

    private fun motorSpec(type: String = "curtain", serviceId: Int = MOTOR.first): SpecAtt {
        val commands = if (type == "curtain") listOf("Open", "Close", "Pause") else listOf("Up", "Down", "Pause")
        val states = if (type == "curtain") listOf("Opening", "Closing", "Stop") else listOf("Rising", "Down", "Stop")
        val properties = listOf(
            motorProperty("motor-control", MOTOR.second, commands, listOf("read", "write")),
            motorProperty("status", STATUS.second, states, listOf("read")),
        )
        val service = SpecAtt.Service(description = type, iid = serviceId, properties = properties,
            type = "urn:miot-spec-v2:service:$type:00007800")
        return SpecAtt(type, listOf(service), "urn:miot-spec-v2:device:$type:0000A000:test-1:1")
    }

    private fun motorProperty(name: String, id: Int, values: List<String>, access: List<String>) =
        SpecAtt.Property(
            access = access, description = name, format = "uint8", iid = id,
            type = "urn:miot-spec-v2:property:$name:00000001",
            valueList = values.mapIndexed { value, description -> SpecAtt.Property.Value(description, value) },
        )

    private companion object {
        val MOTOR = 2 to 1
        val STATUS = 2 to 2
        val noIcons = Proxy.newProxyInstance(Icons::class.java.classLoader, arrayOf(Icons::class.java)) { _, _, _ ->
            NoneIcon
        } as Icons
    }
}
