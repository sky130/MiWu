package miwu.support.manager

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import miwu.miot.model.miot.MiotDevice
import miwu.miot.model.spec.SpecAtt
import miwu.miot.provider.MiotSpecAttrProvider
import miwu.support.api.Cache

internal class SpecLoader(
    private val device: MiotDevice,
    private val specAttrProvider: MiotSpecAttrProvider,
    private val cache: Cache,
) {
    private val deviceSpecType = requireNotNull(device.specType)

    suspend fun load(): SpecAtt {
        val cached = cache.getSpecAtt(deviceSpecType)
        val spec = cached ?: specAttrProvider.getSpecAtt(deviceSpecType).getOrThrow()
        val cachedLanguage = cache.getLanguageMap(deviceSpecType)
        val language = cachedLanguage
            ?: device.getSpecAttLanguageMap(specAttrProvider).getOrElse {
                if (it is CancellationException) throw it
                null
            }
        currentCoroutineContext().ensureActive()
        if (cached == null) cache.putSpecAtt(deviceSpecType, spec)
        if (cachedLanguage == null && language != null) cache.putLanguageMap(deviceSpecType, language)

        // 翻译会修改规格字段，避免两个批次同时改动缓存返回的对象。
        return spec.copy(services = spec.services.map { service ->
            service.copy(
                properties = service.properties?.map { property ->
                    property.copy(valueList = property.valueList?.map { it.copy() })
                },
                actions = service.actions?.map { it.copy() },
            )
        }).apply {
            initVariable()
            language?.let(::convertLanguage)
        }
    }
}
