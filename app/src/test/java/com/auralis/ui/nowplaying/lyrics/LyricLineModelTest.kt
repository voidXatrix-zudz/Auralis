package com.auralis.ui.nowplaying.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricLineModelTest {
    @Test
    fun `revealed characters follow word time and fill whitespace during pauses`() {
        val line = LyricLine(
            timeMs = 0L,
            text = "We sing",
            words = listOf(
                LyricWord(0L, 200L, "We"),
                LyricWord(400L, 800L, "sing"),
            ),
        )

        assertEquals(1f, line.revealedChars(100L), 0.001f)
        assertEquals(2.5f, line.revealedChars(300L), 0.001f)
        assertEquals(5f, line.revealedChars(600L), 0.001f)
        assertEquals(7f, line.revealedChars(800L), 0.001f)
    }

    @Test
    fun `wordless synced lines reveal as a whole at their line stamp`() {
        val line = LyricLine(timeMs = 500L, text = "line synced")
        assertEquals(0f, line.revealedChars(499L), 0f)
        assertEquals(line.text.length.toFloat(), line.revealedChars(500L), 0f)
    }

    @Test
    fun `word lift uses the minimum rise time and smoothstep`() {
        val line = LyricLine(timeMs = 100L, text = "a", words = listOf(LyricWord(100L, 250L, "a")))
        assertEquals(0f, line.wordLift(0, 100L), 0f)
        assertEquals(0.054f, line.wordLift(0, 175L), 0.001f)
        assertEquals(0f, line.wordLift(8, 175L), 0f)
    }

    @Test
    fun `held words grow at exact duration thresholds and stop after their rest`() {
        val line = LyricLine(timeMs = 100L, text = "go", words = listOf(LyricWord(100L, 1_460L, "go")))
        assertEquals(listOf(0), line.growingWords.map(GrowingWord::index))
        val rest = line.growingWords.single().restsAtMs
        assertTrue(line.isGrowing(100L))
        assertTrue(line.isGrowing(rest))
        assertFalse(line.isGrowing(rest + 1L))
        assertNull(line.growingAt(99))
    }

    @Test
    fun `short duration hyphenated and block script words are not letter grown`() {
        val line = LyricLine(
            timeMs = 0L,
            text = "go-go きみ",
            words = listOf(
                LyricWord(0L, 2_000L, "go-go"),
                LyricWord(2_100L, 4_100L, "きみ"),
                LyricWord(4_200L, 5_000L, "fast"),
            ),
        )
        assertTrue(line.growingWords.isEmpty())
    }

    @Test
    fun `syllable normalization closes character gaps over the full word`() {
        val normalized = LyricSyllable.normalized(
            listOf(
                LyricSyllable(100L, 200L, 1, 2),
                LyricSyllable(200L, 300L, 3, 4),
            ),
            length = 5,
        )
        assertEquals(listOf(0 until 3, 3 until 5), normalized.map { it.startChar until it.endChar })
    }
}
