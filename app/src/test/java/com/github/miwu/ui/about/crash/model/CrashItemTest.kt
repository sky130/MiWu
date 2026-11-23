package com.github.miwu.ui.about.crash.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashItemTest {
    @Test
    fun fromStringPreservesStackTraceAfterDeviceInfo() {
        val log = """
            java.lang.IllegalStateException
            ----------------
            App Version: 3.0.0
            OS Version: 35_15
            Vendor: Example
            Model: Example Watch
            CPU ABI: [arm64-v8a]
            ----------------
            java.lang.IllegalStateException: broken
            at example.Feature.run(Feature.kt:12)
        """.trimIndent()

        val item = CrashItem.fromString("1700000000000", log)

        assertEquals("java.lang.IllegalStateException", item.title)
        assertEquals(
            "java.lang.IllegalStateException: broken\nat example.Feature.run(Feature.kt:12)",
            item.message,
        )
    }

    @Test
    fun fromStringHandlesMalformedLogAndTimestamp() {
        val item = CrashItem.fromString("invalid", "\npartial log")

        assertEquals("Unknown crash", item.title)
        assertEquals("partial log", item.message)
        assertTrue(item.time.isNotEmpty())
    }
}
