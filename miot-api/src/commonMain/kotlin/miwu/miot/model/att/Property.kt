package miwu.miot.model.att

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import miwu.miot.model.JsonAnySerializer

typealias PropertyList = ArrayList<Property>

@Serializable
data class Property(
    // 单个失败项可能缺少设备标识，保留同批次其他属性的读数。
    @SerialName("did") val did: String = "",
    @SerialName("iid") val iid: String = "",
    @SerialName("siid") val siid: Int,
    @SerialName("piid") val piid: Int,
    @SerialName("value") val value: @Serializable(with = JsonAnySerializer::class) Any? = null,
    @SerialName("code") val code: Int,
    @SerialName("updateTime") val updateTime: Long? = null,
    @SerialName("exe_time") val exeTime: Int = 0,
)
