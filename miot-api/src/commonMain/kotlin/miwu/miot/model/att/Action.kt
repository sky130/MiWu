package miwu.miot.model.att

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonTransformingSerializer
import kotlinx.serialization.serializer
import miwu.miot.model.JsonAnySerializer
import miwu.miot.model.MiotResponse

typealias ActionList = ArrayList<Action>

@Serializable
data class ActionResponse(
    val code: Int,
    val message: String = "",
    @Serializable(with = ActionResultSerializer::class) val result: ActionList? = null,
) {
    fun toMiotResponse() = MiotResponse(code, message, result)
}

/** 云端单次动作可返回对象，已有设备也会返回数组。 */
private object ActionResultSerializer : JsonTransformingSerializer<ActionList>(serializer<ActionList>()) {
    override fun transformDeserialize(element: JsonElement) =
        if (element is JsonObject) JsonArray(listOf(element)) else element
}

@Serializable
data class Action(
    @SerialName("did") val did: String,
    @SerialName("iid") val iid: String = "",
    @SerialName("siid") val siid: Int,
    @SerialName("aiid") val aiid: Int,
    @SerialName("out") val out: ArrayList<@Serializable(with = JsonAnySerializer::class) Any> = arrayListOf(),
    @SerialName("code") val code: Int,
    @SerialName("exe_time") val exeTime: Int = 0,
)
