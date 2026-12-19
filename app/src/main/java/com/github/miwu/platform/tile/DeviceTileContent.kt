package com.github.miwu.platform.tile

import androidx.annotation.DrawableRes
import androidx.wear.protolayout.ResourceBuilders.Resources
import com.github.miwu.R
import com.github.miwu.domain.model.LoginState
import miwu.miot.model.miot.MiotDevice
import miwu.support.mock.MOCK_PREFIX
import miwu.support.urn.Urn

@DrawableRes
private fun fallbackIcon(spec: String?): Int {
    val type = spec?.removePrefix(MOCK_PREFIX)?.let { runCatching { Urn.parseFrom(it).name }.getOrNull() }
    return when (type) {
        "light", "night-light", "ceiling-light" -> R.drawable.ic_brightness
        "switch", "outlet", "relay", "card-switch" -> R.drawable.ic_power
        "vacuum", "vacuum-cleaner" -> R.drawable.ic_tile_vacuum
        "speaker" -> R.drawable.ic_volume
        "fan" -> R.drawable.ic_fan
        else -> R.drawable.ic_miwu_placeholder
    }
}

internal class TileDevice(
    val did: String,
    val name: String,
    @get:DrawableRes val fallback: Int,
    val image: ByteArray? = null,
    model: String = "",
) {
    val imageId = if (image == null) "drawable:$fallback" else "model:$model"
}

internal class DeviceTileContent(
    val devices: List<TileDevice>,
    val emptyMessage: Int = R.string.tile_no_devices,
) {
    private val images = devices.associateBy { it.imageId }
    val version = "favorites-4-" + images.mapValues { it.value.image.contentHashCode() }.hashCode().toUInt()

    fun resources(): Resources {
        val builder = Resources.Builder().setVersion(version)
        if (devices.isEmpty()) {
            builder.addIdToImageMapping("empty", tileDrawable(R.drawable.ic_miwu))
        }
        for ((id, device) in images) {
            val resource = device.image?.let(::tilePng) ?: tileDrawable(device.fallback)
            builder.addIdToImageMapping(id, resource)
        }
        return builder.build()
    }

    companion object {
        fun from(
            login: LoginState,
            favorites: List<MiotDevice>,
            mockEnabled: Boolean,
            icons: Map<String, ByteArray>,
        ): DeviceTileContent {
            if (login == LoginState.Loading) return DeviceTileContent(emptyList(), R.string.loading)
            if (login.sessionId == null) return DeviceTileContent(emptyList(), R.string.tile_login_required)
            val devices = favorites.asSequence()
                .filter { mockEnabled || !it.specType.orEmpty().startsWith(MOCK_PREFIX) }
                .take(4)
                .map {
                    TileDevice(
                        did = it.did,
                        name = it.name.ifBlank { it.model },
                        fallback = fallbackIcon(it.specType),
                        image = icons[it.model],
                        model = it.model,
                    )
                }
                .toList()
            return DeviceTileContent(devices)
        }
    }
}
