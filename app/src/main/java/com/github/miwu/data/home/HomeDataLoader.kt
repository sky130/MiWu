package com.github.miwu.data.home

import com.github.miwu.BuildConfig
import com.github.miwu.domain.model.HomeData
import com.github.miwu.domain.repository.SettingsRepository
import com.github.miwu.mock.GeneratedMockDevices
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import miwu.dispatchers.IoDispatcher
import miwu.miot.client.MiotHomeClient
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.miot.MiotHome
import miwu.miot.model.miot.MiotRoom
import miwu.miot.model.miot.MiotScene
import org.koin.core.annotation.Singleton

@Singleton
class HomeDataLoader(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val settingsRepository: SettingsRepository,
) {
    class LoadedHome(val data: HomeData, val roomByDevice: Map<String, String>)

    suspend fun load(client: MiotHomeClient, home: MiotHome, sessionId: Long): LoadedHome = withContext(ioDispatcher) {
        val remoteDevices = client.getDevices(home).getOrThrow().result.deviceInfo.orEmpty()
        val mockDevices = getMockDevices()
        val mockRooms = getMockRooms()
        val devices = (remoteDevices + mockDevices).distinctBy(MiotDevice::did)
        val deviceById = devices.associateBy(MiotDevice::did)
        val roomByDevice = buildMap {
            remoteDevices.forEach { device ->
                put(device.did, home.rooms.firstOrNull { device.did in it.dids }?.name ?: UNKNOWN_ROOM)
            }
            putAll(mockRooms)
        }
        val data = HomeData(
            home = home,
            sessionId = sessionId,
            rooms = home.rooms.associateBy(MiotRoom::name) { room ->
                val remoteRoomDevices = room.dids.mapNotNull(deviceById::get)
                val mockRoomDevices = mockDevices.filter { mockRooms[it.did] == room.name }
                (remoteRoomDevices + mockRoomDevices).distinctBy(MiotDevice::did).sortedBy(MiotDevice::name)
            },
            scenes = emptyList(),
            devices = devices.sortedBy(MiotDevice::name),
            roomMap = home.rooms.associateBy(MiotRoom::name),
        )
        LoadedHome(data, roomByDevice)
    }

    suspend fun loadScenes(client: MiotHomeClient, home: MiotHome): List<MiotScene> = withContext(ioDispatcher) {
        client.getScenes(home).getOrThrow().result.scenes?.sortedBy(MiotScene::name).orEmpty()
    }

    private fun getMockDevices(): List<MiotDevice> =
        if (BuildConfig.MOCK_MODE_AVAILABLE && settingsRepository.mockModeEnabled && GeneratedMockDevices.enabled) {
            GeneratedMockDevices.devices
        } else {
            emptyList()
        }

    private fun getMockRooms(): Map<String, String> =
        if (BuildConfig.MOCK_MODE_AVAILABLE && settingsRepository.mockModeEnabled && GeneratedMockDevices.enabled) {
            GeneratedMockDevices.rooms
        } else {
            emptyMap()
        }

    private companion object {
        const val UNKNOWN_ROOM = "未知"
    }
}
