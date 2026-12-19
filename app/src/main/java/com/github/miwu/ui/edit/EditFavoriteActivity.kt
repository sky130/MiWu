package com.github.miwu.ui.edit

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.view.View
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.databinding.ViewDataBinding
import com.github.miwu.databinding.ActivityEditFavoriteBinding as Binding
import com.github.miwu.ui.main.ACTION_EDIT_FAVORITES
import com.github.miwu.ui.splash.SplashActivity
import kndroidx.activity.ViewActivityX
import kndroidx.databinding.recycler.BaseBindingAdapter
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel
import miwu.miot.model.miot.MiotDevice
import java.util.Collections

class EditFavoriteActivity : ViewActivityX<Binding>(Binding::inflate) {
    override val viewModel: EditFavoriteViewModel by viewModel()
    val itemTouchHelper = ItemTouchHelper(TouchCallback())

    override fun init() {
        if (intent.action != ACTION_EDIT_FAVORITES) return
        binding.root.visibility = View.INVISIBLE
        lifecycleScope.launch {
            if (viewModel.hasFavorites()) {
                binding.root.visibility = View.VISIBLE
            } else {
                val fallback = Intent(this@EditFavoriteActivity, SplashActivity::class.java)
                    .setAction(ACTION_EDIT_FAVORITES)
                startActivity(fallback)
                finish()
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private val adapter
        get() = binding.recycler.adapter as? BaseBindingAdapter<MiotDevice, ViewDataBinding>
    private val list get() = adapter?.item

    private inner class TouchCallback : ItemTouchHelper.Callback() {
        override fun getMovementFlags(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder
        ): Int = makeMovementFlags(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN,
            ItemTouchHelper.START
        )

        override fun onMove(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
            target: RecyclerView.ViewHolder
        ): Boolean {
            val from = viewHolder.absoluteAdapterPosition
            val to = target.absoluteAdapterPosition
            list?.let { Collections.swap(it, from, to) }
            recyclerView.adapter?.notifyItemMoved(from, to)
            return true
        }

        override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
            super.clearView(recyclerView, viewHolder)
            viewHolder.itemView.animateScale(1f, 1f, 200L)
            list?.let(viewModel::updateSortIndices)
        }

        override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
            super.onSelectedChanged(viewHolder, actionState)
            if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                viewHolder?.itemView?.animateScale(1.03f, 0.7f, 200L)
            }
        }

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
            val position = viewHolder.absoluteAdapterPosition
            if (direction == ItemTouchHelper.START) {
                list?.get(position)?.let(viewModel::remove)
                (list as? MutableList)?.removeAt(position)
                adapter?.notifyItemRemoved(position)
            }
        }

        private fun View.animateScale(scale: Float, alpha: Float, duration: Long) =
            AnimatorSet().apply {
                playTogether(
                    ObjectAnimator.ofFloat(this@animateScale, "scaleX", scale),
                    ObjectAnimator.ofFloat(this@animateScale, "scaleY", scale),
                    ObjectAnimator.ofFloat(this@animateScale, "alpha", alpha)
                )
                this.duration = duration
                start()
            }
    }
}
