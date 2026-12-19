package com.github.miwu.view.adapter

import androidx.databinding.BindingAdapter
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView

@BindingAdapter("itemTouchHelper")
fun RecyclerView.bindItemTouchHelper(previous: ItemTouchHelper?, current: ItemTouchHelper?) {
    if (previous === current) return
    previous?.attachToRecyclerView(null)
    current?.attachToRecyclerView(this)
}
