package com.github.miwu.ui.login

import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.github.alexzhirkevich.customqrgenerator.QrData
import com.github.alexzhirkevich.customqrgenerator.QrErrorCorrectionLevel
import com.github.alexzhirkevich.customqrgenerator.vector.QrCodeDrawable
import com.github.alexzhirkevich.customqrgenerator.vector.createQrVectorOptions
import com.github.miwu.R
import com.github.miwu.databinding.ActivityLoginBinding as Binding
import com.github.miwu.ui.about.help.HelpActivity
import com.github.miwu.ui.about.license.LicenseActivity
import com.github.miwu.ui.login.LoginViewModel.Event.LoginFailure
import com.github.miwu.ui.login.LoginViewModel.Event.LoginSuccess
import com.github.miwu.ui.login.dialog.LoadingDialog
import com.github.miwu.ui.main.MainActivity
import kndroidx.activity.ViewActivityX
import kndroidx.extension.start
import kndroidx.extension.toast
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

class LoginActivity : ViewActivityX<Binding>(Binding::inflate) {
    override val viewModel: LoginViewModel by viewModel()
    val showQrCode get() = viewModel.showQrCode
    val height by lazy {
        @Suppress("DEPRECATION") windowManager.defaultDisplay.height
    }
    val options by lazy {
        createQrVectorOptions {
            padding = .15f
            errorCorrectionLevel = QrErrorCorrectionLevel.Low
            background {
                drawable = ContextCompat
                    .getDrawable(this@LoginActivity, R.drawable.bg_qr_code)
            }
        }
    }

    override fun init() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.event.collect { pendingEvent ->
                        pendingEvent?.let {
                            handleEvent(it)
                            viewModel.consumeEvent(it)
                        }
                    }
                }
                launch { viewModel.uiState.collect(::handleUiState) }
                launch { showQrCode.collect { binding.scroll.smoothScrollTo(0, height / 2) } }
            }
        }
    }

    private fun handleUiState(state: LoginViewModel.LoginUiState) {
        when (val qr = state.qr) {
            LoginViewModel.QrState.Generating -> {
                binding.qrcode.animate().cancel()
                binding.qrLoading.animate().cancel()
                binding.qrcode.isVisible = false
                binding.qrcode.alpha = 0f
                binding.qrLoading.isVisible = true
                binding.qrLoading.alpha = 1f
                binding.qrHint.isVisible = false
            }

            is LoginViewModel.QrState.Waiting -> {
                binding.qrcode.animate().cancel()
                binding.qrLoading.animate().cancel()
                binding.qrcode.setImageDrawable(QrCodeDrawable(QrData.Url(qr.data), options))
                binding.qrcode.isVisible = true
                binding.qrcode.alpha = 0f
                binding.qrLoading.isVisible = true
                binding.qrLoading.alpha = 1f
                binding.qrHint.isVisible = true
                binding.qrLoading.animate()
                    .alpha(0f)
                    .setDuration(180L)
                    .withEndAction {
                        binding.qrLoading.isVisible = false
                        binding.qrLoading.alpha = 1f
                    }
                    .start()
                binding.qrcode.animate()
                    .alpha(1f)
                    .setDuration(260L)
                    .start()
            }

            is LoginViewModel.QrState.Failed -> {
                binding.qrcode.animate().cancel()
                binding.qrLoading.animate().cancel()
                binding.qrcode.isVisible = false
                binding.qrcode.alpha = 0f
                binding.qrLoading.isVisible = false
                binding.qrLoading.alpha = 1f
                binding.qrHint.isVisible = true
            }
        }
        binding.qrRetry.isVisible = state.qr is LoginViewModel.QrState.Failed
        binding.qrHint.setText(when (val qr = state.qr) {
            LoginViewModel.QrState.Generating -> R.string.login_qr_generating
            is LoginViewModel.QrState.Waiting -> R.string.plz_user_mi_app_scan_qrcode
            is LoginViewModel.QrState.Failed -> when (qr.reason) {
                LoginViewModel.Failure.Timeout -> R.string.login_qr_timeout
                LoginViewModel.Failure.Network -> R.string.network_error_plz_check
                LoginViewModel.Failure.Other -> R.string.login_qr_failed
            }
        })
        val currentDialog = supportFragmentManager.findFragmentByTag(LOADING_TAG) as? LoadingDialog
        if (state.isLoading && currentDialog == null) {
            LoadingDialog().show(supportFragmentManager, LOADING_TAG)
        } else if (!state.isLoading) {
            currentDialog?.dismissAllowingStateLoss()
        }
    }

    private fun handleEvent(event: LoginViewModel.Event) {
        when (event) {
            is LoginFailure -> {
                if (event.reason == LoginViewModel.Failure.Network) R.string.network_error_plz_check.toast()
                else R.string.toast_login_failure.toast()
            }

            LoginSuccess -> {
                R.string.toast_login_success.toast()
                start<MainActivity>()
                finish()
            }

        }
    }


    override fun onResume() {
        super.onResume()
        binding.scroll.requestFocus()
    }

    fun startLicenseActivity() {
        start<LicenseActivity>()
    }

    fun startHelpActivity() {
        start<HelpActivity>()
    }

    fun changeDisplayMode() {
        viewModel.changeDisplayMode()
    }

    private companion object {
        const val LOADING_TAG = "login_loading"
    }

}
