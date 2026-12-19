package com.github.miwu.ui.edit

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.github.miwu.R
import com.github.miwu.databinding.ItemSceneChoiceBinding
import com.github.miwu.databinding.ItemSceneSectionBinding
import com.github.miwu.domain.model.MAX_TILE_SCENES
import com.github.miwu.ui.edit.SceneEditorState.Ready
import com.github.miwu.view.adapter.loadUrl
import kndroidx.activity.ViewActivityX
import kndroidx.extension.toast
import kotlinx.coroutines.launch
import miwu.miot.model.miot.MiotScene
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.github.miwu.databinding.ActivityEditSceneBinding as Binding

class EditSceneActivity : ViewActivityX<Binding>(Binding::inflate) {
    override val viewModel: EditSceneViewModel by viewModel()
    private val selected = SceneSection(selected = true)
    private val available = SceneSection(selected = false)

    override fun init() {
        binding.recycler.adapter = ConcatAdapter(selected, available)
        ItemTouchHelper(SortScenes()).attachToRecyclerView(binding.recycler)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun render(state: SceneEditorState) {
        if (state == SceneEditorState.SignedOut) {
            finish()
            return
        }
        val ready = state as? Ready
        val showList = ready != null && (ready.selected.isNotEmpty() || ready.available.isNotEmpty())
        binding.recycler.isVisible = showList
        binding.status.isVisible = !showList
        if (showList) {
            selected.show(ready)
            available.show(ready)
        } else {
            binding.status.setText(when (state) {
                SceneEditorState.Loading -> R.string.loading
                SceneEditorState.Unavailable -> R.string.scene_retry
                else -> R.string.scene_tip
            })
            binding.status.setOnClickListener(if (state == SceneEditorState.Unavailable) {
                View.OnClickListener { viewModel.retry() }
            } else null)
        }
    }

    private class Header(val label: TextView) : RecyclerView.ViewHolder(label)
    private class Choice(val binding: ItemSceneChoiceBinding) : RecyclerView.ViewHolder(binding.root)

    private inner class SceneSection(val selected: Boolean) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        private lateinit var source: Ready
        private val items = mutableListOf<MiotScene>()

        fun show(state: Ready) {
            source = state
            items.clear()
            items.addAll(if (selected) state.selected else state.available)
            notifyDataSetChanged()
        }

        override fun getItemCount() = if (items.isEmpty() && !selected) 0 else items.size + 1
        override fun getItemViewType(position: Int) = if (position == 0) R.layout.item_scene_section else R.layout.item_scene_choice

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == R.layout.item_scene_section) {
                Header(ItemSceneSectionBinding.inflate(inflater, parent, false).root)
            } else {
                Choice(ItemSceneChoiceBinding.inflate(inflater, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder is Header) {
                holder.label.text = if (selected) {
                    getString(R.string.scene_selected_count, items.size, MAX_TILE_SCENES)
                } else {
                    getString(R.string.scene_available)
                }
                return
            }
            val scene = items[position - 1]
            val page = source
            with((holder as Choice).binding) {
                icon.loadUrl(scene)
                name.text = scene.name.ifBlank { getString(R.string.scene) }
                action.setImageResource(if (selected) R.drawable.ic_scene_remove else R.drawable.ic_scene_add)
                action.setColorFilter(getColor(if (selected) R.color.gray_light else R.color.mi_green))
                root.contentDescription = getString(if (selected) R.string.scene_remove else R.string.scene_add, name.text)
                root.setOnClickListener {
                    when {
                        selected -> viewModel.save(page, page.ids - scene.sceneId)
                        page.ids.size >= MAX_TILE_SCENES -> getString(R.string.scene_limit, MAX_TILE_SCENES).toast()
                        else -> viewModel.save(page, page.ids + scene.sceneId)
                    }
                }
            }
        }

        fun move(from: Int, to: Int) {
            items.add(to - 1, items.removeAt(from - 1))
            notifyItemMoved(from, to)
        }

        fun saveOrder() = viewModel.save(source, items.map { it.sceneId })
    }

    private inner class SortScenes : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
        private fun canDrag(holder: RecyclerView.ViewHolder) =
            holder.bindingAdapter === selected && holder.bindingAdapterPosition > 0 && selected.itemCount > 2

        override fun getDragDirs(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) =
            if (canDrag(viewHolder)) super.getDragDirs(recyclerView, viewHolder) else 0

        override fun onMove(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
            target: RecyclerView.ViewHolder,
        ): Boolean {
            if (!canDrag(viewHolder) || !canDrag(target)) return false
            selected.move(viewHolder.bindingAdapterPosition, target.bindingAdapterPosition)
            return true
        }

        override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
            super.clearView(recyclerView, viewHolder)
            selected.saveOrder()
        }

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit
    }
}
