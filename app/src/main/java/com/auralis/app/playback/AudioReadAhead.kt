package com.auralis.app.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** One upcoming queue entry that streams from YouTube: [uri] is its full `auralis-yt://` playback URI. */
data class UpcomingTrack(val mediaId: String, val videoId: String, val uri: String)

/**
 * Decides WHEN to fetch the next song's bytes; [fill] decides how.
 *
 * - The fetch waits [delayMs] so the seconds right after a song starts go to its own buffer, and a
 *   burst of skips collapses into one fetch of wherever the listener lands.
 * - The same list again is a no-op; a different list replaces the pending job, which cancels any
 *   fetch in flight.
 * - Only the first [lookahead] entries are fetched.
 */
class AudioReadAhead(
    private val scope: CoroutineScope,
    private val delayMs: Long,
    private val lookahead: Int,
    private val isAllowed: () -> Boolean,
    private val fill: suspend (UpcomingTrack) -> Unit,
) {
    private val lock = Any()
    private var job: Job? = null
    private var pending: List<String> = emptyList()

    fun onUpcoming(tracks: List<UpcomingTrack>) {
        val wanted = tracks.take(lookahead)
        val ids = wanted.map { it.videoId }
        synchronized(lock) {
            if (ids == pending) return
            pending = ids
            job?.cancel()
            job = if (wanted.isEmpty()) {
                null
            } else {
                scope.launch {
                    delay(delayMs)
                    for (track in wanted) {
                        ensureActive()
                        if (!isAllowed()) return@launch
                        fill(track)
                    }
                }
            }
        }
    }

    fun cancel() {
        synchronized(lock) {
            pending = emptyList()
            job?.cancel()
            job = null
        }
    }
}
