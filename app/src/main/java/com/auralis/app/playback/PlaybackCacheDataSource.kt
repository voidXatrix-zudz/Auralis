package com.auralis.app.playback

import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.auralis.app.data.youtube.videoIdFromPlaybackUri
import com.auralis.app.logging.AppLog
import java.io.IOException

/**
 * Chooses, per open, between the cache and the existing resolving chain.
 *
 * A song with a complete cached copy ([PlaybackCache.keyIfComplete]) is read from disk with no
 * network and no URL resolution at all. Anything else, including every local file, goes to [plain]
 * untouched. If the cached copy cannot be opened it is dropped and [plain] takes over, so a
 * damaged cache entry costs one retry, never a failed song.
 */
internal class PlaybackCacheDataSource(
    private val plain: DataSource,
    private val serving: DataSource,
    private val gate: PlaybackCache,
) : DataSource {
    private var active: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        plain.addTransferListener(transferListener)
        serving.addTransferListener(transferListener)
    }

    @Throws(IOException::class)
    override fun open(dataSpec: DataSpec): Long {
        val videoId = videoIdFromPlaybackUri(dataSpec.uri.toString())
        val key = videoId?.let(gate::keyIfComplete)
        if (videoId != null && key != null) {
            try {
                val length = serving.open(dataSpec.buildUpon().setKey(key).build())
                active = serving
                if (PlaybackTiming.isFreshTap()) {
                    AppLog.i("Timing", "tap→cache open in ${PlaybackTiming.sinceTap()} ms")
                }
                gate.announceServed(videoId, key)
                return length
            } catch (error: IOException) {
                runCatching { serving.close() }
                gate.invalidate(videoId)
                AppLog.w("Cache", "Cached copy unreadable; playing live instead", error)
            }
        }
        active = plain
        return plain.open(dataSpec)
    }

    @Throws(IOException::class)
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        (active ?: throw IOException("Data source is not open")).read(buffer, offset, length)

    override fun getUri(): Uri? = active?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders ?: emptyMap()

    @Throws(IOException::class)
    override fun close() {
        val current = active
        active = null
        current?.close()
    }
}
