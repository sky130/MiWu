package com.github.miwu.domain.repository

import kotlinx.coroutines.flow.StateFlow

interface DeviceIconRepository {
    /** Square PNG thumbnails keyed by MIoT model. */
    val icons: StateFlow<Map<String, ByteArray>>

    companion object {
        const val ICON_SIZE_PX = 96
    }
}
