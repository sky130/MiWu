package com.github.miwu.ui.main.fragment

import com.github.miwu.R
import com.github.miwu.ui.edit.EditSceneActivity
import com.github.miwu.ui.main.MainViewModel
import com.github.miwu.ui.main.state.FragmentState
import kndroidx.databinding.recycler.Item
import kndroidx.extension.start
import kndroidx.extension.toast
import kndroidx.fragment.ViewFragmentX
import miwu.miot.model.miot.MiotScene
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.github.miwu.databinding.FragmentMainSceneBinding as Binding

class SceneFragment : ViewFragmentX<Binding>(Binding::inflate) {
    override val viewModel: MainViewModel by viewModel()

    override fun init() {
        binding.lifecycleOwner = viewLifecycleOwner
        binding.recycler.clipToPadding = true
    }

    override fun onDestroyView() {
        binding.recycler.adapter = null
        super.onDestroyView()
    }

    fun isLoading(state: FragmentState?) = state == FragmentState.Loading

    fun rows(scenes: List<MiotScene>?, state: FragmentState?): List<Item> = buildList {
        when (state) {
            FragmentState.Normal -> scenes.orEmpty().mapTo(this) { Item.Data(it, R.layout.item_miot_scene) }
            FragmentState.Empty, FragmentState.Error -> add(Item.Layout(R.layout.item_scene_empty))
            FragmentState.Loading, null -> return@buildList
        }
        add(Item.Layout(R.layout.item_scene_settings))
    }

    fun openSceneSettings() {
        requireContext().start<EditSceneActivity>()
    }

    fun onItemClick(item: Any?) {
        val scene = item as? MiotScene ?: return
        viewModel.runScene(scene)
    }

    fun onItemLongClick(item: Any?): Boolean {
        if (item !is MiotScene) return false
        R.string.scene_edit_in_phone.toast()
        return true
    }
}
