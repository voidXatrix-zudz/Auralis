package com.auralis.app.ui.nowplaying

import com.auralis.app.domain.model.Lyrics
import com.auralis.app.playback.PlaybackController
import com.auralis.ui.nowplaying.LyricsUiState
import com.auralis.ui.nowplaying.LyricPlayhead
import com.auralis.ui.nowplaying.lyrics.LyricLine
import com.auralis.ui.nowplaying.lyrics.LyricWord
import com.auralis.ui.nowplaying.lyrics.withBackgroundVocals
import com.auralis.ui.nowplaying.lyrics.withInstrumentalGaps

/** Adapts timestamped Media3 samples without letting the UI depend on the playback controller. */
internal class AuralisLyricPlayhead(private val state: PlaybackController.State) : LyricPlayhead {
    override val positionMs: Long get() = state.positionMs
    override val sampledAtNanos: Long get() = state.sampledAtNanos
    override val seeks: Long get() = state.seeks
    override val isPlaying: Boolean get() = state.playing
}

/** Projects Auralis's parsed lyrics into the Now Playing UI model. */
fun Lyrics.toNowPlayingLyricsUiState(offsetMs: Int = 0): LyricsUiState<LyricLine> {
    val syncedLines = synced?.map { sourceLine ->
        LyricLine(
            timeMs = sourceLine.timeMs,
            text = sourceLine.text,
            words = sourceLine.words.map { word ->
                // The parser leaves a final enhanced-LRC word without an end so it lights on arrival.
                val endMs = word.endMs?.coerceAtLeast(word.timeMs) ?: word.timeMs
                LyricWord(word.timeMs, endMs, word.text)
            },
            // sourceLine.endMs is the next line's stamp when no vocal end is supplied; it is not a
            // trustworthy sung-until time for gap detection.
        )
    }
    val projected = syncedLines ?: plain.orEmpty().split('\n').map { line ->
        LyricLine(timeMs = 0L, text = line.trimEnd())
    }
    val vocals = projected.withBackgroundVocals()
    val lines = if (syncedLines == null) vocals else vocals.withInstrumentalGaps()
    return LyricsUiState(
        lines = lines,
        isSynced = syncedLines != null,
        offsetMs = offsetMs,
    )
}
