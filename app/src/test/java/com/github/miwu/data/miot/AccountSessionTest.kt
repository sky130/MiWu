package com.github.miwu.data.miot

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import miwu.miot.att.get.GetAtt
import miwu.miot.att.set.SetAtt
import miwu.miot.client.MiotClientSession
import miwu.miot.client.MiotDeviceClient
import miwu.miot.client.MiotHomeClient
import miwu.miot.client.MiotUserClient
import miwu.miot.exception.MiotAuthException
import miwu.miot.model.MiotSuccess
import miwu.miot.model.MiotUser
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.miot.UserInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountSessionTest {
    private val user = MiotUser("1", "c", 0, "s", "", "pass", "old", "id")

    @Test
    fun concurrentReadsShareRefreshAndRetryOnce() = runTest {
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        var refreshes = 0
        val old = Client { Result.failure(MiotAuthException.tokenExpired()) }
        val updated = Client { Result.success(MiotSuccess(UserInfo(1, "", "updated"))) }
        val session = AccountSession(user, {
            refreshes++
            started.complete(Unit)
            finish.await()
            Result.success(it.copy(serviceToken = "new"))
        }) { if (it.serviceToken == "old") old else updated }

        val client = session.userClient
        val first = async { client.getUserInfo() }
        started.await()
        val second = async(start = CoroutineStart.UNDISPATCHED) { client.getUserInfo() }
        finish.complete(Unit)
        assertEquals("updated", first.await().getOrThrow().result.nickname)
        assertTrue(second.await().isSuccess)
        assertEquals(1, refreshes)
        assertEquals(2, old.reads)
        assertEquals(2, updated.reads)
        assertTrue(old.closed)
        session.close()
        assertTrue(updated.closed)
        assertTrue(client.getUserInfo().isFailure)
        assertEquals(2, updated.reads)
    }

    @Test
    fun concurrentRefreshFailureIsSharedAndLaterRequestCanRecover() = runTest {
        val failed = CompletableDeferred<Result<MiotUser>>()
        var attempts = 0
        val session = AccountSession(user, {
            if (++attempts == 1) failed.await() else Result.success(it.copy(serviceToken = "new"))
        }) { account ->
            Client {
                if (account.serviceToken == "old") Result.failure(MiotAuthException.tokenExpired())
                else Result.success(MiotSuccess(UserInfo(1, "", "updated")))
            }
        }
        val first = async(start = CoroutineStart.UNDISPATCHED) { session.userClient.getUserInfo() }
        val second = async(start = CoroutineStart.UNDISPATCHED) { session.userClient.getUserInfo() }
        val error = IllegalStateException("刷新失败")
        failed.complete(Result.failure(error))
        assertEquals(error, first.await().exceptionOrNull())
        assertEquals(error, second.await().exceptionOrNull())
        assertEquals(1, attempts)
        assertTrue(session.userClient.getUserInfo().isSuccess)
        assertEquals(2, attempts)
        session.close()
    }

    @Test
    fun authenticationFailureAfterRetryDoesNotStartAnotherRefresh() = runTest {
        var refreshes = 0
        val session = AccountSession(user, {
            refreshes++
            Result.success(it.copy(serviceToken = "new"))
        }) { Client { Result.failure(MiotAuthException.tokenExpired()) } }
        assertTrue(session.userClient.getUserInfo().isFailure)
        assertEquals(1, refreshes)
        session.close()
    }

    @Test
    fun actionIsNotReplayedAfterRefresh() = runTest {
        val old = Client { error("未预期读取") }
        val updated = Client { error("未预期读取") }
        val session = AccountSession(user, { Result.success(it.copy(serviceToken = "new")) }) {
            if (it.serviceToken == "old") old else updated
        }
        val device = MiotDevice(
            bssid = "", comFlag = 0, did = "device", extra = MiotDevice.Extra(), freqFlag = false,
            isOnline = true, latitude = "", longitude = "", mac = "", model = "model", name = "name",
            orderTime = 0, permitLevel = 0, pid = 0, token = "", uid = 1,
        )
        assertTrue(session.deviceClient.action(device, 2, 1).isFailure)
        assertEquals(1, old.actions)
        assertEquals(0, updated.actions)
        assertTrue(old.closed)
        session.close()
    }

    private class Client(private val read: suspend () -> Result<MiotSuccess<UserInfo>>) : MiotClientSession {
        var closed = false
        var reads = 0
        var actions = 0
        override val homeClient: MiotHomeClient get() = error("未预期访问家庭")
        override val userClient = object : MiotUserClient {
            override suspend fun getUserInfo(): Result<MiotSuccess<UserInfo>> {
                reads++
                return read()
            }

            override suspend fun getIsServiceTokenValid() = error("未预期校验")
        }
        override val deviceClient = object : MiotDeviceClient {
            override suspend fun get(device: MiotDevice, att: Array<out GetAtt>) = error("未预期读取")
            override suspend fun set(device: MiotDevice, att: Array<out SetAtt>) = error("未预期写入")
            override suspend fun action(device: MiotDevice, siid: Int, aiid: Int, vararg input: Any): Result<Any?> {
                actions++
                return Result.failure(MiotAuthException.tokenExpired())
            }
        }

        override fun close() {
            closed = true
        }
    }
}
