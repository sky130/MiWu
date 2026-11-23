package miwu.miot.model.login

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import miwu.miot.exception.MiotBusinessException
import miwu.miot.exception.MiotAuthException

@Serializable
data class Location(
    @SerialName("code") val code: Int = -1,
    @SerialName("qs") val qs: String? = "",
    @SerialName("sid") val sid: String? = "",
    @SerialName("_sign") val sign: String? = "",
    @SerialName("callback") val callback: String? = "",
    @SerialName("location") val location: String = "",
    @SerialName("ssecurity") val ssecurity: String = ""
) {
    fun getOrThrowAuthException(): Location {
        throw when (code) {
            20003 -> MiotAuthException("Invalid UserName")
            22009 -> MiotAuthException("Package Name Denied Exception")
            70002 -> MiotAuthException.invalidCredentials()
            70016 -> MiotAuthException.invalidCredentials()
            81003 -> MiotAuthException.needVerification()
            87001 -> MiotAuthException.needVerification()
            0 -> null
            else -> MiotBusinessException(code, "Login preflight failed with code: $code")
        } ?: return this
    }
}
