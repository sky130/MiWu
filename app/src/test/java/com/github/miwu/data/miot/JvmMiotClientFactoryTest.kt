package com.github.miwu.data.miot

import kotlinx.coroutines.test.runTest
import miwu.miot.exception.MiotAuthException
import miwu.miot.model.MiotUser
import org.junit.After
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class JvmMiotClientFactoryTest {
    private val factory = JvmMiotClientFactory()

    @After
    fun tearDown() = factory.close()

    @Test
    fun reusesClientsFromTheCurrentUserSession() {
        val user = user("first")

        assertSame(factory.createHomeClient(user), factory.createHomeClient(user))
        assertSame(factory.createUserClient(user), factory.createUserClient(user))
        assertSame(factory.createDeviceClient(user), factory.createDeviceClient(user))
    }

    @Test
    fun replacesTheSessionWhenCredentialsChangeOrFactoryCloses() {
        val first = factory.createHomeClient(user("first"))
        val changed = factory.createHomeClient(user("first").copy(serviceToken = "new"))
        assertNotSame(first, changed)
        val second = factory.createHomeClient(user("second"))

        assertNotSame(first, second)

        factory.close()
        assertNotSame(second, factory.createHomeClient(user("second")))
    }

    @Test
    fun staleClientsCannotReopenManagedAccounts() = runTest {
        val first = user("first")
        val second = user("second")
        factory.openSession(first) { error("未预期刷新") }
        val stale = factory.createUserClient(first)
        factory.openSession(second) { error("未预期刷新") }
        val current = factory.createUserClient(second)
        assertTrue(stale.getUserInfo().exceptionOrNull() is MiotAuthException)
        assertTrue(factory.createUserClient(first).getUserInfo().exceptionOrNull() is MiotAuthException)
        assertSame(current, factory.createUserClient(second))

        factory.close()
        assertTrue(current.getUserInfo().exceptionOrNull() is MiotAuthException)
        assertTrue(factory.createUserClient(second).getUserInfo().exceptionOrNull() is MiotAuthException)
    }

    private fun user(id: String) = MiotUser(
        userId = id,
        cUserId = "c-$id",
        nonce = 0,
        ssecurity = "c2VjcmV0",
        psecurity = "",
        passToken = "pass-$id",
        serviceToken = "service-$id",
        deviceId = "device-$id",
    )
}
