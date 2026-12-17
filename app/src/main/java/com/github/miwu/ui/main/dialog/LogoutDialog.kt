package com.github.miwu.ui.main.dialog

import com.github.miwu.databinding.DialogLogoutBinding
import com.github.miwu.ui.basic.AppDialog
import com.github.miwu.ui.main.MainViewModel

class LogoutDialog : AppDialog<DialogLogoutBinding, MainViewModel>() {
    override fun init() {
        var closing = false
        binding.title.setTitleOnClick { exit() }
        binding.logoutCancel.setOnClickListener { exit() }
        binding.logoutConfirm.setOnClickListener {
            if (closing) return@setOnClickListener
            closing = true
            binding.logoutCancel.isEnabled = false
            binding.logoutConfirm.isEnabled = false
            exit { viewModel.logout() }
        }
    }

    companion object {
        const val TAG = "logout_dialog"
    }
}
