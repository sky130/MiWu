package miwu.miot.model

import miwu.miot.exception.MiotBusinessException
import miwu.miot.exception.MiotParseException
import miwu.miot.model.att.Action
import miwu.miot.model.att.ActionList
import miwu.miot.model.att.PropertyList
import miwu.miot.model.request.ActionBody
import miwu.miot.model.request.SetParams

fun <T> MiotResponse<T>.requireSuccess(operation: String): MiotSuccess<T> {
    if (code != 0) throw MiotBusinessException(code, "$operation failed: $message")
    return MiotSuccess(
        result ?: throw MiotBusinessException(
            code = code,
            message = "$operation failed: response result is missing",
        )
    )
}

fun MiotResponse<*>.requireCodeSuccess(operation: String) {
    if (code != 0) throw MiotBusinessException(code, "$operation failed: $message")
}

// 写入和动作的单项结果中，1 表示已受理，不能用它判断属性已生效。
private fun Int.isCommandAccepted() = this == 0 || this == 1

fun MiotResponse<PropertyList>.requirePropertySuccess(operation: String): MiotSuccess<PropertyList> {
    val success = requireSuccess(operation)
    success.result.firstOrNull { it.code != 0 }?.let {
        throw MiotBusinessException(it.code, "$operation failed for siid=${it.siid}, piid=${it.piid}")
    }
    return success
}

internal fun MiotResponse<PropertyList>.requireWriteSuccess(operation: String, params: Array<SetParams.Att>) {
    val entries = requireSuccess(operation).result
    for (param in params) {
        val entry = entries.singleOrNull {
            it.did == param.did && it.siid == param.siid && it.piid == param.piid
        } ?: throw MiotParseException("$operation missing result for siid=${param.siid}, piid=${param.piid}")
        if (!entry.code.isCommandAccepted()) {
            throw MiotBusinessException(entry.code, "$operation failed for siid=${entry.siid}, piid=${entry.piid}")
        }
    }
}

fun MiotResponse<ActionList>.actionOutputOrUnit(operation: String): Any {
    val actions = requireSuccess(operation).result
    actions.forEach { it.requireAccepted(operation) }
    return actions.firstOrNull()?.out?.takeIf { it.isNotEmpty() } ?: Unit
}

/** 单次动作只能消费本次请求的回执。没有输出参数的成功动作仍然有回执。 */
internal fun MiotResponse<ActionList>.actionOutput(operation: String, request: ActionBody.Action): Any {
    val action = requireSuccess(operation).result.singleOrNull()
    if (action == null || action.did != request.did || action.siid != request.siid || action.aiid != request.aiid) {
        throw MiotParseException("$operation missing result for siid=${request.siid}, aiid=${request.aiid}")
    }
    action.requireAccepted(operation)
    return action.out.takeIf { it.isNotEmpty() } ?: Unit
}

private fun Action.requireAccepted(operation: String) {
    if (!code.isCommandAccepted()) {
        throw MiotBusinessException(code, "$operation failed for siid=$siid, aiid=$aiid")
    }
}
