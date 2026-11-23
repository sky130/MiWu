package miwu.miot.model.login

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LoginQrCodeTest {
    @Test
    fun prefersLongPollingQrData() {
        val result = LoginQrCode(
            code = 0,
            desc = "成功",
            description = "成功",
            loginUrl = "https://account.test/login",
            lp = "https://account.test/lp",
            qr = "https://account.test/qr",
            result = "ok",
        ).toQrCode()

        assertEquals("https://account.test/lp", result?.data)
        assertEquals("https://account.test/login", result?.loginUrl)
    }

    @Test
    fun fallsBackToQrWhenLongPollingValueIsMissing() {
        val result = LoginQrCode(
            code = 0,
            desc = "成功",
            description = "成功",
            loginUrl = "https://account.test/login",
            qr = "https://account.test/qr",
            result = "ok",
        ).toQrCode()

        assertEquals("https://account.test/qr", result?.data)
    }

    @Test
    fun rejectsBlankQrFields() {
        val result = LoginQrCode(
            code = 0,
            desc = "成功",
            description = "成功",
            loginUrl = " ",
            lp = "https://account.test/lp",
            result = "ok",
        ).toQrCode()

        assertNull(result)
    }

    @Test
    fun rejectsBusinessErrorEvenWhenFieldsArePresent() {
        val result = LoginQrCode(
            code = 70016,
            desc = "需要验证",
            description = "需要验证",
            loginUrl = "https://account.test/login",
            lp = "https://account.test/lp",
            result = "error",
        ).toQrCode()

        assertNull(result)
    }
}
