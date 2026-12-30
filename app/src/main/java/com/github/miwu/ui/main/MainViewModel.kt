package com.github.miwu.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.github.miwu.domain.repository.AccountRepository
import com.github.miwu.domain.repository.DeviceMetadataRepository
import com.github.miwu.domain.repository.FavoriteDeviceRepository
import com.github.miwu.domain.repository.HomeRepository
import com.github.miwu.domain.repository.SettingsRepository
import com.github.miwu.domain.usecase.device.GetSortedDevicesUseCase
import com.github.miwu.domain.usecase.room.GetSortedRoomsUseCase
import com.github.miwu.domain.usecase.scene.GetHomeScenesUseCase
import com.github.miwu.ui.common.mapFragmentState
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.miot.MiotScene
import miwu.support.mock.MOCK_PREFIX
import org.koin.core.annotation.KoinViewModel

@KoinViewModel
class MainViewModel(
    private val homeRepository: HomeRepository,
    metadataRepository: DeviceMetadataRepository,
    private val favoriteDeviceRepository: FavoriteDeviceRepository,
    private val accountRepository: AccountRepository,
    private val settingsRepository: SettingsRepository,
    private val getSortedDevices: GetSortedDevicesUseCase,
    private val getSortedRooms: GetSortedRoomsUseCase,
    private val getHomeScenes: GetHomeScenesUseCase,
) : ViewModel() {

    val info = homeRepository.userInfo
    val home = homeRepository.currentHome
    val loginStatus = accountRepository.loginState
    private val logoutFailures = Channel<Unit>(Channel.CONFLATED)
    private val mutableIsLoggingOut = MutableStateFlow(false)
    private var logoutJob: Job? = null
    private var mockModeOnLastResume = settingsRepository.mockModeEnabled
    private val visibleFavoriteDevices = MutableStateFlow(mockModeOnLastResume)
    val logoutFailure = logoutFailures.receiveAsFlow()
    val isLoggingOut = mutableIsLoggingOut.asStateFlow()
    val metadataHandler = metadataRepository.metadata

    val devices = getSortedDevices().asLiveData()
    val rooms = getSortedRooms().asLiveData()
    val scenes = getHomeScenes().asLiveData()

    val roomState = home.mapFragmentState { it.rooms.isEmpty() }.asLiveData()
    val deviceState = home.mapFragmentState { it.devices.isEmpty() }.asLiveData()
    val sceneState = home.mapFragmentState { it.scenes.isEmpty() }.asLiveData()
    private val favoriteDevices = combine(
        favoriteDeviceRepository.devices,
        visibleFavoriteDevices,
    ) { devices, mockModeEnabled ->
        devices.filter { mockModeEnabled || !it.isMockDevice() }
    }
    val localDeviceState = favoriteDevices.mapFragmentState().asLiveData()
    val localDevices = favoriteDevices.asLiveData()

    fun refreshHome() {
        viewModelScope.launch { homeRepository.refreshCurrentHome() }
    }

    fun refreshHomeIfMockModeChanged() {
        val mockMode = settingsRepository.mockModeEnabled
        if (mockMode == mockModeOnLastResume) return
        mockModeOnLastResume = mockMode
        visibleFavoriteDevices.value = mockMode
        refreshHome()
    }

    fun runScene(scene: MiotScene) {
        viewModelScope.launch { homeRepository.runScene(scene) }
    }

    fun logout() {
        if (logoutJob?.isActive == true) return
        logoutJob = viewModelScope.launch {
            mutableIsLoggingOut.value = true
            try {
                accountRepository.logout().onFailure { logoutFailures.send(Unit) }
            } finally {
                mutableIsLoggingOut.value = false
                logoutJob = null
            }
        }
    }
}


private fun MiotDevice.isMockDevice() = specType?.startsWith(MOCK_PREFIX) == true
