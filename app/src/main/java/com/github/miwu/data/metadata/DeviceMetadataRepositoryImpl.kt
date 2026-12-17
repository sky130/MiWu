package com.github.miwu.data.metadata

import com.github.miwu.domain.model.DeviceMetadata
import com.github.miwu.domain.repository.DeviceMetadataRepository
import com.github.miwu.utils.runCatchingSuspend
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import miwu.dispatchers.IoDispatcher
import miwu.miot.provider.MiotSpecAttrProvider
import org.koin.core.annotation.Singleton

@Singleton
class DeviceMetadataRepositoryImpl(
    private val specAttrProvider: MiotSpecAttrProvider,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : DeviceMetadataRepository {
    private val mutex = Mutex()
    private var generation = 0L
    private val mutableMetadata = MutableStateFlow(DeviceMetadata())
    override val metadata: StateFlow<DeviceMetadata> = mutableMetadata.asStateFlow()

    override suspend fun ensureIcons(models: Collection<String>) {
        val batch = mutex.withLock { generation }
        withContext(ioDispatcher) {
            val missingModels = models.distinct().filterNot(mutableMetadata.value.icons::containsKey)
            val loadedIcons = missingModels.mapNotNull { model ->
                currentCoroutineContext().ensureActive()
                runCatchingSuspend { specAttrProvider.getIconUrl(model).getOrThrow() }
                    .getOrNull()?.takeIf(String::isNotEmpty)?.let { model to it }
            }
            if (loadedIcons.isEmpty()) return@withContext
            mutex.withLock {
                currentCoroutineContext().ensureActive()
                if (batch != generation) return@withLock
                val current = mutableMetadata.value
                mutableMetadata.value = current.copy(icons = current.icons + loadedIcons)
            }
        }
    }

    override suspend fun updateRooms(rooms: Map<String, String>) {
        mutex.withLock {
            mutableMetadata.value = mutableMetadata.value.copy(rooms = rooms)
        }
    }

    override suspend fun clear() {
        mutex.withLock {
            generation++
            mutableMetadata.value = DeviceMetadata()
        }
    }
}
