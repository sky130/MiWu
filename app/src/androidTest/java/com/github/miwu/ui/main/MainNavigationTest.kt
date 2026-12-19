package com.github.miwu.ui.main

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.miwu.platform.tile.DeviceTileService
import com.github.miwu.platform.tile.SceneTileService
import com.github.miwu.ui.edit.EditFavoriteActivity
import com.github.miwu.ui.edit.EditSceneActivity
import com.github.miwu.ui.login.LoginActivity
import com.github.miwu.ui.splash.SplashActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainNavigationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun tileConfigurationActionsResolveToExactlyOneExportedEntryEach() {
        val pm = context.packageManager
        val entries = listOf(
            Triple(DeviceTileService::class.java, ACTION_EDIT_FAVORITES, EditFavoriteActivity::class.java),
            Triple(SceneTileService::class.java, ACTION_EDIT_SCENES, SplashActivity::class.java),
        )
        for ((service, action, activity) in entries) {
            val info = pm.getServiceInfo(ComponentName(context, service), PackageManager.GET_META_DATA)
            assertEquals(action, info.metaData.getString("com.google.android.clockwork.tiles.PROVIDER_CONFIG_ACTION"))
            val request = Intent(action).setPackage(context.packageName)
                .addCategory("com.google.android.clockwork.tiles.category.PROVIDER_CONFIG")
            val resolved = pm.queryIntentActivities(request, PackageManager.MATCH_DEFAULT_ONLY).single().activityInfo
            assertEquals(activity.name, resolved.name)
            assertTrue(resolved.exported)
        }
        for (activity in listOf(MainActivity::class.java, EditSceneActivity::class.java)) {
            assertFalse(pm.getActivityInfo(ComponentName(context, activity), 0).exported)
        }
    }

    @Test
    fun loginPreservesOnlyTheRequestedTileDestination() {
        for (action in listOf(ACTION_EDIT_FAVORITES, ACTION_EDIT_SCENES)) {
            val source = Intent(action).putExtra("did", "ignored").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
            val login = context.loginIntent(source)
            assertEquals(LoginActivity::class.java.name, login.component?.className)
            assertEquals(action, login.action)
            assertNull(login.extras)
            assertEquals(0, login.flags)
            for (request in listOf(source, login)) {
                val target = context.destinationIntent(request)
                assertNull(target.extras)
                if (action == ACTION_EDIT_SCENES) {
                    assertEquals(EditSceneActivity::class.java.name, target.component?.className)
                    assertNull(target.action)
                    assertEquals(0, target.flags)
                } else {
                    assertEquals(MainActivity::class.java.name, target.component?.className)
                    assertEquals(ACTION_EDIT_FAVORITES, target.action)
                    assertEquals(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP, target.flags)
                }
            }
        }
    }

    @Test
    fun launcherAndUnrecognizedActionsKeepDefaultNavigation() {
        for (action in listOf(Intent.ACTION_MAIN, "unknown", null)) {
            val source = Intent(action).putExtra("openDeviceList", true).putExtra("openSceneList", true)
            val target = context.destinationIntent(source)
            assertEquals(MainActivity::class.java.name, target.component?.className)
            assertNull(context.loginIntent(source).action)
            assertNull(target.action)
            assertNull(target.extras)
            assertEquals(0, target.flags)
        }
    }
}
