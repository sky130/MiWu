package com.github.miwu.domain.model

// ID 同时用于本地设置和 Fragment 标签，不能随显示顺序变化。
enum class MainPage(val id: Long) {
    FAVORITES(0),
    DEVICES(1),
    SCENES(2),
    ROOMS(3),
    MORE(4);

    companion object {
        val sortable = entries.filterNot { it == MORE }
    }
}
