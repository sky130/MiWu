package miwu.miot.model.login

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import miwu.miot.exception.MiotAuthException
import miwu.miot.exception.MiotBusinessException

class LocationTest {
    @Test
    fun knownCredentialErrorsRemainAuthErrors() {
        val error = assertFailsWith<MiotAuthException> {
            location(code = 70016).getOrThrowAuthException()
        }

        assertEquals("Invalid username or password", error.message)
    }

    @Test
    fun unknownPreflightCodeIsPreservedAsBusinessError() {
        val error = assertFailsWith<MiotBusinessException> {
            location(code = 12345).getOrThrowAuthException()
        }

        assertEquals(12345, error.code)
    }

    private fun location(code: Int) = Location(
        code = code,
        location = "https://account.test/location",
        ssecurity = "security",
    )
}
