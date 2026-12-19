package com.github.miwu.platform.tile

import android.content.Context
import androidx.wear.protolayout.ResourceBuilders.Resources
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.tiles.RequestBuilders.ResourcesRequest
import androidx.wear.tiles.RequestBuilders.TileRequest
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileService
import androidx.wear.tiles.tooling.preview.Preview
import androidx.wear.tiles.tooling.preview.TilePreviewData
import androidx.wear.tooling.preview.devices.WearDevices
import com.github.miwu.BuildConfig
import com.github.miwu.R
import com.github.miwu.domain.repository.AccountRepository
import com.github.miwu.domain.repository.DeviceIconRepository
import com.github.miwu.domain.repository.FavoriteDeviceRepository
import com.github.miwu.mock.GeneratedMockDevices
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import org.koin.android.ext.android.inject

class DeviceTileService : TileService() {
    private val favorites: FavoriteDeviceRepository by inject()
    private val icons: DeviceIconRepository by inject()
    private val account: AccountRepository by inject()

    private var lastResources: Resources? = null

    private fun content() = DeviceTileContent.from(
        account.loginState.value,
        favorites.devices.value,
        BuildConfig.DEBUG && GeneratedMockDevices.enabled,
        icons.icons.value,
    )

    override fun onTileRequest(requestParams: TileRequest): ListenableFuture<Tile> {
        val content = content()
        // Keep the images paired with this layout if a download completes between requests.
        lastResources = content.resources()
        return Futures.immediateFuture(content.tile(this, requestParams))
    }

    override fun onTileResourcesRequest(requestParams: ResourcesRequest) = Futures.immediateFuture(
        lastResources?.takeIf { it.version == requestParams.version } ?: content().resources()
    )
}

private fun DeviceTileContent.tile(context: Context, request: TileRequest): Tile {
    val layout = MiwuTileLayout(context, request.deviceConfiguration).build(this)
    return Tile.Builder()
        .setResourcesVersion(version)
        .setTileTimeline(Timeline.fromLayoutElement(layout))
        .build()
}

@Preview(device = WearDevices.LARGE_ROUND)
@Preview(device = WearDevices.SMALL_ROUND)
fun deviceTilePreview(context: Context): TilePreviewData {
    val content = DeviceTileContent(
        listOf(
            TileDevice("light", "卧室灯", R.drawable.ic_brightness),
            TileDevice("switch", "客厅开关", R.drawable.ic_power),
            TileDevice("vacuum", "扫地机", R.drawable.ic_tile_vacuum),
            TileDevice("speaker", "音箱", R.drawable.ic_volume),
        )
    )
    return TilePreviewData(
        onTileResourceRequest = { content.resources() },
        onTileRequest = { content.tile(context, it) },
    )
}
