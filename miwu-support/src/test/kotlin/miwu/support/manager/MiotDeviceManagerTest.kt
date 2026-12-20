package miwu.support.manager

import java.io.IOException
import java.lang.reflect.Proxy
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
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
import miwu.miot.exception.MiotBusinessException
import miwu.miot.exception.MiotClientException
import miwu.miot.exception.MiotParseException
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
import miwu.widget.SwitchBar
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
            val failures = observeFailures(manager)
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
            assertTrue(failures.isEmpty())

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

            advanceTimeBy(4_000)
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
            val controller = buildList<MiwuWidget<*>> { manager.layout.ControlPanel { add(it) } }.single() as FanLevelController
            controller.increase()
            controller.increase()
            controller.increase()
            runCurrent()
            assertEquals(listOf(MOTOR to 3, MOTOR to 4), client.writes)
            controller.select(1)
            controller.select(1)
            controller.select(4)
            runCurrent()
            assertEquals(listOf(MOTOR to 3, MOTOR to 4, MOTOR to 1, MOTOR to 4), client.writes)
        }
    }

    @Test
    fun uncertainWriteDoesNotRollbackWhenTheDeviceAppliedIt() = runTest {
        withDevice(motorSpec()) { manager, client ->
            val values = (manager.state.value as State.Ready).controls().single().observeValues()
            val failures = observeFailures(manager)

            client.write = {
                client.values[MOTOR] = 0
                Result.failure(MiotClientException("设备响应超时"))
            }
            manager.updateValue(MOTOR.first, MOTOR.second, 0)
            runCurrent()

            assertEquals(listOf(0), values)
            assertTrue(failures.isEmpty())
            advanceTimeBy(500)
            runCurrent()
            assertEquals(0, values.last())
        }
    }

    @Test
    fun uncertainWriteKeepsItsTargetUntilTheDeviceStateIsReadable() = runTest {
        withDevice(motorSpec()) { manager, client ->
            val values = (manager.state.value as State.Ready).controls().single().observeValues()
            val failures = observeFailures(manager)
            client.write = { withTimeout(100) { awaitCancellation() } }
            manager.updateValue(MOTOR.first, MOTOR.second, 0)
            advanceTimeBy(101)
            assertEquals(listOf(0), values)
            assertTrue(failures.isEmpty())
            client.values[MOTOR] = 1
            advanceTimeBy(4_900)
            assertEquals(listOf(0), values)
            assertTrue(failures.isEmpty())

            advanceTimeBy(2_000)
            runCurrent()
            assertEquals(listOf(0, 1), values)
            assertEquals(CommandFailure.Reason.Unconfirmed, failures.single().reason)
            assertEquals(listOf(MOTOR to 0), client.writes)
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
            val failures = observeFailures(manager)
            val failure = MiotBusinessException(403, "设备拒绝操作")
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
            assertTrue(failures.all { it.reason == CommandFailure.Reason.Rejected })
            assertTrue(failures[1] is CommandFailure.Action)
            assertTrue(failures.last() is CommandFailure.Write)
            assertEquals(listOf(MOTOR to 0), client.writes)
            assertTrue(manager.state.value is State.Ready)
        }
    }

    @Test
    fun lightStaysOffWhileTheCloudStillReportsOn() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val light = manager.light()
            val values = light.observeValues()
            val failures = observeFailures(manager)
            client.write = { Result.failure(MiotParseException("响应不完整")) }

            light.toggle()
            runCurrent()
            assertEquals(listOf(false), values)
            advanceTimeBy(3_600)
            assertEquals(listOf(false), values)
            assertTrue(failures.isEmpty())

            client.values[POWER] = false
            advanceTimeBy(2_000)
            assertEquals(listOf(false), values)
            assertEquals(listOf(POWER to false), client.writes)
            assertTrue(failures.isEmpty())

            client.values[POWER] = true
            advanceTimeBy(1_000)
            assertEquals(listOf(false, true), values)
        }
    }

    @Test
    fun doubleToggleDoesNotConfirmAgainstTheOriginalCloudValue() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val light = manager.light()
            val values = light.observeValues()
            val failures = observeFailures(manager)
            light.toggle()
            runCurrent()
            light.toggle()
            runCurrent()
            assertEquals(listOf(POWER to false, POWER to true), client.writes)
            assertEquals(listOf(false, true), values)

            // 刚发完第二次写入时云端仍是初始的开，随后才依次同步关和开。
            advanceTimeBy(800)
            client.values[POWER] = false
            advanceTimeBy(800)
            client.values[POWER] = true
            advanceTimeBy(5_000)
            assertEquals(listOf(false, true), values)
            assertTrue(failures.isEmpty())
        }
    }

    @Test
    fun tripleToggleDoesNotPublishTheMiddleCommandFromDelayedCloudReads() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val light = manager.light()
            val values = light.observeValues()
            repeat(3) {
                light.toggle()
                runCurrent()
            }
            assertEquals(listOf(false, true, false), values)
            for (delayed in listOf(false, true, false)) {
                client.values[POWER] = delayed
                advanceTimeBy(1_000)
                runCurrent()
            }
            advanceTimeBy(4_000)
            assertEquals(listOf(false, true, false), values)
        }
    }

    @Test
    fun mergedTogglesStopConfirmingAndAllowExternalChanges() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val light = manager.light()
            val values = light.observeValues()
            val failures = observeFailures(manager)
            client.write = { Result.failure(IOException()) }
            light.toggle()
            runCurrent()
            light.toggle()
            advanceTimeBy(5_100)
            assertEquals(listOf(false, true), values)
            assertTrue(failures.isEmpty())

            client.values[POWER] = false
            advanceTimeBy(1_000)
            assertEquals(listOf(false, true, false), values)
            assertEquals(listOf(POWER to false, POWER to true), client.writes)
        }
    }

    @Test
    fun realTransportOutageIsStillReportedDuringConfirmation() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val failures = observeFailures(manager)
            client.write = { Result.failure(IOException()) }
            client.failure = IOException()
            manager.light().toggle()
            advanceTimeBy(2_000)
            assertTrue(manager.connection.value is Connection.Unavailable)
            client.values[POWER] = false
            client.failure = null
            advanceTimeBy(4_000)
            assertSame(Connection.Online, manager.connection.value)
            assertTrue(failures.isEmpty())
        }
    }

    @Test
    fun temporaryMissingReadbackDoesNotReportAConnectionLoss() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val light = manager.light()
            val failures = observeFailures(manager)
            client.write = { Result.failure(IOException()) }
            client.values.remove(POWER)
            light.toggle()
            advanceTimeBy(2_500)
            assertTrue(manager.connection.value !is Connection.Unavailable)
            client.values[POWER] = false
            advanceTimeBy(4_000)
            assertSame(Connection.Online, manager.connection.value)
            assertTrue(failures.isEmpty())
        }
    }

    @Test
    fun aSingleOldSnapshotAtTheDeadlineDoesNotUndoTheToggle() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val light = manager.light()
            val values = light.observeValues()
            val failures = observeFailures(manager)
            client.write = { Result.failure(IOException()) }
            light.toggle()
            advanceTimeBy(5_100)
            client.values[POWER] = false
            advanceTimeBy(2_000)
            assertEquals(listOf(false), values)
            assertTrue(failures.isEmpty())
            assertEquals(listOf(POWER to false), client.writes)
        }
    }

    @Test
    fun missingUpdateTimeDoesNotForgetTheLastKnownTimestamp() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val light = manager.light()
            val values = light.observeValues()
            client.write = {
                client.values[POWER] = false
                client.updateTime = 200
                Result.success(Unit)
            }
            light.toggle()
            runCurrent()
            client.updateTime = null
            advanceTimeBy(1_001)
            client.updateTime = 199
            client.values[POWER] = true
            advanceTimeBy(1_000)
            assertEquals(listOf(false), values)
        }
    }

    @Test
    fun deniedAuxiliaryDuringWriteDoesNotMakeTheWholeDeviceUnavailable() = runTest {
        withDevice(motorSpec()) { manager, client ->
            val write = CompletableDeferred<Result<Unit>>()
            client.write = { write.await() }
            client.denied = STATUS
            manager.updateValue(MOTOR.first, MOTOR.second, 0)
            advanceTimeBy(3_500)
            assertTrue(manager.connection.value !is Connection.Unavailable)
            client.values[MOTOR] = 0
            write.complete(Result.success(Unit))
            runCurrent()
            assertTrue(manager.connection.value is Connection.Degraded)
        }
    }

    @Test
    fun olderCloudSnapshotCannotUndoAnAlreadyConfirmedToggle() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val light = manager.light()
            val values = light.observeValues()
            client.write = {
                client.values[POWER] = false
                client.updateTime = 200
                Result.success(Unit)
            }
            light.toggle()
            runCurrent()
            client.values[POWER] = true
            client.updateTime = 199
            advanceTimeBy(1_001)
            assertEquals(listOf(false), values)

            client.updateTime = 201
            advanceTimeBy(1_000)
            assertEquals(listOf(false, true), values)
        }
    }

    @Test
    fun rapidTogglesUseTheLatestTargetAndIgnoreSupersededErrors() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val light = manager.light()
            val values = light.observeValues()
            val failures = observeFailures(manager)
            val first = CompletableDeferred<Result<Unit>>()
            client.write = {
                if (client.writes.size == 1) first.await()
                else {
                    client.values[POWER] = it.second
                    Result.success(Unit)
                }
            }
            light.toggle()
            runCurrent()
            light.toggle()
            light.toggle()
            runCurrent()
            assertEquals(listOf(false), values)
            assertEquals(listOf(POWER to false), client.writes)
            first.complete(Result.failure(MiotBusinessException(403, "拒绝")))
            advanceTimeBy(6_000)
            // 首次关灯已明确被拒，最后一次关灯仍须发出，跳过排队中的开灯。
            assertEquals(listOf(false, false), client.writes.map { it.second })
            assertEquals(listOf(false), values)
            assertTrue(failures.isEmpty())
        }
    }

    @Test
    fun slowResponseDoesNotSendAnObsoleteToggleOrRepeatTheSameWrite() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val failures = observeFailures(manager)
            val light = manager.light()
            val values = light.observeValues()
            client.write = {
                client.values[POWER] = it.second
                awaitCancellation()
            }
            repeat(3) {
                light.toggle()
                advanceTimeBy(100)
            }
            advanceTimeBy(5_000)
            assertTrue(client.reads.size > 1)
            advanceTimeBy(12_000)
            assertEquals(listOf(POWER to false), client.writes)
            assertEquals(listOf(false, true, false), values)
            assertTrue(failures.isEmpty())
        }
    }

    @Test
    fun matchingReadReleasesTheNextToggleWithoutWaitingForTheResponse() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val failures = observeFailures(manager)
            val values = manager.light().observeValues()
            client.write = {
                client.values[POWER] = it.second
                if (it.second == false) awaitCancellation()
                Result.success(Unit)
            }
            manager.light().toggle()
            advanceTimeBy(100)
            manager.light().toggle()
            advanceTimeBy(500)
            assertEquals(listOf(POWER to false, POWER to true), client.writes)
            advanceTimeBy(10_000)
            assertEquals(listOf(false, true), values)
            assertTrue(failures.isEmpty())
        }
    }

    @Test
    fun reversingASlowSwitchAfterTheFirstReadDoesNotWaitForAnotherPoll() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            client.write = {
                client.values[POWER] = it.second
                if (it.second == false) awaitCancellation()
                Result.success(Unit)
            }
            manager.light().toggle()
            advanceTimeBy(600)
            assertEquals(listOf(POWER to false), client.writes)
            manager.light().toggle()
            runCurrent()
            assertEquals(listOf(false, true), values)
            assertEquals(listOf(POWER to false, POWER to true), client.writes)
        }
    }

    @Test
    fun burstOfPendingTogglesSendsOnlyTheFinalPowerTarget() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val light = manager.light()
            val values = light.observeValues()
            val failures = observeFailures(manager)
            repeat(1_001) { light.toggle() }
            advanceTimeBy(15_500)
            assertEquals(listOf(false), values)
            // 首次加载、写入后立即回读，随后每秒一次。
            assertEquals(17, client.reads.size)
            client.values[POWER] = false
            advanceTimeBy(16_000)
            assertEquals(listOf(POWER to false), client.writes)
            assertEquals(listOf(false), values)
            assertTrue(failures.isEmpty())
        }
    }

    @Test
    fun pausingAndStoppingCancelReadsWithoutReplayingTheWrite() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val failures = observeFailures(manager)
            client.write = { awaitCancellation() }
            manager.light().toggle()
            advanceTimeBy(100)
            manager.pause()
            advanceTimeBy(1_000)
            assertEquals(1, client.reads.size)
            manager.resume()
            runCurrent()
            assertEquals(2, client.reads.size)
            manager.stop()
            advanceTimeBy(12_000)
            assertEquals(2, client.reads.size)
            assertEquals(listOf(POWER to false), client.writes)
            assertTrue(failures.isEmpty())
        }
    }

    @Test
    fun aSlowWriteWithNoMatchingReadEventuallyReleasesTheQueue() = runTest {
        withDevice(lightSpec()) { manager, client ->
            client.write = { if (it.second == false) awaitCancellation() else Result.success(Unit) }
            manager.light().toggle()
            advanceTimeBy(100)
            manager.light().toggle()
            advanceTimeBy(4_800)
            assertEquals(listOf(POWER to false), client.writes)
            advanceTimeBy(200)
            assertEquals(listOf(POWER to false, POWER to true), client.writes)
        }
    }

    @Test
    fun anOlderSnapshotCannotReleaseAQueuedToggle() = runTest {
        withDevice(lightSpec()) { manager, client ->
            client.updateTime = 200
            advanceTimeBy(1_100)
            client.write = {
                if (it.second == false) awaitCancellation()
                Result.success(Unit)
            }
            manager.light().toggle()
            advanceTimeBy(100)
            manager.light().toggle()
            client.updateTime = 199
            client.values[POWER] = false
            advanceTimeBy(1_000)
            assertEquals(listOf(POWER to false), client.writes)
            client.updateTime = 201
            advanceTimeBy(1_000)
            assertEquals(listOf(POWER to false, POWER to true), client.writes)
        }
    }

    @Test
    fun aSingleUntimedSnapshotAfterConfirmationCannotReopenTheLight() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            client.values[POWER] = false
            manager.light().toggle()
            runCurrent()
            client.values[POWER] = true
            advanceTimeBy(1_100)
            client.values[POWER] = false
            advanceTimeBy(2_000)
            assertEquals(listOf(false), values)
        }
    }

    @Test
    fun anotherMatchingReadDoesNotLetOneLateSnapshotReopenTheLight() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            client.values[POWER] = false
            manager.light().toggle()
            advanceTimeBy(1_900)
            client.values[POWER] = true
            advanceTimeBy(200)
            client.values[POWER] = false
            advanceTimeBy(2_000)
            assertEquals(listOf(false), values)
        }
    }

    @Test
    fun delayedTimestampedTogglesNeverPublishIntermediateCommands() = runTest {
        for (lag in listOf(0L, 4_000L, 9_000L)) {
            for (targets in listOf(listOf(false, true), listOf(false, true, false))) {
                withDevice(lightSpec()) { manager, client ->
                    val values = manager.light().observeValues()
                    client.updateTime = 100
                    advanceTimeBy(1_100)
                    repeat(targets.size) {
                        manager.light().toggle()
                        runCurrent()
                    }

                    // 双击时初始值与目标相同，三击时第一条命令与目标相同。
                    advanceTimeBy(lag)
                    targets.forEachIndexed { index, value ->
                        client.updateTime = 101L + index
                        client.values[POWER] = value
                        advanceTimeBy(1_000)
                        runCurrent()
                    }
                    assertEquals(targets, client.writes.map { it.second })
                    assertEquals("lag=$lag", targets, values)
                    client.updateTime = 104
                    client.values[POWER] = !targets.last()
                    advanceTimeBy(1_100)
                    assertEquals(targets + !targets.last(), values)
                }
            }
        }
    }

    @Test
    fun oneDelayedMiddleValueAfterMergedTogglesDoesNotOverrideTheLastTap() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            repeat(2) {
                manager.light().toggle()
                runCurrent()
            }
            advanceTimeBy(7_500)
            client.values[POWER] = false
            client.afterRead = {
                client.values[POWER] = true
                client.afterRead = {}
            }
            advanceTimeBy(4_000)
            assertEquals(listOf(false, true), values)
        }
    }

    @Test
    fun aSlowWriteDoesNotForgetAConfirmedChangeMadeBeforeItsTimeout() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            val failures = observeFailures(manager)
            client.updateTime = 100
            advanceTimeBy(1_100)
            client.write = {
                client.values[POWER] = false
                client.updateTime = 101
                awaitCancellation()
            }
            manager.light().toggle()
            advanceTimeBy(2_000)
            client.values[POWER] = true
            client.updateTime = 102
            advanceTimeBy(3_100)
            assertEquals(listOf(false, true), values)
            advanceTimeBy(33_000)
            assertEquals(listOf(false, true), values)
            assertTrue(failures.isEmpty())
            assertEquals(listOf(POWER to false), client.writes)
        }
    }

    @Test
    fun olderProbeCannotEraseTheNewestTimestampSeenDuringASlowWrite() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            val failures = observeFailures(manager)
            client.updateTime = 100
            advanceTimeBy(1_100)
            client.write = { awaitCancellation() }
            manager.light().toggle()
            client.values[POWER] = false
            client.updateTime = 103
            advanceTimeBy(600)
            client.updateTime = 101
            advanceTimeBy(1_000)
            client.values[POWER] = true
            client.updateTime = 102
            advanceTimeBy(6_000)
            assertEquals(listOf(false), values)
            client.updateTime = 104
            advanceTimeBy(1_100)
            assertEquals(listOf(false, true), values)
            assertTrue(failures.isEmpty())
        }
    }

    @Test
    fun readFromBeforeExpiryCannotReplaceAlreadyConfirmedPowerAfterResume() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            client.values[POWER] = false
            manager.light().toggle()
            advanceTimeBy(1_100)
            manager.pause()
            advanceTimeBy(28_500)
            val gate = CompletableDeferred<Unit>()
            client.values[POWER] = true
            client.afterRead = { gate.await() }
            manager.resume()
            advanceTimeBy(500)
            client.values[POWER] = false
            gate.complete(Unit)
            advanceTimeBy(2_000)
            assertEquals(listOf(false), values)
            assertEquals(listOf(POWER to false), client.writes)
        }
    }

    @Test
    fun latestOppositeToggleIsSentAfterASlowWrite() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val first = CompletableDeferred<Unit>()
            client.write = {
                if (client.writes.size == 1) first.await()
                client.values[POWER] = it.second
                Result.success(Unit)
            }
            repeat(4) {
                manager.light().toggle()
                advanceTimeBy(100)
            }
            first.complete(Unit)
            runCurrent()
            assertEquals(listOf(POWER to false, POWER to true), client.writes)
        }
    }

    @Test
    fun newerTimestampConfirmsMergedTogglesAndAllowsExternalChanges() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val light = manager.light()
            val values = light.observeValues()
            client.updateTime = 100
            advanceTimeBy(1_050)
            client.write = {
                client.values[POWER] = it.second
                client.updateTime = 101
                Result.success(Unit)
            }
            manager.pause()
            repeat(2) {
                light.toggle()
                runCurrent()
            }
            manager.resume()
            runCurrent()
            client.values[POWER] = false
            client.updateTime = 102
            advanceTimeBy(1_100)
            assertEquals(listOf(false, true, false), values)
        }
    }

    @Test
    fun rejectingTheNextWriteRestoresTheLastAcceptedTarget() = runTest {
        withDevice(motorSpec()) { manager, client ->
            val values = (manager.state.value as State.Ready).controls().single().observeValues()
            val failures = observeFailures(manager)
            manager.updateValue(MOTOR.first, MOTOR.second, 0)
            runCurrent()
            client.write = {
                client.values[MOTOR] = 0
                Result.failure(MiotBusinessException(403, "拒绝"))
            }
            manager.updateValue(MOTOR.first, MOTOR.second, 1)
            runCurrent()
            assertEquals(listOf(0, 1, 0), values)
            assertEquals(CommandFailure.Reason.Rejected, failures.single().reason)
        }
    }

    @Test
    fun cancellingOnlyTheRequestDoesNotBlockFutureReads() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val failures = observeFailures(manager)
            val values = manager.light().observeValues()
            client.write = {
                client.values[POWER] = false
                throw CancellationException("请求取消")
            }
            manager.light().toggle()
            runCurrent()
            client.values[POWER] = true
            advanceTimeBy(1_600)
            assertEquals(listOf(false, true), values)
            assertTrue(failures.isEmpty())
        }
    }

    @Test
    fun aMissingSampleCannotConfirmAStalePowerReading() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            val failures = observeFailures(manager)
            client.write = { Result.failure(IOException()) }
            manager.light().toggle()
            advanceTimeBy(4_900)
            client.values.remove(POWER)
            advanceTimeBy(200)
            client.values[POWER] = true
            advanceTimeBy(1_500)
            client.values[POWER] = false
            advanceTimeBy(2_000)
            assertEquals(listOf(false), values)
            assertTrue(failures.isEmpty())
        }
    }

    @Test
    fun delayedPowerPropagationNeverPublishesTheCloudCacheOrResendsTheWrite() = runTest {
        for (lag in listOf(7_001L, 9_000L, 15_000L, 29_999L)) {
            for (result in listOf(Result.success(Unit), Result.failure(IOException()))) {
                withDevice(lightSpec()) { manager, client ->
                    val values = manager.light().observeValues()
                    val failures = observeFailures(manager)
                    client.write = { result }

                    manager.light().toggle()
                    runCurrent()
                    assertEquals(listOf(false), values)
                    advanceTimeBy(lag)
                    client.values[POWER] = false
                    advanceTimeBy(31_000 - lag)

                    assertEquals("lag=$lag", listOf(false), values)
                    assertEquals(listOf(POWER to false), client.writes)
                    assertTrue(failures.isEmpty())
                }
            }
        }
    }

    @Test
    fun onlyAReadStartedAfterProtectionExpiresCanRestoreTheOldPowerValue() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            val failures = observeFailures(manager)
            client.write = { Result.failure(IOException()) }
            manager.light().toggle()
            advanceTimeBy(28_900)
            val gate = CompletableDeferred<Unit>()
            client.afterRead = { gate.await() }
            advanceTimeBy(1_200)
            client.values[POWER] = false
            gate.complete(Unit)
            runCurrent()
            assertEquals(listOf(false), values)
            assertTrue(failures.isEmpty())
        }
    }

    @Test
    fun earlierPowerTimeoutCannotUnlockANewerTarget() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            val failures = observeFailures(manager)
            manager.light().toggle()
            advanceTimeBy(25_000)
            client.values[POWER] = false
            manager.light().toggle()
            advanceTimeBy(20_000)
            assertEquals(listOf(false, true), values)
            client.values[POWER] = true
            advanceTimeBy(15_000)
            assertEquals(listOf(false, true), values)
            assertTrue(failures.isEmpty())
        }
    }

    @Test
    fun anIsolatedCancelledReadDoesNotEndPolling() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            client.afterRead = {
                client.afterRead = {}
                throw CancellationException("仅取消这次读取")
            }
            advanceTimeBy(1_100)
            client.values[POWER] = false
            advanceTimeBy(3_000)
            assertEquals(listOf(false), values)
            assertSame(Connection.Online, manager.connection.value)
        }
    }

    @Test
    fun aMatchingCacheEntryDoesNotCancelASlowRejection() = runTest {
        for ((time, sample) in listOf(null to null, 100L to 100L, 100L to 101L)) {
            withDevice(lightSpec()) { manager, client ->
                val values = manager.light().observeValues()
                val failures = observeFailures(manager)
                client.updateTime = time
                advanceTimeBy(1_100)
                client.write = {
                    delay(700)
                    Result.failure(MiotBusinessException(403, "拒绝"))
                }
                manager.light().toggle()
                advanceTimeBy(450)
                client.updateTime = sample
                client.values[POWER] = false
                advanceTimeBy(100)
                client.values[POWER] = true
                advanceTimeBy(300)
                assertEquals(listOf(false, true), values)
                assertEquals(CommandFailure.Reason.Rejected, failures.single().reason)
                assertEquals(1, client.writes.size)
            }
        }
    }

    @Test
    fun sameTimestampNeedsAConsistentSecondReadingAfterConfirmation() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            client.updateTime = 200
            client.values[POWER] = false
            manager.light().toggle()
            runCurrent()
            client.values[POWER] = true
            advanceTimeBy(1_100)
            assertEquals(listOf(false), values)
            client.values[POWER] = false
            advanceTimeBy(1_000)
            assertEquals(listOf(false), values)
            client.values[POWER] = true
            advanceTimeBy(2_000)
            assertEquals(listOf(false, true), values)
        }
    }

    @Test
    fun missingReadDoesNotMakeTheNextOldSnapshotAuthoritative() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            client.values[POWER] = false
            manager.light().toggle()
            runCurrent()
            client.values.remove(POWER)
            advanceTimeBy(1_100)
            client.values[POWER] = true
            advanceTimeBy(2_000)
            client.values[POWER] = false
            advanceTimeBy(2_000)
            assertEquals(listOf(false), values)
        }
    }

    @Test
    fun aPersistentContradictionEventuallyEndsTheOptimisticPreview() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            val failures = observeFailures(manager)
            client.write = { Result.failure(IOException()) }
            manager.light().toggle()
            advanceTimeBy(29_999)
            assertEquals(listOf(false), values)
            assertTrue(failures.isEmpty())
            advanceTimeBy(2)
            assertEquals(listOf(false, true), values)
            assertEquals(CommandFailure.Reason.Unconfirmed, failures.single().reason)
            assertEquals(1, client.writes.size)
        }
    }

    @Test
    fun missingTimestampRequiresASecondOppositeReading() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            client.updateTime = 200
            client.values[POWER] = false
            manager.light().toggle()
            runCurrent()
            client.updateTime = null
            client.values[POWER] = true
            advanceTimeBy(1_100)
            assertEquals(listOf(false), values)
            advanceTimeBy(1_000)
            assertEquals(listOf(false, true), values)
        }
    }

    @Test
    fun targetedConfirmationRestoresPollingAfterAnOutage() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            client.failure = IOException()
            manager.light().toggle()
            advanceTimeBy(4_100)
            assertTrue(manager.connection.value is Connection.Unavailable)
            client.failure = null
            client.values[POWER] = false
            advanceTimeBy(500)
            assertSame(Connection.Online, manager.connection.value)
            client.values[POWER] = true
            advanceTimeBy(1_000)
            assertEquals(listOf(false, true), values)
        }
    }

    @Test
    fun anOutageDuringConfirmationDoesNotSkipStraightToMaximumBackoff() = runTest {
        withDevice(lightSpec()) { manager, client ->
            client.failure = IOException()
            manager.light().toggle()
            advanceTimeBy(5_600)
            assertTrue(manager.connection.value is Connection.Unavailable)
            client.failure = null
            client.values[POWER] = false
            advanceTimeBy(4_000)
            assertSame(Connection.Online, manager.connection.value)
        }
    }

    @Test
    fun staleReadFailureIsNotCountedAgainstANewerWrite() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val connections = mutableListOf<Connection>()
            backgroundScope.launch { manager.connection.toList(connections) }
            client.failure = IOException()
            advanceTimeBy(1_200)
            client.failure = null
            val gate = CompletableDeferred<Unit>()
            client.afterRead = {
                client.afterRead = { delay(300) }
                gate.await()
                throw IOException()
            }
            advanceTimeBy(2_000)
            manager.light().toggle()
            runCurrent()
            client.values[POWER] = false
            gate.complete(Unit)
            advanceTimeBy(500)
            assertEquals(listOf(Connection.Online), connections)
        }
    }

    @Test
    fun slowWriteResponseTimesOutWithoutRepeatingTheCommand() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val light = manager.light()
            val values = light.observeValues()
            val failures = observeFailures(manager)
            client.write = {
                client.values[POWER] = false
                awaitCancellation()
            }
            light.toggle()
            runCurrent()
            assertEquals(listOf(false), values)
            advanceTimeBy(11_000)
            assertEquals(listOf(false), values)
            assertTrue(failures.isEmpty())
            assertEquals(listOf(POWER to false), client.writes)
            assertTrue(client.reads.size > 1)
        }
    }

    @Test
    fun staleReadStartedBeforeConfirmationDeadlineCannotUndoThePreview() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val light = manager.light()
            val values = light.observeValues()
            light.toggle()
            advanceTimeBy(4_400)
            val delayed = CompletableDeferred<Unit>()
            client.afterRead = { delayed.await() }
            advanceTimeBy(800)
            client.values[POWER] = false
            delayed.complete(Unit)
            runCurrent()
            assertEquals(listOf(false), values)
            assertEquals(listOf(POWER to false), client.writes)
        }
    }

    @Test
    fun wrappedRejectionRollsBackOnceAndDoesNotWaitForConfirmation() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val failures = observeFailures(manager)
            val light = manager.light()
            val values = light.observeValues()
            client.write = { Result.failure(MiotClientException("写入失败", MiotBusinessException(403, "拒绝"))) }
            light.toggle()
            runCurrent()
            assertEquals(listOf(false, true), values)
            assertEquals(CommandFailure.Reason.Rejected, failures.single().reason)
            advanceTimeBy(6_000)
            assertEquals(1, failures.size)
        }
    }

    @Test
    fun missingResponseIsConfirmedByReadbackButAnActionCannotBeReplayed() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val failures = observeFailures(manager)
            val light = manager.light()
            val values = light.observeValues()
            client.write = {
                client.values[POWER] = false
                Result.failure(MiotBusinessException(0, "缺少 result"))
            }
            light.toggle()
            advanceTimeBy(6_000)
            assertEquals(listOf(false), values)
            assertTrue(failures.isEmpty())

            client.actionError = IOException()
            manager.doAction(3, 1)
            advanceTimeBy(6_000)
            assertEquals(1, client.actions)
            assertTrue(failures.single() is CommandFailure.Action)
            assertEquals(CommandFailure.Reason.Unconfirmed, failures.single().reason)
        }
    }

    @Test
    fun fastConfirmationReadsOnlyTheTargetAndStopsWhenMatched() = runTest {
        withDevice(motorSpec()) { manager, client ->
            manager.updateValue(MOTOR.first, MOTOR.second, 0)
            runCurrent()
            client.values[MOTOR] = 0
            advanceTimeBy(501)
            assertEquals(listOf(MOTOR), client.reads.last())
            val count = client.reads.size
            advanceTimeBy(600)
            assertEquals(count, client.reads.size)
            advanceTimeBy(500)
            assertEquals(setOf(MOTOR, STATUS), client.reads.last().toSet())
        }
    }

    @Test
    fun pausedConfirmationUsesFreshStateOnResumeAndNeverLeaksIntoRestart() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val failures = observeFailures(manager)
            client.write = { Result.failure(IOException()) }
            val light = manager.light()
            val values = light.observeValues()
            light.toggle()
            runCurrent()
            manager.pause()
            val count = client.reads.size
            advanceTimeBy(10_000)
            assertEquals(count, client.reads.size)
            assertTrue(failures.isEmpty())
            client.values[POWER] = false
            manager.resume()
            runCurrent()
            assertEquals(listOf(false), values)
            light.toggle()
            runCurrent()
            manager.stop()
            manager.init()
            advanceTimeBy(10_000)
            assertTrue(failures.isEmpty())
            assertEquals(listOf(false, true), values)
        }
    }

    @Test
    fun transientReadErrorsDoNotInterruptThePage() = runTest {
        withDevice(motorSpec()) { manager, client ->
            client.denied = STATUS
            advanceTimeBy(1_001)
            assertSame(Connection.Online, manager.connection.value)
            client.denied = null
            advanceTimeBy(1_000)
            client.failure = IOException()
            advanceTimeBy(1_000)
            assertSame(Connection.Online, manager.connection.value)
            client.failure = null
            advanceTimeBy(2_000)
            assertSame(Connection.Online, manager.connection.value)
        }
    }

    @Test
    fun unreadableAuxiliaryPropertiesAreNeverPolled() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val light = manager.light()
            light.registerProperty(3, 2)
            light.registerProperty(3, 99)
            advanceTimeBy(2_500)
            assertTrue(client.reads.all { it == listOf(POWER) })
            assertSame(Connection.Online, manager.connection.value)

            val failures = observeFailures(manager)
            client.write = { Result.failure(IOException()) }
            manager.updateValue(3, 2, true)
            advanceTimeBy(6_000)
            assertTrue(client.reads.all { it == listOf(POWER) })
            assertEquals(CommandFailure.Reason.Unconfirmed, failures.single().reason)
        }
    }

    @Test
    fun aBrokenObserverCannotBlockCommandsOrOtherObservers() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val light = manager.light()
            val failures = observeFailures(manager)
            light.addObserver(object : WidgetObserver<Boolean> {
                override fun onUpdateValue(value: Boolean) = error("渲染异常")
            })
            val values = light.observeValues()
            client.write = {
                client.values[POWER] = it.second
                Result.success(Unit)
            }
            light.toggle()
            runCurrent()
            client.values[POWER] = true
            advanceTimeBy(2_000)
            runCurrent()
            light.toggle()
            runCurrent()
            assertEquals(listOf(false, true, false), values)
            assertEquals(listOf(POWER to false, POWER to false), client.writes)
            assertTrue(manager.state.value is State.Ready)
            assertTrue(failures.isEmpty())
        }
    }

    @Test
    fun aBlockedReadBeforeTheWriteCannotDelayTheNextToggle() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            client.afterRead = {
                client.afterRead = {}
                awaitCancellation()
            }
            advanceTimeBy(1_100)
            client.write = {
                client.values[POWER] = it.second
                if (it.second == false) awaitCancellation()
                Result.success(Unit)
            }
            manager.light().toggle()
            advanceTimeBy(100)
            manager.light().toggle()
            advanceTimeBy(500)
            assertEquals(listOf(false, true), values)
            assertEquals(listOf(POWER to false, POWER to true), client.writes)
            assertSame(Connection.Online, manager.connection.value)
        }
    }

    @Test
    fun aSlowSwitchDoesNotBlockAnotherServiceWithTheSamePropertyId() = runTest {
        val other = 4 to POWER.second
        val light = lightSpec()
        val spec = light.copy(services = light.services + light.services.single().copy(iid = other.first))
        withDevice(spec) { manager, client ->
            client.values[other] = true
            advanceTimeBy(1_001)
            val switches = buildList { manager.layout.HeaderPanel { add(it as SwitchBar) } }
                .associateBy { it.siid }
            val first = switches.getValue(POWER.first)
            val second = switches.getValue(other.first)
            val firstValues = first.observeValues()
            val secondValues = second.observeValues()
            val failures = observeFailures(manager)
            client.write = { (key, value) ->
                if (key == POWER) awaitCancellation()
                client.values[key] = value
                Result.success(Unit)
            }

            first.toggle()
            runCurrent()
            second.toggle()
            runCurrent()
            assertEquals(listOf(POWER to false, other to false), client.writes)
            assertEquals(listOf(other), client.reads.last())
            assertEquals(listOf(false), firstValues)
            assertEquals(listOf(false), secondValues)

            client.values[other] = true
            advanceTimeBy(2_100)
            assertEquals(listOf(false, true), secondValues)
            assertEquals(listOf(false), firstValues)
            assertTrue(failures.isEmpty())
        }
    }

    @Test
    fun aClientTimeoutAfterDeliveryIsNotARejection() = runTest {
        withDevice(lightSpec()) { manager, client ->
            val values = manager.light().observeValues()
            val failures = observeFailures(manager)
            client.write = {
                client.values[POWER] = it.second
                Result.failure(TimeoutException())
            }
            manager.light().toggle()
            advanceTimeBy(31_000)
            assertEquals(listOf(false), values)
            assertEquals(listOf(POWER to false), client.writes)
            assertTrue(failures.isEmpty())
        }
    }

    private fun TestScope.observeFailures(manager: MiotDeviceManager): List<CommandFailure> {
        val failures = mutableListOf<CommandFailure>()
        backgroundScope.launch { manager.failures.toList(failures) }
        runCurrent()
        return failures
    }

    private fun MiotDeviceManager.light() =
        buildList<MiwuWidget<*>> { layout.HeaderPanel { add(it) } }.single() as SwitchBar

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
        val values = mutableMapOf<PropertyKey, Any>(MOTOR to 2, STATUS to 2, POWER to true)
        var updateTime: Long? = null
        var afterRead: suspend () -> Unit = {}
        var actionError: Throwable = IllegalStateException("动作执行失败")
        var actions = 0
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
                    if (denied == (siid to piid)) -1 else 0, updateTime = updateTime, exeTime = 0)
            }
            afterRead()
            return Result.success(MiotSuccess(properties))
        }

        override suspend fun onAction(siid: Int, aiid: Int, vararg input: Any): Result<Any?> {
            actions++
            return Result.failure(actionError)
        }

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

    private fun lightSpec(): SpecAtt {
        val power = SpecAtt.Property(
            access = listOf("read", "write"), description = "开关", format = "bool",
            iid = POWER.second, type = "urn:miot-spec-v2:property:on:00000006",
        )
        val auxiliary = power.copy(iid = 2, type = "urn:miot-spec-v2:property:mode:00000008", access = listOf("write"))
        val service = SpecAtt.Service(
            description = "灯", iid = POWER.first, properties = listOf(power, auxiliary),
            type = "urn:miot-spec-v2:service:light:00007802",
        )
        return SpecAtt("灯", listOf(service), "urn:miot-spec-v2:device:light:0000A001:test-1:1")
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
        val POWER = 3 to 1
        val MOTOR = 2 to 1
        val STATUS = 2 to 2
        val noIcons = Proxy.newProxyInstance(Icons::class.java.classLoader, arrayOf(Icons::class.java)) { _, _, _ ->
            NoneIcon
        } as Icons
    }
}
