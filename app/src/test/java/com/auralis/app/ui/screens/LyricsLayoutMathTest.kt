package com.auralis.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsLayoutMathTest {
    @Test
    fun `active line stays at 23 percent of the screen for phone heights`() {
        listOf(800f to 134f, 873f to 133f, 900f to 142f).forEach { (height, lyricsTop) ->
            val fraction = activeLyricsAnchorFraction(height, lyricsTop)
            val screenY = lyricsTop + (height - lyricsTop) * fraction

            assertEquals(height * 0.23f, screenY, 0.01f)
        }
    }

    @Test
    fun `active line anchor stays inside the list viewport`() {
        assertEquals(0.02f, activeLyricsAnchorFraction(700f, 220f), 0f)
        assertEquals(0.9f, activeLyricsAnchorFraction(700f, -10_000f), 0f)
    }

    @Test
    fun `visible controls fade the lyrics at 55 percent of the screen`() {
        val height = 873f
        val lyricsTop = 153f
        val fraction = lyricsControlsVisibleBottomFraction(height, lyricsTop)
        val screenY = lyricsTop + (height - lyricsTop) * fraction

        assertEquals(height * LYRICS_VISIBLE_BOTTOM_FRACTION, screenY, 0.01f)
    }
}
