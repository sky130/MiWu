package com.github.miwu.ui.device

import android.content.Context
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.github.miwu.R as AppR
import com.github.miwu.utils.Logger
import kndroidx.activity.ViewActivityX
import kndroidx.extension.start
import kndroidx.extension.toast
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import miwu.android.R
import miwu.android.wrapper.base.ViewMiwuWrapper
import miwu.android.wrapper.common.TextWrapper
import miwu.miot.model.miot.MiotDevice
import miwu.support.MiwuWidget
import miwu.support.generated.wrapper.WrapperRegistry
import miwu.support.layout.MiwuWidgetLayout
import miwu.support.manager.MiotDeviceManager.CommandFailure
import miwu.support.manager.MiotDeviceManager.Connection
import miwu.support.manager.MiotDeviceManager.State
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.github.miwu.databinding.ActivityDeviceBinding as Binding


internal fun favoriteButtonLabel(isFavorite: Boolean): Int =
    if (isFavorite) AppR.string.device_favorited
    else AppR.string.favorite_device

class DeviceActivity : ViewActivityX<Binding>(Binding::inflate) {
    override val viewModel: DeviceViewModel by viewModel()
    private val logger = Logger()
    private val marginBottom by lazy { resources.getDimensionPixelSize(R.dimen.device_miwu_layout_margin_bottom) }
    private val wrapperList = arrayListOf<ViewMiwuWrapper<*>>()
    private var renderedGeneration: Long? = null

    override fun init() {
        val manager = viewModel.manager
        if (manager == null) {
            logger.error("Device manager unavailable: did={}", viewModel.device?.did)
            "设备不可用，请返回后重试".toast()
            finish()
            return
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.sessionExpired.collect { expired ->
                        if (expired) {
                            clearDeviceLayout()
                            manager.stop()
                            finish()
                        }
                    }
                }
                launch { manager.state.collect(::renderState) }
                launch {
                    manager.failures.collect(::showCommandFailure)
                }
                launch {
                    manager.connection.map { it is Connection.Unavailable }
                        .distinctUntilChanged()
                        .collect { unavailable ->
                            if (unavailable) AppR.string.device_refresh_failed.toast()
                        }
                }
            }
        }
        binding.retryButton.setOnClickListener { manager.init() }
        viewModel.printDeviceInfo()
        updateFavoriteButton()
        manager.init()
    }

    private fun showCommandFailure(failure: CommandFailure) {
        logger.warn("Device command {}", failure.reason, failure.cause)
        when (failure.reason) {
            CommandFailure.Reason.Rejected -> AppR.string.device_command_failed.toast()
            CommandFailure.Reason.Unconfirmed -> AppR.string.device_command_unconfirmed.toast()
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.manager?.resume()
    }

    override fun onStop() {
        viewModel.manager?.pause()
        super.onStop()
    }

    override fun onDestroy() {
        clearDeviceLayout()
        if (!isChangingConfigurations) viewModel.manager?.stop()
        super.onDestroy()
    }

    private fun renderState(state: State) {
        when (state) {
            State.Idle, is State.Loading -> {
                if (renderedGeneration != null) clearDeviceLayout()
                showPlaceholder(AppR.string.loading)
            }

            is State.Ready -> {
                if (renderedGeneration == state.generation) return
                clearDeviceLayout()
                initDeviceLayout(state.layout)
                renderedGeneration = state.generation
                if (wrapperList.isEmpty()) showPlaceholder(AppR.string.current_not_support)
                else binding.placeholder.isVisible = false
            }

            is State.Failed -> {
                if (renderedGeneration != null) clearDeviceLayout()
                logger.error("Device layout failed: did={}", viewModel.device?.did, state.cause)
                showPlaceholder(AppR.string.device_load_failed, retry = true)
            }
        }
    }

    private fun showPlaceholder(message: Int, retry: Boolean = false) {
        binding.placeholderMessage.setText(message)
        binding.retryButton.isVisible = retry
        binding.placeholder.isVisible = true
    }

    fun onStarButtonClick() {
        val isFavorite = viewModel.toggleFavorite()
        updateFavoriteButton()
        if (isFavorite) {
            AppR.string.device_favorited.toast()
        } else {
            AppR.string.device_unfavorited.toast()
        }
    }

    private fun updateFavoriteButton() {
        binding.favoriteButton.setText(
            favoriteButtonLabel(viewModel.isFavorite)
        )
    }

    private inline fun <reified T : ViewGroup> T.addWidget(
        widget: MiwuWidget<*>,
        onWrapperCreated: T.(ViewMiwuWrapper<*>) -> Unit = { addWrapper(it) }
    ) = createWrapper(widget)
        ?.also { logger.debug("Widget found: {}", widget) }
        ?.also {
            wrapperList.add(it)
            onWrapperCreated(it)
            it.init()
            isVisible = true
        }

    private fun ViewGroup.addWrapper(wrapper: ViewMiwuWrapper<*>) =
        wrapper.view
            .apply { layoutParams = createLayoutParams() }
            .let(::addView)

    private fun createLayoutParams() =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins(0, 0, 0, marginBottom)
        }

    private fun clearDeviceLayout() {
        wrapperList.forEach { it.recycler() }
        wrapperList.clear()
        renderedGeneration = null
        with(binding) {
            listOf(header, headerPanel, controlPanel, footerPanel, footer, unknown).forEach {
                it.removeAllViews()
                it.isVisible = false
            }
            body.clear()
            body.isVisible = false
        }
    }

    private fun initDeviceLayout(layout: MiwuWidgetLayout) {
        with(layout) {
            with(binding) {
                Header { widget ->
                    header.addWidget(widget) { wrapper ->
                        if (wrapper is TextWrapper && wrapper.secondary) {
                            footer.addWrapper(wrapper)
                            footer.isVisible = true
                        } else addWrapper(wrapper)
                    }
                }
                HeaderPanel {
                    headerPanel.addWidget(it)
                }
                ControlPanel {
                    controlPanel.addWidget(it)
                }
                Body {
                    body.addWidget(it) { add(it.view) }
                }
                FooterPanel {
                    footerPanel.addWidget(it)
                }
                Footer {
                    footer.addWidget(it)
                }
                Unknown {
                    unknown.addWidget(it)
                }
            }
        }
    }

    private fun createWrapper(miotWidget: MiwuWidget<*>): ViewMiwuWrapper<*>? =
        WrapperRegistry.create(this, miotWidget)

    companion object {
        fun Context.startDeviceActivity(device: MiotDevice) {
            start<DeviceActivity> {
                putExtra("did", device.did)
            }
        }
    }
}
