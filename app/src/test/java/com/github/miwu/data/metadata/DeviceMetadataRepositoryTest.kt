package com.github.miwu.data.metadata

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import miwu.miot.provider.MiotSpecAttrProvider
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceMetadataRepositoryTest {
    @Test
    fun clearingAccountDiscardsOldIconsAndKeepsOtherModelsAfterFailure() = runTest {
        val started = CompletableDeferred<Unit>()
        val pending = CompletableDeferred<String>()
        val provider = object : MiotSpecAttrProvider {
            override suspend fun getIconUrl(model: String): Result<String> = when (model) {
                "slow" -> {
                    started.complete(Unit)
                    Result.success(pending.await())
                }
                "broken" -> error("图标不可用")
                else -> Result.success("icon")
            }

            override suspend fun getSpecAtt(urn: String) = error("未预期的规格请求")
            override suspend fun getSpecMultiLanguage(urn: String) = error("未预期的翻译请求")
            override suspend fun getSpecAttWithLanguage(urn: String, languageCode: String) = error("未预期的规格请求")
            override fun getSpecAttLanguageMap(language: String, languageCode: String) = error("未预期的翻译请求")
            override suspend fun getDevices() = error("未预期的设备请求")
            override suspend fun getServices() = error("未预期的服务请求")
            override suspend fun getActions() = error("未预期的动作请求")
            override suspend fun getProperties() = error("未预期的属性请求")
        }
        val metadata = DeviceMetadataRepositoryImpl(provider, StandardTestDispatcher(testScheduler))
        val oldBatch = launch { metadata.ensureIcons(listOf("slow")) }
        started.await()
        metadata.clear()
        metadata.ensureIcons(listOf("broken", "working"))
        pending.complete("old")
        oldBatch.join()
        assertEquals(mapOf("working" to "icon"), metadata.metadata.value.icons)
    }
}
