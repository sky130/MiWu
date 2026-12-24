package com.github.miwu.ui.device

import android.view.ContextThemeWrapper
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import miwu.android.icon.generated.icon.AndroidIcons
import miwu.android.translate.AndroidTranslateHelper
import miwu.dispatchers.DispatcherModule
import miwu.miot.impl.provider.MiotSpecAttrProviderImpl
import miwu.miot.model.spec.SpecAtt
import miwu.support.api.Cache
import miwu.support.manager.MiotDeviceManager
import miwu.support.mock.MockMiotDevice

internal fun withMockDevice(
    urn: String,
    service: SpecAtt.Service,
    check: suspend (MiotDeviceManager, ContextThemeWrapper) -> Unit,
) = runBlocking {
    val cache = object : Cache {
        override suspend fun getSpecAtt(urn: String) = SpecAtt(service.description, listOf(service), urn)
        override suspend fun getLanguageMap(urn: String) = emptyMap<String, String>()
        override suspend fun putSpecAtt(urn: String, specAtt: SpecAtt) = Unit
        override suspend fun putLanguageMap(urn: String, map: Map<String, String>) = Unit
    }
    val dispatchers = DispatcherModule()
    val device = requireNotNull(MiotDeviceManager.build(
        miot = null,
        specAttrProvider = MiotSpecAttrProviderImpl(Dispatchers.IO),
        device = MockMiotDevice(service.description, "mock-test", "test.mock", urn),
        icons = AndroidIcons,
        cache = cache,
        translateHelper = AndroidTranslateHelper,
        uiDispatcher = dispatchers.dispatcherMain(),
        workDispatcher = dispatchers.dispatcherIO(),
    ))
    try {
        device.init()
        withTimeout(5_000) { device.connection.first { it == MiotDeviceManager.Connection.Online } }
        withContext(dispatchers.dispatcherMain()) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            check(device, ContextThemeWrapper(context, androidx.appcompat.R.style.Theme_AppCompat))
        }
    } finally {
        device.stop()
    }
}
