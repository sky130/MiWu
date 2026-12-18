package com.github.miwu.ui.about

import android.app.Application
import androidx.lifecycle.ViewModel
import com.github.miwu.BuildConfig
import org.koin.core.annotation.KoinViewModel
import org.koin.core.annotation.Provided

@KoinViewModel
class AboutViewModel(
    @Provided private val application: Application,
) : ViewModel() {
    private var developerClickCount = 0

    val versionName = application.packageManager.getPackageInfo(application.packageName, 0).versionName

    fun onAppIconClicked(): Boolean {
        if (!BuildConfig.DEBUG) return false
        developerClickCount++
        if (developerClickCount < DEVELOPER_CLICK_COUNT) return false
        developerClickCount = 0
        return true
    }

    private companion object {
        const val DEVELOPER_CLICK_COUNT = 7
    }
}
