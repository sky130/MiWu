package com.github.miwu.ui.main

import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewpager.widget.ViewPager.OnPageChangeListener
import com.github.miwu.R
import com.github.miwu.domain.model.LoginState
import com.github.miwu.domain.model.MainPage
import com.github.miwu.ui.login.LoginActivity
import com.github.miwu.ui.main.adapter.MainViewPagerAdapter
import com.github.miwu.ui.main.adapter.titleRes
import kndroidx.activity.ViewActivityX
import kndroidx.extension.start
import kndroidx.extension.toast
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.github.miwu.databinding.ActivityMainBinding as Binding

class MainActivity : ViewActivityX<Binding>(Binding::inflate), OnPageChangeListener {
    override val viewModel: MainViewModel by viewModel()
    private lateinit var adapter: MainViewPagerAdapter
    private var navigatingToLogin = false

    override fun init() {
        binding.viewPager.addOnPageChangeListener(this)
        showPages(intent)
        checkLoginStatus()
    }

    override fun onResume() {
        super.onResume()
        showPages()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        showPages(intent)
    }

    private fun showPages(request: Intent? = null) {
        val pages = viewModel.mainPageOrder
        val openDevices = request?.action == ACTION_EDIT_FAVORITES
        val selectedId = if (openDevices) MainPage.DEVICES.id else viewModel.selectedPageId
        if (!::adapter.isInitialized || adapter.pages != pages) {
            adapter = MainViewPagerAdapter(this, pages)
            binding.indicator.dotSize = pages.size
            binding.viewPager.adapter = adapter
        } else if (!openDevices) {
            return
        }
        if (openDevices) request.action = null
        // 系统保存的是下标，调整顺序后要按页面 ID 恢复。
        val position = pages.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
        binding.viewPager.setCurrentItem(position, false)
        onPageSelected(position)
    }

    fun checkLoginStatus() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.logoutFailure.collect { R.string.logout_failed.toast() } }
                viewModel.loginStatus.collect {
                    when (it) {
                        LoginState.Loading, is LoginState.Success -> Unit
                        LoginState.LoggedOut -> navigateToLogin()
                        is LoginState.Failure -> {
                            R.string.auth_expired_plz_login_again.toast()
                            navigateToLogin()
                        }

                        is LoginState.NetworkError -> R.string.network_error_plz_check.toast()
                    }
                }
            }
        }
    }

    private fun navigateToLogin() {
        if (navigatingToLogin) return
        navigatingToLogin = true
        start<LoginActivity> {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        finish()
    }

    override fun onPageScrolled(position: Int, offset: Float, offsetPixle: Int) = Unit

    override fun onPageSelected(position: Int) {
        val page = adapter.pages[position]
        viewModel.selectedPageId = page.id
        binding.indicator.index = position
        binding.title.setTitle(getString(page.titleRes))
    }

    override fun onPageScrollStateChanged(state: Int) = Unit
}
