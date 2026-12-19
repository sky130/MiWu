package com.github.miwu.ui.main.fragment

import androidx.lifecycle.lifecycleScope
import com.github.miwu.R
import com.github.miwu.databinding.FragmentMainSettingsBinding as Binding
import com.github.miwu.ui.about.AboutActivity
import com.github.miwu.ui.home.HomeActivity
import com.github.miwu.ui.main.MainViewModel
import com.github.miwu.ui.main.dialog.LogoutDialog
import com.github.miwu.ui.setting.SettingActivity
import kndroidx.extension.start
import kndroidx.fragment.ViewFragmentX
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import org.koin.androidx.viewmodel.ext.android.viewModel

class UserFragment : ViewFragmentX<Binding>(Binding::inflate) {
    override val viewModel: MainViewModel by viewModel()

    override fun init() {
        viewModel.isLoggingOut
            .onEach { loggingOut ->
                binding.exitAccount.isEnabled = !loggingOut
                binding.exitAccount.setText(
                    if (loggingOut) R.string.logging_out_account else R.string.exit_account
                )
            }
            .launchIn(viewLifecycleOwner.lifecycleScope)
    }

    fun startHomeActivity() {
        requireContext().start<HomeActivity>()
    }

    fun startSettingActivity() {
        requireContext().start<SettingActivity>()
    }

    fun startAboutActivity() {
        requireContext().start<AboutActivity>()
    }

    fun logout() {
        if (viewModel.isLoggingOut.value) return
        val fragmentManager = parentFragmentManager
        if (fragmentManager.findFragmentByTag(LogoutDialog.TAG) != null) return
        LogoutDialog().show(fragmentManager, LogoutDialog.TAG)
    }
}
