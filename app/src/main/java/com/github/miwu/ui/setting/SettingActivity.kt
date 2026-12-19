package com.github.miwu.ui.setting

import android.view.MotionEvent
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.marginTop
import androidx.databinding.BindingAdapter
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.github.miwu.R
import com.github.miwu.domain.model.MainPage
import com.github.miwu.ui.main.adapter.titleRes
import kndroidx.activity.ViewActivityX
import org.koin.androidx.viewmodel.ext.android.viewModel
import kotlin.math.abs
import com.github.miwu.databinding.ActivitySettingBinding as Binding

class SettingActivity : ViewActivityX<Binding>(Binding::inflate) {
    override val viewModel: SettingViewModel by viewModel()
    val itemTouchHelper = ItemTouchHelper(PageDragCallback())

    fun pageTitle(page: MainPage) = getString(page.titleRes)

    fun onDragTouch(handle: View, event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_DOWN) return false
        val holder = binding.pageOrder.findContainingViewHolder(handle) ?: return false
        itemTouchHelper.startDrag(holder)
        return true
    }

    fun moveBy(row: View, offset: Int): Boolean {
        val from = binding.pageOrder.findContainingViewHolder(row)?.bindingAdapterPosition ?: return false
        return viewModel.movePage(from, from + offset)
    }

    private inner class PageDragCallback : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
        override fun chooseDropTarget(
            selected: RecyclerView.ViewHolder,
            dropTargets: List<RecyclerView.ViewHolder>,
            curX: Int,
            curY: Int,
        ) = dropTargets.firstOrNull { abs(it.itemView.top - curY) < it.itemView.height / 2 }

        override fun onMove(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
            target: RecyclerView.ViewHolder,
        ): Boolean {
            val moved = viewModel.movePage(viewHolder.bindingAdapterPosition, target.bindingAdapterPosition)
            if (moved) binding.executePendingBindings()
            return moved
        }

        override fun onMoved(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
            fromPos: Int,
            target: RecyclerView.ViewHolder,
            toPos: Int,
            x: Int,
            y: Int,
        ) {
            // 保持目标行的屏幕位置，防止交换首行时列表跳动，或重复计算标题的内边距。
            val layout = recyclerView.layoutManager as LinearLayoutManager
            val row = target.itemView
            layout.scrollToPositionWithOffset(toPos, row.top - row.marginTop - recyclerView.paddingTop)
        }

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit
    }
}

@BindingAdapter("pageOrderActions")
fun View.bindPageOrderActions(handler: SettingActivity) {
    ViewCompat.addAccessibilityAction(this, context.getString(R.string.page_move_up)) { row, _ ->
        handler.moveBy(row, -1)
    }
    ViewCompat.addAccessibilityAction(this, context.getString(R.string.page_move_down)) { row, _ ->
        handler.moveBy(row, 1)
    }
}
