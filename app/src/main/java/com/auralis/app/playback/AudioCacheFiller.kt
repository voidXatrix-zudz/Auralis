package com.auralis.app.playback

import android.content.Context
import android.net.Uri
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.auralis.app.data.network.NetworkQuality
import com.auralis.app.data.provider.jiosaavn.JioSaavnProvider
import com.auralis.app.data.provider.jiosaavn.jioSaavnMaxKbps
import com.auralis.app.data.youtube.YOUTUBE_USER_AGENT
import com.auralis.app.data.youtube.YouTubeRepository
import com.auralis.app.domain.model.AppSettings
import com.auralis.app.logging.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient

/**
 * Fetches one upcoming song into [PlaybackCache].
 *
 * It resolves the stream the same way live playback would for the current mode (JioSaavn first
 * when that setting is on, otherwise YouTube at the effective quality), then reads the whole file
 * from that single URL in range requests. If the JioSaavn lookup does not produce a stream the song
 * is simply not cached and plays live as usual.
 */
class AudioCacheFiller(
    private val context: Context,
    private val cache: PlaybackCache,
    http: OkHttpClient,
    private val youtube: YouTubeRepository,
    private val jioSaavn: JioSaavnProvider,
    private val settings: () -> AppSettings,
) {
    private val upstream = RangedDataSource.Factory(
        OkHttpDataSource.Factory(http).setUserAgent(YOUTUBE_USER_AGENT),
        PlaybackTuning.FILL_CHUNK_BYTES,
    )

    /** Read-ahead only on connections where whole-song fetches are acceptable. */
    fun isAllowed(): Boolean {
        val current = settings()
        if (!NetworkQuality.allowPrefetch(context, current)) return false
        if (!PlaybackTuning.READ_AHEAD_ON_METERED && NetworkQuality.isMetered(context)) return false
        return cache.hasRoom(PlaybackTuning.CACHE_MIN_FREE_BYTES)
    }

    suspend fun fill(track: UpcomingTrack) {
        val current = settings()
        val mode = CacheMode(NetworkQuality.effective(context, current), current.jioSaavnEnabled && current.jioSaavnFirst)
        val key = cacheKeyFor(track.videoId, mode)
        if (cache.isDenied(track.videoId) || cache.isComplete(key)) return
        val startedAt = System.currentTimeMillis()
        val target = resolveTarget(track, mode) ?: run {
            AppLog.d(TAG, "No stream to read ahead for ${track.videoId}; it will play live")
            return
        }
        val job = currentCoroutineContext().job
        val stored = runInterruptible(Dispatchers.IO) {
            cache.fill(key, target.url, target.meta, upstream) { job.isActive }
        }
        if (stored) {
            AppLog.i(TAG, "Read ahead ${track.videoId} (${target.meta.kind}) in ${System.currentTimeMillis() - startedAt} ms")
        }
    }

    private class Target(val url: String, val meta: CachedStreamMeta)

    private suspend fun resolveTarget(track: UpcomingTrack, mode: CacheMode): Target? {
        if (!mode.jioFirst) {
            val resolved = youtube.resolveStream(track.videoId, mode.quality)
            return Target(resolved.url, CachedStreamMeta.of(resolved))
        }
        // Same inputs live playback derives from the playback URI.
        val uri = Uri.parse(track.uri)
        val title = uri.getQueryParameter("title").orEmpty()
        val artist = uri.getQueryParameter("artist").orEmpty()
        if (title.isBlank() || artist.isBlank()) return null
        val duration = uri.getQueryParameter("duration")?.toLongOrNull()?.div(1000L)?.toInt()
        val song = withTimeoutOrNull(JIO_MATCH_BUDGET_MS) { jioSaavn.match(title, artist, duration) } ?: return null
        val stream = withTimeoutOrNull(JIO_RESOLVE_BUDGET_MS) {
            jioSaavn.resolveStreamInfo(song, jioSaavnMaxKbps(mode.quality))
        } ?: return null
        return Target(stream.url, CachedStreamMeta.jio(stream.bitrateKbps))
    }

    private companion object {
        const val TAG = "Cache"
        // Keep in sync with PlaybackService.JIO_MATCH_BUDGET_MS / JIO_RESOLVE_BUDGET_MS.
        const val JIO_MATCH_BUDGET_MS = 2_500L
        const val JIO_RESOLVE_BUDGET_MS = 3_000L
    }
}
