package com.github.miwu.data.metadata

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import com.github.miwu.di.AppScope
import miwu.dispatchers.IoDispatcher
import com.github.miwu.domain.repository.DeviceIconRepository
import com.github.miwu.domain.repository.DeviceMetadataRepository
import com.github.miwu.domain.repository.FavoriteDeviceRepository
import com.github.miwu.utils.Logger
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
import org.koin.core.annotation.Singleton

@Singleton
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DeviceIconRepositoryImpl(
    favoriteDeviceRepository: FavoriteDeviceRepository,
    metadataRepository: DeviceMetadataRepository,
    private val httpClient: HttpClient,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @AppScope applicationScope: CoroutineScope,
) : DeviceIconRepository {
    private val logger = Logger()
    private val mutableIcons = MutableStateFlow<Map<String, ByteArray>>(emptyMap())
    override val icons: StateFlow<Map<String, ByteArray>> = mutableIcons.asStateFlow()

    init {
        combine(favoriteDeviceRepository.devices, metadataRepository.metadata) { devices, metadata ->
            devices.map { it.model }.distinct() to metadata
        }
            .mapLatest { (models, metadata) ->
                models.toSet() to loadMissingIcons(models, metadata.icons)
            }
            .onEach { (activeModels, loaded) ->
                mutableIcons.value = mutableIcons.value
                    .filterKeys(activeModels::contains)
                    .plus(loaded)
            }
            .launchIn(applicationScope)
    }

    private suspend fun loadMissingIcons(
        models: List<String>,
        iconUrls: Map<String, String>,
    ): Map<String, ByteArray> = withContext(ioDispatcher) {
        buildMap {
            models.forEach { model ->
                currentCoroutineContext().ensureActive()
                if (mutableIcons.value.containsKey(model)) return@forEach
                val url = iconUrls[model] ?: return@forEach
                try {
                    deviceThumbnail(httpClient.get(url).bodyAsBytes())?.let { put(model, it) }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    logger.warn("load icon failed: model={}, message={}", model, error.message)
                }
            }
        }
    }
}

// Decode once on the repository's IO dispatcher. Keep transparency and limit the Tile IPC payload.
internal fun deviceThumbnail(data: ByteArray): ByteArray? {
    val size = DeviceIconRepository.ICON_SIZE_PX
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(data, 0, data.size, options)
    val longest = maxOf(options.outWidth, options.outHeight)
    if (longest <= 0) return null
    options.inJustDecodeBounds = false
    options.inSampleSize = Integer.highestOneBit((longest / size).coerceAtLeast(1))
    val source = BitmapFactory.decodeByteArray(data, 0, data.size, options) ?: return null
    return tileThumbnail(source)
}

internal fun tileThumbnail(source: Bitmap): ByteArray? {
    val size = DeviceIconRepository.ICON_SIZE_PX
    val thumbnail = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val transform = Matrix().apply {
        setRectToRect(
            RectF(0f, 0f, source.width.toFloat(), source.height.toFloat()),
            RectF(0f, 0f, size.toFloat(), size.toFloat()),
            Matrix.ScaleToFit.CENTER,
        )
    }
    Canvas(thumbnail).drawBitmap(source, transform, Paint(Paint.FILTER_BITMAP_FLAG))
    val output = ByteArrayOutputStream()
    return if (thumbnail.compress(Bitmap.CompressFormat.PNG, 100, output)) output.toByteArray() else null
}
