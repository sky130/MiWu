package com.github.miwu.platform.tile

import android.app.ActivityManager
import android.content.Context
import android.widget.Toast
import androidx.annotation.MainThread
import androidx.core.app.NotificationManagerCompat
import androidx.wear.tiles.TileService
import com.github.miwu.R
import com.github.miwu.di.AppScope
import com.github.miwu.domain.repository.AccountRepository
import com.github.miwu.domain.repository.DeviceIconRepository
import com.github.miwu.domain.repository.FavoriteDeviceRepository
import com.github.miwu.domain.repository.HomeRepository
import com.github.miwu.domain.repository.SceneSelectionRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import miwu.dispatchers.UiDispatcher
import org.koin.core.annotation.Singleton

@Singleton(createdAtStart = true)
class TileRefreshCoordinator(
    context: Context,
    accountRepository: AccountRepository,
    favoriteDeviceRepository: FavoriteDeviceRepository,
    deviceIconRepository: DeviceIconRepository,
    homeRepository: HomeRepository,
    selectionRepository: SceneSelectionRepository,
    sceneController: SceneTileController,
    @UiDispatcher uiDispatcher: CoroutineDispatcher,
    @AppScope applicationScope: CoroutineScope,
) {
    init {
        val updater = TileService.getUpdater(context)
        combine(
            accountRepository.loginState,
            favoriteDeviceRepository.devices,
            deviceIconRepository.icons,
        ) { _, _, _ -> Unit }
            .onEach { updater.requestUpdate(DeviceTileService::class.java) }
            .launchIn(applicationScope)

        combine(
            accountRepository.loginState,
            homeRepository.currentHome,
            selectionRepository.selections,
        ) { _, _, _ -> Unit }
            .onEach { updater.requestUpdate(SceneTileService::class.java) }
            .launchIn(applicationScope)

        // A TileService can be unbound before the scene request finishes.
        applicationScope.launch(uiDispatcher, start = CoroutineStart.UNDISPATCHED) {
            sceneController.results.collect { event ->
                if (!context.showSceneResult(event.result) && sceneController.setNotice(event, true)) {
                    updater.requestUpdate(SceneTileService::class.java)
                    launch {
                        delay(2_500L)
                        if (sceneController.setNotice(event, false)) {
                            updater.requestUpdate(SceneTileService::class.java)
                        }
                    }
                }
            }
        }
    }
}

@MainThread
internal fun Context.showSceneResult(result: SceneResult): Boolean {
    // Wear suppresses background toasts when notifications are off, including new Android 13+ installs.
    if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
        val process = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(process)
        if (process.importance > ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) return false
    }
    Toast.makeText(applicationContext, result.message, Toast.LENGTH_SHORT).show()
    return true
}

internal val SceneResult.message: Int
    get() = when (this) {
        SceneResult.SENT -> R.string.tile_scene_sent
        SceneResult.FAILURE -> R.string.tile_scene_failure
        SceneResult.UNKNOWN -> R.string.tile_scene_unknown
    }
