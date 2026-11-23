package com.github.miwu.ui.main.fragment

import com.github.miwu.R
import com.github.miwu.ui.main.MainViewModel
import kndroidx.extension.toast
import kndroidx.fragment.ViewFragmentX
import miwu.miot.model.miot.MiotScene
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.github.miwu.databinding.FragmentMainSceneBinding as Binding

class SceneFragment : ViewFragmentX<Binding>(Binding::inflate) {
    override val viewModel: MainViewModel by viewModel()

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
