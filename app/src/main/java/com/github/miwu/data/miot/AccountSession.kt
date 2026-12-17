package com.github.miwu.data.miot

import com.github.miwu.utils.runCatchingSuspend
import com.github.miwu.utils.throwIfCancelled
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import miwu.miot.att.get.GetAtt
import miwu.miot.att.set.SetAtt
import miwu.miot.client.MiotClientSession
import miwu.miot.client.MiotDeviceClient
import miwu.miot.client.MiotHomeClient
import miwu.miot.client.MiotUserClient
import miwu.miot.exception.MiotAuthException
import miwu.miot.impl.client.MiotClientSessionImpl
import miwu.miot.model.MiotUser
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.miot.MiotHome
import miwu.miot.model.miot.MiotScene

internal class AccountSession(
    user: MiotUser?,
    private val refresh: suspend (MiotUser) -> Result<MiotUser> = { Result.failure(MiotAuthException.tokenExpired()) },
    private val connect: (MiotUser) -> MiotClientSession = ::MiotClientSessionImpl,
) : MiotClientSession {
    private class Connection(val user: MiotUser, val client: MiotClientSession) {
        var refreshFailure: Throwable? = null
    }

    private val refreshMutex = Mutex()
    @Volatile
    private var connection = user?.let { Connection(it, connect(it)) }

    fun matches(user: MiotUser, managed: Boolean): Boolean {
        val current = connection?.user ?: return false
        if (!managed) return current == user
        return current.userId == user.userId && current.passToken == user.passToken && current.deviceId == user.deviceId
    }

    override val userClient = object : MiotUserClient {
        override suspend fun getUserInfo() = request { it.userClient.getUserInfo() }

        override suspend fun getIsServiceTokenValid() = runCatchingSuspend {
            activeConnection().client.userClient.getIsServiceTokenValid().getOrThrow().also { activeConnection() }
        }
    }

    override val homeClient = object : MiotHomeClient {
        override suspend fun getHomes(fetchShare: Boolean, fetchShareDev: Boolean, appVer: Int, limit: Int) =
            request { it.homeClient.getHomes(fetchShare, fetchShareDev, appVer, limit) }

        override suspend fun getDevices(home: MiotHome, limit: Int) =
            request { it.homeClient.getDevices(home, limit) }

        override suspend fun getDevices(homeId: Long, ownerUid: Long, limit: Int) =
            request { it.homeClient.getDevices(homeId, ownerUid, limit) }

        override suspend fun getScenes(home: MiotHome) = request { it.homeClient.getScenes(home) }

        override suspend fun getScenes(homeId: Long, ownerUid: Long) =
            request { it.homeClient.getScenes(homeId, ownerUid) }

        override suspend fun runScene(home: MiotHome, scene: MiotScene) =
            request(retry = false) { it.homeClient.runScene(home, scene) }

        override suspend fun runScene(homeId: Long, ownerUid: Long, scene: MiotScene) =
            request(retry = false) { it.homeClient.runScene(homeId, ownerUid, scene) }
    }

    override val deviceClient = object : MiotDeviceClient {
        override suspend fun get(device: MiotDevice, att: Array<out GetAtt>) =
            request { it.deviceClient.get(device, att) }

        override suspend fun set(device: MiotDevice, att: Array<out SetAtt>) =
            request(retry = false) { it.deviceClient.set(device, att) }

        override suspend fun action(device: MiotDevice, siid: Int, aiid: Int, vararg input: Any) =
            request(retry = false) { it.deviceClient.action(device, siid, aiid, *input) }
    }

    private suspend fun <T> request(
        retry: Boolean = true,
        block: suspend (MiotClientSession) -> Result<T>,
    ): Result<T> = runCatchingSuspend {
        val initial = activeConnection()
        val result = block(initial.client).throwIfCancelled()
        activeConnection()
        if (result.exceptionOrNull() !is MiotAuthException) return@runCatchingSuspend result.getOrThrow()
        val updated = refreshConnection(initial)
        // 写入、动作和场景可能已生效，刷新凭证后仍交给用户决定是否重试。
        if (!retry) return@runCatchingSuspend result.getOrThrow()
        block(updated.client).getOrThrow().also { activeConnection() }
    }

    private suspend fun refreshConnection(initial: Connection): Connection = refreshMutex.withLock {
        val current = activeConnection()
        initial.refreshFailure?.let { throw it }
        if (current !== initial) return@withLock current

        val result = runCatchingSuspend { refresh(initial.user).getOrThrow() }
        synchronized(this) {
            activeConnection()
            val user = result.getOrElse {
                // 已发出的请求共享这次失败，后续独立请求可重新刷新。
                initial.refreshFailure = it
                connection = Connection(initial.user, initial.client)
                throw it
            }
            val updated = Connection(user, connect(user))
            connection = updated
            initial.client.close()
            updated
        }
    }

    private fun activeConnection() = connection ?: throw MiotAuthException.tokenExpired()

    @Synchronized
    override fun close() {
        val previous = connection
        connection = null
        previous?.client?.close()
    }
}
