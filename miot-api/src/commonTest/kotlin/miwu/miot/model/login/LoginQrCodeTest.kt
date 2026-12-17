package miwu.miot.model.login

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LoginQrCodeTest {
    @Test
    fun usesLoginUrlAsQrContentAndLpAsPollEndpoint() {
        val result = LoginQrCode(
            code = 0,
            desc = "成功",
            description = "成功",
            loginUrl = "https://account.test/qr-content",
            lp = "https://lp.test/poll",
            qr = "https://account.test/qr.png",
            result = "ok",
            timeout = 300,
        ).toQrCode()

        assertEquals("https://account.test/qr-content", result?.content)
        assertEquals("https://lp.test/poll", result?.pollUrl)
        assertEquals(300, result?.timeoutSeconds)
    }

    @Test
    fun rejectsMissingLongPollingEndpointEvenWhenQrImageExists() {
        val result = LoginQrCode(
            code = 0,
            desc = "成功",
            description = "成功",
            loginUrl = "https://account.test/qr-content",
            qr = "https://account.test/qr.png",
            result = "ok",
        ).toQrCode()

        assertNull(result)
    }

    @Test
    fun rejectsBlankFieldsAndNonPositiveTimeoutIsIgnored() {
        val blankContent = LoginQrCode(
            code = 0,
            loginUrl = " ",
            lp = "https://lp.test/poll",
        ).toQrCode()
        val blankPollEndpoint = LoginQrCode(
            code = 0,
            loginUrl = "https://account.test/qr-content",
            lp = " ",
        ).toQrCode()
        val noTimeout = LoginQrCode(
            code = 0,
            loginUrl = "https://account.test/qr-content",
            lp = "https://lp.test/poll",
            timeout = 0,
        ).toQrCode()

        assertNull(blankContent)
        assertNull(blankPollEndpoint)
        assertNull(noTimeout?.timeoutSeconds)
    }

    @Test
    fun rejectsBusinessErrorEvenWhenFieldsArePresent() {
        val result = LoginQrCode(
            code = 70016,
            desc = "需要验证",
            description = "需要验证",
            loginUrl = "https://account.test/qr-content",
            lp = "https://lp.test/poll",
            qr = "https://account.test/qr.png",
            result = "error",
        ).toQrCode()

        assertNull(result)
    }
}
