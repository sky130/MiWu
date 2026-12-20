package com.github.miwu.ui.device

import com.github.miwu.R
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoriteButtonLabelTest {
    @Test
    fun buttonShowsTheActionToAddAfterRemovingAFavorite() {
        assertEquals(R.string.device_favorited, favoriteButtonLabel(true))
        assertEquals(R.string.favorite_device, favoriteButtonLabel(false))
    }
}
