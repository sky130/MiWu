package com.github.miwu.data.settings

import android.content.Context
import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.miwu.domain.model.SceneSelectionKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SceneSelectionRepositoryTest {
    @Test
    fun restoresLatestOrderAndExplicitEmptySelectionIndependentlyForEachUserAndHome() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = target.getSharedPreferences("scene_selection_test", Context.MODE_PRIVATE)
        val context = object : ContextWrapper(target) {
            override fun getSharedPreferences(name: String?, mode: Int) = preferences
        }
        val home = SceneSelectionKey("1", "2", 3)
        val otherUser = home.copy(userId = "4")
        val otherHome = home.copy(homeId = "5")
        val otherOwner = home.copy(ownerId = 6)
        preferences.edit().clear().commit()
        try {
            val repository = SceneSelectionRepositoryImpl(context)
            assertNull(repository.selections.value[home])
            repository.save(home, listOf("1", "2"))
            repository.save(otherUser, listOf("3"))
            repository.save(otherHome, listOf("4"))
            repository.save(otherOwner, emptyList())
            repository.save(home, listOf("2", "2", " ", "1", "6", "5", "7"))
            val expected = mapOf(
                home to listOf("2", "1", "6", "5"),
                otherUser to listOf("3"),
                otherHome to listOf("4"),
                otherOwner to emptyList(),
            )
            assertEquals(expected, repository.selections.value)
            preferences.edit().putString("invalid", "{").commit()
            assertEquals(expected, SceneSelectionRepositoryImpl(context).selections.value)
        } finally {
            preferences.edit().clear().commit()
        }
    }
}
