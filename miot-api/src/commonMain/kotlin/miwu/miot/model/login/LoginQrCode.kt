package miwu.miot.model.login

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LoginQrCode(
    @SerialName("code") val code: Int = -1,
    @SerialName("desc") val desc: String = "",
    @SerialName("description") val description: String = "",
    @SerialName("loginUrl") val loginUrl: String? = null,
    @SerialName("lp") val lp: String? = null,
    @SerialName("qr") val qr: String? = null,
    @SerialName("result") val result: String = "",
    @SerialName("sl") val sl: String? = null,
    @SerialName("timeInterval") val timeInterval: Int? = null,
    @SerialName("timeout") val timeout: Int? = null
) {
    fun toQrCode(): QrCode? {
        if (code != 0) return null
        // Passport 的 loginUrl 才是二维码内容；lp 是等待扫码结果的长轮询接口。
        // `qr` 是二维码图片资源地址，不是可扫描内容。
        val content = loginUrl?.takeIf(String::isNotBlank) ?: return null
        val pollUrl = lp?.takeIf(String::isNotBlank) ?: return null
        return QrCode(
            content = content,
            pollUrl = pollUrl,
            timeoutSeconds = timeout?.takeIf { it > 0 },
        )
    }

    @Serializable
    data class QrCode(
        val content: String,
        val pollUrl: String,
        val timeoutSeconds: Int? = null,
    )
}

