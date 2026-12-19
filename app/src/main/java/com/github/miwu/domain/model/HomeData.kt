package com.github.miwu.domain.model

import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.miot.MiotHome
import miwu.miot.model.miot.MiotRoom
import miwu.miot.model.miot.MiotScene

enum class SceneLoadState { LOADING, READY, ERROR }

data class SceneTarget(val sessionId: Long, val homeId: String, val ownerId: Long)

data class HomeData(
    val home: MiotHome,
    val rooms: Map<String, List<MiotDevice>>,
    val scenes: List<MiotScene>,
    val devices: List<MiotDevice>,
    val roomMap: Map<String, MiotRoom>,
    val sessionId: Long,
    val sceneLoadState: SceneLoadState = SceneLoadState.READY,
) {
    fun sceneTarget() = SceneTarget(sessionId, home.id, home.uid)
}
