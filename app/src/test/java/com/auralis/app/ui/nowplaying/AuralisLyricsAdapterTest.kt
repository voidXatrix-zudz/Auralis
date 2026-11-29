package com.auralis.app.ui.nowplaying

import com.auralis.app.domain.lyrics.LrcParser
import com.auralis.app.playback.PlaybackController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuralisLyricsAdapterTest {
    @Test
    fun `line synced lyrics stay wordless and preserve the offset`() {
        val lyrics = LrcParser.parse("[00:01.00]First line\n[00:02.00]Second line")

        val adapted = lyrics.toNowPlayingLyricsUiState(offsetMs = 275)

        assertTrue(adapted.isSynced)
        assertEquals(275, adapted.offsetMs)
        assertEquals(listOf(1_000L, 2_000L), adapted.lines.map { it.timeMs })
        assertTrue(adapted.lines.none { it.words.isNotEmpty() })
    }

    @Test
    fun `playhead forwards position sample and seek generation`() {
        val playhead = AuralisLyricPlayhead(
            PlaybackController.State(
                positionMs = 4_250,
                sampledAtNanos = 9_800_000_000,
                seeks = 7,
                playing = true,
            ),
        )

        assertEquals(4_250L, playhead.positionMs)
        assertEquals(9_800_000_000L, playhead.sampledAtNanos)
        assertEquals(7L, playhead.seeks)
        assertTrue(playhead.isPlaying)
    }

    @Test
    fun `paused playback remains paused in the playhead`() {
        val playhead = AuralisLyricPlayhead(PlaybackController.State(playing = false))

        assertFalse(playhead.isPlaying)
    }
}
