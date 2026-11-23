package com.github.miwu.ui.about.crash.model

import android.annotation.SuppressLint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CrashItem(val title: String, val message: String, val time: String, val all: String) {
    companion object {
        @SuppressLint("SimpleDateFormat")
        fun fromString(time: String, str: String): CrashItem {
            val timeFormat = SimpleDateFormat("yy/MM/dd HH:mm", Locale.getDefault())
                .format(Date(time.toLongOrNull() ?: 0L))
            val lines = str.lineSequence().toList()
            val title = lines.firstOrNull()
                ?.trim()
                ?.takeUnless(String::isEmpty)
                ?: "Unknown crash"
            val separatorIndices = lines.withIndex()
                .filter { it.index > 0 && it.value == SEPARATOR }
                .map { it.index }
            val messageStart = separatorIndices.getOrNull(1)?.plus(1)
                ?: separatorIndices.firstOrNull()?.plus(1)
                ?: 1
            val message = lines.drop(messageStart).joinToString("\n").trim()
            return CrashItem(title, message, timeFormat, str)
        }

        private const val SEPARATOR = "----------------"
    }
}
