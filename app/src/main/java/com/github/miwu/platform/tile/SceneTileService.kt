package com.github.miwu.platform.tile

import android.content.Context
import androidx.wear.protolayout.ResourceBuilders.Resources
import androidx.wear.protolayout.StateBuilders.State
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.tiles.EventBuilders.TileInteractionEvent
import androidx.wear.tiles.EventBuilders.TileRemoveEvent
import androidx.wear.tiles.RequestBuilders.ResourcesRequest
import androidx.wear.tiles.RequestBuilders.TileRequest
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileService
import androidx.wear.tiles.tooling.preview.Preview
import androidx.wear.tiles.tooling.preview.TilePreviewData
import androidx.wear.tooling.preview.devices.WearDevices
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import org.koin.android.ext.android.inject

class SceneTileService : TileService() {
    private val controller: SceneTileController by inject()
    private val icons: SceneTileIcons by inject()
    private var lastResources: Resources? = null

    override fun onTileRequest(requestParams: TileRequest): ListenableFuture<Tile> {
        val content = controller.request(requestParams.tileId, requestParams.currentState.lastClickableId)
        val resources = icons.resources(content)
        lastResources = resources
        return Futures.immediateFuture(content.tile(this, requestParams, resources.version))
    }

    override fun onTileResourcesRequest(requestParams: ResourcesRequest) = Futures.immediateFuture(
        lastResources?.takeIf { it.version == requestParams.version }
            ?: icons.resources(controller.request(requestParams.tileId, ""))
    )

    override fun onRecentInteractionEventsAsync(events: List<TileInteractionEvent>): ListenableFuture<Void> {
        // A cached Tile can outlive the process that issued its click IDs.
        if (events.lastOrNull()?.eventType == TileInteractionEvent.ENTER) {
            icons.retryFailedOnEnter()
            getUpdater(this).requestUpdate(SceneTileService::class.java)
        }
        return super.onRecentInteractionEventsAsync(events)
    }

    override fun onTileRemoveEvent(requestParams: TileRemoveEvent) {
        controller.remove(requestParams.tileId)
        super.onTileRemoveEvent(requestParams)
    }
}

private fun SceneTileContent.tile(context: Context, request: TileRequest, version: String): Tile {
    val layout = MiwuTileLayout(context, request.deviceConfiguration).build(this)
    return Tile.Builder()
        .setResourcesVersion(version)
        .setState(State.Builder().build())
        .setTileTimeline(Timeline.fromLayoutElement(layout))
        .build()
}

@Preview(device = WearDevices.LARGE_ROUND)
@Preview(device = WearDevices.SMALL_ROUND)
fun sceneTilePreview(context: Context): TilePreviewData {
    val items = listOf("回家", "离家", "一键扫地", "晚安").mapIndexed { index, name ->
        SceneTileItem(index.toString(), name, "preview-$index")
    }
    val content = SceneTileContent(items)
    val resources = content.resources()
    return TilePreviewData(
        onTileResourceRequest = { resources },
        onTileRequest = { content.tile(context, it, resources.version) },
    )
}
