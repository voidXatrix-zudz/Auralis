package com.auralis.ui.nowplaying

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector

/** UI-facing lyric state. [Line] is the port's model, never an Auralis repository type. */
@Immutable
data class LyricsUiState<Line>(
    val lines: List<Line> = emptyList(),
    val isSynced: Boolean = false,
    val offsetMs: Int = 0,
)

/** Player clock contract consumed by the lyric renderer. */
interface LyricPlayhead {
    val positionMs: Long
    /** Monotonic time at which [positionMs] was sampled. */
    val sampledAtNanos: Long
    /** Increments for explicit seeks and track changes so the lyric clock can reset deliberately. */
    val seeks: Long
    val isPlaying: Boolean
}

/** Presentation preferences; unavailable Auralis toggles are supplied as explicit defaults. */
@Immutable
data class LyricsUiSettings(
    val offsetMs: Int = 0,
    val reduceAnimation: Boolean = false,
    val lyricsBlur: Boolean = true,
    val reduceDynamicBlur: Boolean = false,
)

/** Host callbacks used by the ported UI without exposing app repositories or view models. */
interface NowPlayingHost {
    fun showMessage(message: String)

    val supportsTranslation: Boolean get() = false

    suspend fun translateLyrics(text: String, targetLanguage: String): String? = null

    suspend fun romanizeLyrics(text: String): String? = null
}

/** Small haptic surface so animation gestures do not depend on Android service classes. */
interface AuralisHaptics {
    fun select()
    fun tap()
    fun toggle(enabled: Boolean)
}

object NoOpAuralisHaptics : AuralisHaptics {
    override fun select() = Unit
    override fun tap() = Unit
    override fun toggle(enabled: Boolean) = Unit
}

/** Icon set supplied by the Auralis screen adapter. */
@Immutable
data class AuralisIcons(
    val back: ImageVector,
    val play: ImageVector,
    val pause: ImageVector,
    val previous: ImageVector,
    val next: ImageVector,
    val more: ImageVector,
    val lyrics: ImageVector,
    val close: ImageVector,
)
