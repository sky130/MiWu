package com.github.miwu.data.favorite

import com.github.miwu.data.local.database.AppDatabase
import com.github.miwu.data.local.database.entity.FavoriteDeviceEntity.Companion.toEntity
import com.github.miwu.data.local.database.entity.FavoriteDeviceEntity.Companion.toMiot
import com.github.miwu.data.local.database.entity.FavoriteDeviceOrderEntity
import com.github.miwu.di.AppScope
import miwu.dispatchers.IoDispatcher
import com.github.miwu.domain.model.LoginState
import com.github.miwu.domain.repository.AccountRepository
import com.github.miwu.domain.repository.DeviceMetadataRepository
import com.github.miwu.domain.repository.FavoriteDeviceRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import miwu.miot.model.miot.MiotDevice
import org.koin.core.annotation.Singleton

@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class FavoriteDeviceRepositoryImpl(
    database: AppDatabase,
    private val accountRepository: AccountRepository,
    private val metadataRepository: DeviceMetadataRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @AppScope applicationScope: CoroutineScope,
) : FavoriteDeviceRepository {
    private val dao = database.favoriteDeviceDao()

    override val devices: StateFlow<List<MiotDevice>> = accountRepository.loginState
        .flatMapLatest { state ->
            val uid = accountRepository.currentUser?.userId?.toLongOrNull()
            if (state.sessionId != null && uid != null) dao.observeList(uid).onStart { emit(emptyList()) }
            else flowOf(emptyList())
        }
        .map { entities -> entities.map { it.toMiot() } }
        .stateIn(applicationScope, SharingStarted.Eagerly, emptyList())

    init {
        applicationScope.launch {
            devices.collectLatest { metadataRepository.ensureIcons(it.map(MiotDevice::model)) }
        }
    }

    override suspend fun currentDevices(): List<MiotDevice> {
        val sessionId = accountRepository.loginState.first { it != LoginState.Loading }.sessionId
            ?: return emptyList()
        val uid = accountRepository.currentUser?.userId?.toLongOrNull() ?: return emptyList()
        val favorites = dao.getList(uid)
        if (accountRepository.loginState.value.sessionId != sessionId) return emptyList()
        return favorites.map { it.toMiot() }
    }

    override suspend fun add(device: MiotDevice) = withAccount { uid ->
        dao.insert(device.toEntity(uid))
        dao.insertOrder(FavoriteDeviceOrderEntity(uid, device.did))
        updateOrderEntities(uid, dao.getList(uid).map { it.did })
    }

    override suspend fun remove(device: MiotDevice) = withAccount { uid ->
        dao.delete(device.toEntity(uid))
    }

    override suspend fun updateOrder(devices: List<MiotDevice>) = withAccount { uid ->
        updateOrderEntities(uid, devices.map(MiotDevice::did))
    }

    private suspend fun withAccount(block: suspend (Long) -> Unit) {
        val sessionId = accountRepository.loginState.value.sessionId ?: return
        val uid = accountRepository.currentUser?.userId?.toLongOrNull() ?: return
        withContext(ioDispatcher) {
            if (accountRepository.loginState.value.sessionId == sessionId) block(uid)
        }
    }

    override fun find(did: String, uid: Long): MiotDevice? =
        devices.value.firstOrNull { it.did == did && it.uid == uid }

    private suspend fun updateOrderEntities(uid: Long, dids: List<String>) {
        dids.mapIndexed { index, did -> FavoriteDeviceOrderEntity(uid, did, index) }
            .let { dao.updateSortIndices(it) }
    }
}
