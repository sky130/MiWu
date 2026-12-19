package com.github.miwu.platform.tile

import android.content.Context
import androidx.annotation.MainThread
import androidx.wear.protolayout.ResourceBuilders.Resources
import androidx.wear.tiles.TileService
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.github.miwu.R
import com.github.miwu.data.metadata.tileThumbnail
import com.github.miwu.di.AppScope
import com.github.miwu.domain.repository.DeviceIconRepository
import com.github.miwu.utils.runCatchingSuspend
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import miwu.dispatchers.IoDispatcher
import miwu.dispatchers.UiDispatcher
import org.koin.core.annotation.Singleton

@Singleton
class SceneTileIcons(
    private val context: Context,
    @AppScope private val scope: CoroutineScope,
    @UiDispatcher private val uiDispatcher: CoroutineDispatcher,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    // Only keep visible URLs. A missing key is loading, a null value is a failed request.
    private val images = mutableMapOf<String, ByteArray?>()
    private val loading = mutableMapOf<String, Job>()

    @MainThread
    fun resources(content: SceneTileContent): Resources {
        val urls = content.items.map { it.iconUrl }.filter { it.isNotBlank() }.toSet()
        images.keys.retainAll(urls)
        (loading.keys - urls).forEach { loading.remove(it)?.cancel() }
        for (url in urls) {
            if (url in images || url in loading) continue
            loading[url] = scope.launch(uiDispatcher) {
                images[url] = withContext(ioDispatcher) { load(url) }
                loading.remove(url)
                if (loading.isEmpty()) {
                    TileService.getUpdater(context).requestUpdate(SceneTileService::class.java)
                }
            }
        }
        return content.resources(images)
    }

    @MainThread
    fun retryFailedOnEnter() {
        images.values.removeAll { it == null }
    }

    private suspend fun load(url: String): ByteArray? = runCatchingSuspend {
        // Share Glide's source cache with the scene list. ProtoLayout needs a software PNG.
        val glide = Glide.with(context)
        val size = DeviceIconRepository.ICON_SIZE_PX
        val target = glide.asBitmap().load(GlideUrl(url)).disallowHardwareConfig().fitCenter().submit(size, size)
        try {
            tileThumbnail(runInterruptible { target.get(8, TimeUnit.SECONDS) })
        } finally {
            glide.clear(target)
        }
    }.getOrNull()
}

internal val SceneTileItem.imageId get() = "scene:$sceneId"

internal fun SceneTileContent.resources(icons: Map<String, ByteArray?> = emptyMap()): Resources {
    val builder = Resources.Builder()
    if (items.isEmpty()) builder.addIdToImageMapping("empty", tileDrawable(R.drawable.ic_miwu))
    val versions = items.associate { item ->
        val png = icons[item.iconUrl]
        val fallback = if (item.iconUrl.isBlank() || item.iconUrl in icons) {
            R.drawable.ic_miot_scene
        } else {
            R.drawable.ic_miwu_placeholder
        }
        builder.addIdToImageMapping(item.imageId, png?.let(::tilePng) ?: tileDrawable(fallback))
        item.imageId to (png?.contentHashCode() ?: fallback)
    }
    return builder.setVersion("scenes-3-${versions.hashCode().toUInt()}").build()
}
