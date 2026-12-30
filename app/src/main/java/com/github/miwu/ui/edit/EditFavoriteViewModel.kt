package com.github.miwu.ui.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.github.miwu.domain.repository.DeviceMetadataRepository
import com.github.miwu.domain.repository.FavoriteDeviceRepository
import com.github.miwu.domain.repository.SettingsRepository
import com.github.miwu.ui.common.mapFragmentState
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import miwu.miot.model.miot.MiotDevice
import miwu.support.mock.MOCK_PREFIX
import org.koin.core.annotation.KoinViewModel

@KoinViewModel
class EditFavoriteViewModel(
    private val favoriteDeviceRepository: FavoriteDeviceRepository,
    private val settingsRepository: SettingsRepository,
    metadataRepository: DeviceMetadataRepository,
) : ViewModel() {
    val metadataHandler = metadataRepository.metadata
    private val visibleDevices = favoriteDeviceRepository.devices.map { devices ->
        if (settingsRepository.mockModeEnabled) devices
        else devices.filter { !it.specType.orEmpty().startsWith(MOCK_PREFIX) }
    }
    val devices = visibleDevices.asLiveData()
    val deviceState = visibleDevices.mapFragmentState().asLiveData()

    fun updateSortIndices(list: List<MiotDevice>) {
        viewModelScope.launch { favoriteDeviceRepository.updateOrder(list) }
    }

    fun remove(item: MiotDevice) {
        viewModelScope.launch { favoriteDeviceRepository.remove(item) }
    }
}
