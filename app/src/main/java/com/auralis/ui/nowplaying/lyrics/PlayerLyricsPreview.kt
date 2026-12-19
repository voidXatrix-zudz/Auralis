package com.auralis.ui.nowplaying.lyrics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.auralis.ui.nowplaying.LyricPlayhead
import com.auralis.ui.nowplaying.LyricsUiSettings

private object PreviewLyricPlayhead : LyricPlayhead {
    override val positionMs = 5_200L
    override val sampledAtNanos = 0L
    override val seeks = 0L
    override val isPlaying = false
}

/** Static preview fixture covering word/line timing, plain fallback, RTL, duet, and an instrumental gap. */
@Preview(showBackground = true, widthDp = 360, heightDp = 760)
@Composable
private fun PlayerLyricsParityPreview() {
    val lines = remember {
        listOf(
            LyricLine(
                timeMs = 0,
                text = "Words bloom as they are sung",
                words = listOf(
                    LyricWord(0, 320, "Words"),
                    LyricWord(320, 760, "bloom"),
                    LyricWord(760, 1_240, "as"),
                    LyricWord(1_240, 1_780, "they"),
                    LyricWord(1_780, 2_200, "are"),
                    LyricWord(2_200, 2_900, "sung"),
                ),
            ),
            LyricLine(timeMs = 2_400, text = "Line-synced words keep their exact line stamp"),
            LyricLine(timeMs = 4_800, text = "كلما غنّى القلب عاد النور"),
            LyricLine(
                timeMs = 7_200,
                text = "We answer in the night",
                words = listOf(LyricWord(7_200, 8_600, "We answer in the night")),
                background = LyricLine(
                    timeMs = 7_350,
                    text = "In the night",
                    words = listOf(LyricWord(7_350, 8_600, "In the night")),
                    alignment = LyricAlignment.End,
                ),
                translation = "Two voices, one shared moment",
            ),
            LyricLine(timeMs = 10_000, text = ""),
            LyricLine(timeMs = 14_000, text = "The melody returns"),
        )
    }
    val clock = remember { mutableLongStateOf(5_200L) }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Box(Modifier.fillMaxSize().background(Color(0xFF111318))) {
            PlayerLyrics(
                lines = lines,
                playhead = PreviewLyricPlayhead,
                trackKey = "preview",
                settings = LyricsUiSettings(reduceAnimation = true),
                clockPosition = clock,
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 393, heightDp = 84)
@Composable
private fun CurrentLyricStripTextPreview() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        Box(
            Modifier.fillMaxSize().background(Color(0xFF111318)).padding(horizontal = 32.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            CurrentLyricStrip(
                lines = listOf(LyricLine(timeMs = 0, text = "The words arrive just before the beat")),
                positionMs = 1_200L,
                reducedMotion = true,
                modifier = Modifier.fillMaxWidth(),
                onOpenLyrics = {},
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 393, heightDp = 84)
@Composable
private fun CurrentLyricStripEmptyPreview() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        Box(
            Modifier.fillMaxSize().background(Color(0xFF111318)).padding(horizontal = 32.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            CurrentLyricStrip(
                lines = emptyList(),
                positionMs = 0L,
                reducedMotion = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 760)
@Composable
private fun PlayerLyricsWrappedLinePreview() {
    val lines = remember {
        listOf(
            LyricLine(timeMs = 0L, text = "This longer lyric wraps naturally across the narrow phone width without stretching the row into a pill."),
            LyricLine(timeMs = 4_000L, text = "The next lyric remains aligned with the same fixed focus point."),
        )
    }
    val clock = remember { mutableLongStateOf(1_200L) }
    MaterialTheme(colorScheme = darkColorScheme()) {
        Box(Modifier.fillMaxSize().background(Color(0xFF111318))) {
            PlayerLyrics(
                lines = lines,
                playhead = PreviewLyricPlayhead,
                trackKey = "wrapped-preview",
                settings = LyricsUiSettings(reduceAnimation = true),
                clockPosition = clock,
                focusAnchorFraction = 0.12f,
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 760)
@Composable
private fun PlayerLyricsRtlPreview() {
    val lines = remember {
        listOf(
            LyricLine(timeMs = 0L, text = "كلما غنّى القلب عاد النور"),
            LyricLine(timeMs = 4_000L, text = "שלום, הלילה מאיר את הדרך"),
        )
    }
    val clock = remember { mutableLongStateOf(1_200L) }
    MaterialTheme(colorScheme = darkColorScheme()) {
        Box(Modifier.fillMaxSize().background(Color(0xFF111318))) {
            PlayerLyrics(
                lines = lines,
                playhead = PreviewLyricPlayhead,
                trackKey = "rtl-preview",
                settings = LyricsUiSettings(reduceAnimation = true),
                clockPosition = clock,
                focusAnchorFraction = 0.12f,
            )
        }
    }
}
