package com.github.miwu.ui.splash

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.github.miwu.ui.about.crash.CrashActivity
import com.github.miwu.ui.main.destinationIntent
import com.github.miwu.ui.main.loginIntent
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {
    private val viewModel: SplashViewModel by viewModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    val target = when (state) {
                        SplashState.NavigateToCrash -> Intent(this@SplashActivity, CrashActivity::class.java)
                        SplashState.NavigateToMain -> destinationIntent(intent)
                        SplashState.NavigateToLogin -> loginIntent(intent)
                        SplashState.Loading -> return@collect
                    }
                    startActivity(target)
                    finish()
                }
            }
        }
    }
}
