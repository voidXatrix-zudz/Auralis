package com.auralis.ui.nowplaying.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class StripWordTimingTest {
    @Test
    fun `line-synced text is split into words that cover the sung span without gaps`() {
        val line = LyricLine(timeMs = 10_000L, text = "Akhiyaan mili jo panah")
        val timed = line.withEstimatedWordTiming(nextLineMs = 20_000L)
        assertEquals(listOf("Akhiyaan", "mili", "jo", "panah"), timed.words.map { it.text })
        assertEquals(10_000L, timed.words.first().startMs)
        timed.words.zipWithNext().forEach { (a, b) -> assertEquals(a.endMs, b.startMs) }
    }

    @Test
    fun `sweep never runs past the next line`() {
        val line = LyricLine(timeMs = 5_000L, text = "A fairly long line of lyrics to sing here")
        val timed = line.withEstimatedWordTiming(nextLineMs = 6_000L)
        assertTrue(timed.words.last().endMs <= 6_000L)
    }

    @Test
    fun `reveal grows smoothly from nothing to the whole line`() {
        val line = LyricLine(timeMs = 0L, text = "Tu kadam badha")
        val timed = line.withEstimatedWordTiming(nextLineMs = 4_000L)
        assertEquals(0f, timed.revealedChars(0L), 0.001f)
        var previous = -1f
        for (t in 0L..4_000L step 50L) {
            val now = timed.revealedChars(t)
            assertTrue("reveal went backwards at $t", now >= previous)
            previous = now
        }
        assertEquals(line.text.length.toFloat(), timed.revealedChars(4_000L), 0.001f)
    }

    @Test
    fun `lines that already carry word timing are left alone`() {
        val line = LyricLine(
            timeMs = 0L,
            text = "hello world",
            words = listOf(LyricWord(0L, 400L, "hello"), LyricWord(500L, 900L, "world")),
        )
        assertSame(line, line.withEstimatedWordTiming(nextLineMs = 3_000L))
    }
}
