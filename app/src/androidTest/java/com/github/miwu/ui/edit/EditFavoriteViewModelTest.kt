package com.github.miwu.ui.edit

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.miwu.data.favorite.FavoriteDeviceRepositoryImpl
import com.github.miwu.data.local.database.AppDatabase
import com.github.miwu.data.local.database.entity.FavoriteDeviceEntity.Companion.toEntity
import com.github.miwu.data.local.database.entity.FavoriteDeviceOrderEntity
import com.github.miwu.domain.model.DeviceMetadata
import com.github.miwu.domain.model.LoginState
import com.github.miwu.domain.repository.AccountRepository
import com.github.miwu.domain.repository.DeviceMetadataRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import miwu.miot.model.MiotUser
import miwu.support.mock.MockMiotDevice
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditFavoriteViewModelTest {
    @Test
    fun tileConfigurationWaitsForTheRestoredAccountAndChecksOnlyVisibleFavorites() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val scope = CoroutineScope(Dispatchers.Default)
        try {
            val account = object : AccountRepository {
                override var currentUser = MiotUser("1", "", 0, "", "", "", "", "")
                override val loginState = MutableStateFlow<LoginState>(LoginState.Loading)
                override suspend fun saveUser(user: MiotUser) = error("Unexpected save")
                override suspend fun logout() = error("Unexpected logout")
            }
            val metadata = object : DeviceMetadataRepository {
                override val metadata = MutableStateFlow(DeviceMetadata())
                override suspend fun ensureIcons(models: Collection<String>) = Unit
                override suspend fun updateRooms(rooms: Map<String, String>) = Unit
                override suspend fun clear() = Unit
            }
            val device = MockMiotDevice("灯", "1", "model", "urn:miot-spec-v2:device:light:0000A001:test-1:1")
            database.favoriteDeviceDao().apply {
                insert(device.toEntity(1L))
                insertOrder(FavoriteDeviceOrderEntity(1L, device.did))
            }
            val repository = FavoriteDeviceRepositoryImpl(database, account, metadata, Dispatchers.IO, scope)
            val editor = EditFavoriteViewModel(repository, metadata)
            val restored = async(start = CoroutineStart.UNDISPATCHED) { editor.hasFavorites() }
            assertFalse(restored.isCompleted)
            account.loginState.value = LoginState.Success(1)
            assertTrue(restored.await())
            account.currentUser = account.currentUser.copy(userId = "2")
            account.loginState.value = LoginState.Success(2)
            assertFalse(editor.hasFavorites())
            account.loginState.value = LoginState.LoggedOut
            assertFalse(editor.hasFavorites())
        } finally {
            scope.coroutineContext.job.cancelAndJoin()
            database.close()
        }
    }
}
