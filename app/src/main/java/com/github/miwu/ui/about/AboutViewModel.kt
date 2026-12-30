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
    private val pkgInfo = application.packageManager.getPackageInfo(application.packageName, 0)
    private val code = pkgInfo.versionCode
    val versionName = pkgInfo.versionName

    fun onAppIconClicked(): Boolean {
        if (!BuildConfig.DEBUG && code != ACTION_VERSION_CODE) return false
        developerClickCount++
        if (developerClickCount < DEVELOPER_CLICK_COUNT) return false
        developerClickCount = 0
        return true
    }

    private companion object {
        private const val ACTION_VERSION_CODE = 3000000
        private const val DEVELOPER_CLICK_COUNT = 7
    }
}
