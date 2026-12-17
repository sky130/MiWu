package com.github.miwu.domain.gateway

import miwu.miot.client.MiotDeviceClient
import miwu.miot.client.MiotHomeClient
import miwu.miot.client.MiotUserClient
import miwu.miot.model.MiotUser

interface MiotClientFactory : AutoCloseable {
    fun openSession(user: MiotUser, refresh: suspend (MiotUser) -> Result<MiotUser>) = Unit

    fun createUserClient(user: MiotUser): MiotUserClient

    fun createHomeClient(user: MiotUser): MiotHomeClient

    fun createDeviceClient(user: MiotUser): MiotDeviceClient

    override fun close() = Unit
}
