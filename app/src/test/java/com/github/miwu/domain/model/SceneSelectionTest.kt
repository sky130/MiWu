package com.github.miwu.domain.model

import miwu.miot.model.miot.MiotScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneSelectionTest {
    private val scene = MiotScene(
        authed = emptyList(), createTime = "", enable = true, iconUrl = "", lastEditTime = "",
        name = "回家", sceneAction = MiotScene.SceneAction(emptyList(), 0), sceneId = "1",
        tags = MiotScene.Tags(), templateId = "", type = 0, version = 0,
    )
    private val scenes = (1..6).map { scene.copy(sceneId = it.toString()) }

    @Test
    fun automaticSelectionSkipsEmptyAndDuplicateIdsBeforeTakingFour() {
        val available = listOf(scene.copy(sceneId = " "), scene) + scenes
        assertEquals(scenes.take(4), selectedScenes(available, null))
    }

    @Test
    fun emptyAndDeletedSelectionsDoNotAddUnrequestedScenes() {
        assertTrue(selectedScenes(scenes, emptyList()).isEmpty())
        assertTrue(selectedScenes(scenes, listOf("gone")).isEmpty())
        assertEquals(listOf(scene), selectedScenes(scenes, listOf("gone", "1")))
    }

    @Test
    fun customOrderUsesLatestSceneDataAndDisambiguatesEqualNamesById() {
        val renamed = scenes.last().copy(name = "到家", iconUrl = "https://example.org/home.png")
        val available = scenes.dropLast(1) + renamed
        val ids = listOf("6", "6", "", "3", "gone", "1", "4", "5")
        assertEquals(listOf(renamed, scenes[2], scene, scenes[3]), selectedScenes(available, ids))
    }
}
