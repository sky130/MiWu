package com.github.miwu.data.miot

import com.github.miwu.domain.gateway.MiotClientFactory
import miwu.miot.client.MiotClientSession
import miwu.miot.client.MiotDeviceClient
import miwu.miot.client.MiotHomeClient
import miwu.miot.client.MiotUserClient
import miwu.miot.model.MiotUser
import org.koin.core.annotation.Singleton

@Singleton
class JvmMiotClientFactory : MiotClientFactory {
    private var managed = false
    private var currentSession: AccountSession? = null

    @Synchronized
    override fun openSession(user: MiotUser, refresh: suspend (MiotUser) -> Result<MiotUser>) {
        managed = true
        currentSession?.close()
        currentSession = AccountSession(user, refresh)
    }

    override fun createUserClient(user: MiotUser): MiotUserClient =
        sessionFor(user).userClient

    override fun createHomeClient(user: MiotUser): MiotHomeClient =
        sessionFor(user).homeClient

    override fun createDeviceClient(user: MiotUser): MiotDeviceClient =
        sessionFor(user).deviceClient

    @Synchronized
    override fun close() {
        currentSession?.close()
        currentSession = null
    }

    @Synchronized
    private fun sessionFor(user: MiotUser): MiotClientSession {
        currentSession?.takeIf { it.matches(user, managed) }?.let { return it }
        // 账号仓库接管后，过期页面不能凭旧账号重新打开连接。
        if (managed) return AccountSession(null)
        currentSession?.close()
        return AccountSession(user).also { currentSession = it }
    }
}
