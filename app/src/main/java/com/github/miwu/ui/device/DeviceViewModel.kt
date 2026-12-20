package com.github.miwu.ui.device

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.github.miwu.BuildConfig
import com.github.miwu.domain.gateway.MiotClientFactory
import com.github.miwu.domain.repository.AccountRepository
import com.github.miwu.domain.repository.FavoriteDeviceRepository
import com.github.miwu.domain.repository.SettingsRepository
import com.github.miwu.domain.usecase.device.ResolveDeviceSessionUseCase
import com.github.miwu.utils.Logger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import miwu.android.icon.generated.icon.AndroidIcons
import miwu.android.translate.AndroidTranslateHelper
import miwu.dispatchers.IoDispatcher
import miwu.dispatchers.UiDispatcher
import miwu.miot.model.miot.MiotDevice
import miwu.miot.provider.MiotSpecAttrProvider
import miwu.support.manager.MiotDeviceManager
import org.koin.core.annotation.KoinViewModel
import org.koin.core.annotation.Provided

@KoinViewModel
class DeviceViewModel(
    @Provided private val application: Application,
    @Provided private val savedStateHandle: SavedStateHandle,
    @UiDispatcher private val uiDispatcher: CoroutineDispatcher,
    @IoDispatcher private val workDispatcher: CoroutineDispatcher,
    private val accountRepository: AccountRepository,
    private val favoriteDeviceRepository: FavoriteDeviceRepository,
    private val settingsRepository: SettingsRepository,
    private val specAttrProvider: MiotSpecAttrProvider,
    resolveDeviceSession: ResolveDeviceSessionUseCase,
    clientFactory: MiotClientFactory,
) : AndroidViewModel(application) {
    private val logger = Logger()
    private val session = resolveDeviceSession(savedStateHandle["did"])
    val sessionExpired = accountRepository.loginState.map { it.sessionId != session?.sessionId }
    val device: MiotDevice? = session?.device
    private val user = session?.user
    val isFromTile = savedStateHandle.get<Boolean>("isFromTile") ?: false
    private var favorite = device?.let { current ->
        favoriteDeviceRepository.devices.value.any { it.did == current.did }
    } == true
    val isFavorite: Boolean get() = favorite
    private val managerDelegate = lazy {
        val currentDevice = device ?: return@lazy null
        val forceMock = BuildConfig.MOCK_MODE_AVAILABLE && settingsRepository.mockModeEnabled
        val miotDeviceClient = if (forceMock) null else user?.let(clientFactory::createDeviceClient)
        MiotDeviceManager.build(
            miotDeviceClient,
            specAttrProvider,
            currentDevice,
            AndroidIcons,
            AndroidCache(application),
            AndroidTranslateHelper,
            uiDispatcher,
            workDispatcher,
            forceMock = forceMock,
        )
    }
    val manager by managerDelegate

    fun printDeviceInfo() {
        device?.run {
            logger.info(
                "Current device: model={}, did={}, isOnline={}, specType={}",
                model,
                did,
                isOnline,
                specType,
            )
        }
    }

    fun addFavorite() {
        if (accountRepository.loginState.value.sessionId != session?.sessionId) return
        device?.let { currentDevice ->
            viewModelScope.launch { favoriteDeviceRepository.add(currentDevice) }
        }
    }

    fun toggleFavorite(): Boolean {
        val currentDevice = device ?: return favorite
        if (accountRepository.loginState.value.sessionId != session?.sessionId) return favorite
        val selected = !favorite
        favorite = selected
        viewModelScope.launch {
            if (selected) favoriteDeviceRepository.add(currentDevice)
            else favoriteDeviceRepository.remove(currentDevice)
        }
        return favorite
    }

    override fun onCleared() {
        if (managerDelegate.isInitialized()) manager?.stop()
        super.onCleared()
    }
}
