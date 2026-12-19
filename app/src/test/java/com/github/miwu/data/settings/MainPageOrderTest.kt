package com.github.miwu.data.settings

import com.github.miwu.domain.model.MainPage
import org.junit.Assert.assertEquals
import org.junit.Test

class MainPageOrderTest {
    @Test
    fun defaultOrderMatchesTheOriginalPager() {
        assertEquals(
            listOf(MainPage.FAVORITES, MainPage.DEVICES, MainPage.SCENES, MainPage.ROOMS),
            decodeMainPageOrder(""),
        )
    }

    @Test
    fun ignoresMoreAndInvalidIdsAndAppendsMissingPagesOnce() {
        assertEquals(
            listOf(MainPage.SCENES, MainPage.FAVORITES, MainPage.DEVICES, MainPage.ROOMS),
            decodeMainPageOrder("4,2,2,invalid,99,,0"),
        )
        assertEquals(MainPage.sortable.reversed(), decodeMainPageOrder("4,3,2,1,0"))
    }
}
