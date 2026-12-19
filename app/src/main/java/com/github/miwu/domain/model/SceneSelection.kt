package com.github.miwu.domain.model

import kotlinx.serialization.Serializable
import miwu.miot.model.miot.MiotScene

const val MAX_TILE_SCENES = 4

@Serializable
data class SceneSelectionKey(val userId: String, val homeId: String, val ownerId: Long)

/** A missing selection uses the first scenes. An explicitly empty selection stays empty. */
fun selectedScenes(scenes: List<MiotScene>, sceneIds: List<String>?): List<MiotScene> {
    val available = scenes.asSequence().filter { it.sceneId.isNotBlank() }.distinctBy { it.sceneId }
    if (sceneIds == null) return available.take(MAX_TILE_SCENES).toList()

    val byId = available.associateBy { it.sceneId }
    return sceneIds.asSequence().distinct().mapNotNull(byId::get).take(MAX_TILE_SCENES).toList()
}
