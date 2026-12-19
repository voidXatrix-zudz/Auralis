package com.auralis.app.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.PlaceholderDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.auralis.app.logging.AppLog
import java.io.File

/**
 * Disk cache of COMPLETE songs, filled ahead of time by [AudioCacheFiller].
 *
 * Design rules (they are what keep this safe):
 * 1. A song is stored only once it has been fetched in full from ONE stream URL, so a copy never
 *    mixes renditions. The metadata entry ([META_STREAM]) is written last and is the "complete"
 *    marker; a partial or unverified copy is never served.
 * 2. Playback reads only complete copies, and from the cache alone (the upstream of the serving
 *    source is [PlaceholderDataSource], so it can never touch the network). Everything else plays through
 *    the existing resolver path, exactly as before this cache existed.
 * 3. Keys are song + [CacheMode], never the single-use signed URL.
 * 4. Nothing here may break playback: if the cache cannot open, every call degrades to "no cache".
 *
 * Exactly one instance may exist per process (a [SimpleCache] can only be opened once); it lives in
 * [com.auralis.app.AppContainer].
 */
class PlaybackCache(
    context: Context,
    private val maxBytes: Long = PlaybackTuning.CACHE_MAX_BYTES,
) {
    private val appContext = context.applicationContext
    private val cache: SimpleCache? by lazy { open() }

    /** Set by the playback service: the mode (quality tier, Jio-first) in force right now. */
    @Volatile var modeProvider: (() -> CacheMode)? = null

    /** Set by the playback service: called on the loader thread when a song starts from the cache. */
    @Volatile var onServedFromCache: ((videoId: String, meta: CachedStreamMeta) -> Unit)? = null

    private val failedIds = LinkedHashSet<String>()

    /** Opens the cache now (call off the main thread) so the first play does not pay for it. */
    fun warmUp() {
        cache
    }

    /** Whether the song's copy for the current mode is complete; returns its key, or null. */
    fun keyIfComplete(videoId: String): String? {
        val mode = modeProvider?.invoke() ?: return null
        val key = cacheKeyFor(videoId, mode)
        return key.takeIf { isComplete(it) }
    }

    fun isComplete(key: String): Boolean {
        val c = cache ?: return false
        return try {
            val metadata = c.getContentMetadata(key)
            val length = metadata.get(ContentMetadata.KEY_CONTENT_LENGTH, C.LENGTH_UNSET.toLong())
            length > 0L &&
                metadata.get(META_STREAM, null as String?) != null &&
                c.isCached(key, 0L, length)
        } catch (error: Exception) {
            false
        }
    }

    fun readMeta(key: String): CachedStreamMeta? {
        val c = cache ?: return null
        return runCatching { CachedStreamMeta.fromJson(c.getContentMetadata(key).get(META_STREAM, null as String?)) }
            .getOrNull()
    }

    /** Forgets every copy of this song (all modes). Used after a playback error. */
    fun invalidate(videoId: String) {
        val c = cache ?: return
        val prefix = cacheKeyPrefix(videoId)
        runCatching {
            c.keys.toList().filter { it.startsWith(prefix) }.forEach { c.removeResource(it) }
        }
    }

    /** Stops read-ahead from fetching this song again in this process (it failed during playback). */
    fun deny(videoId: String) {
        synchronized(failedIds) {
            failedIds.add(videoId)
            while (failedIds.size > MAX_DENIED) failedIds.remove(failedIds.first())
        }
    }

    fun isDenied(videoId: String): Boolean = synchronized(failedIds) { videoId in failedIds }

    /** Removes everything. */
    fun clear() {
        val c = cache ?: return
        runCatching { c.keys.toList().forEach { c.removeResource(it) } }
    }

    /** Bytes currently used on disk. */
    fun sizeBytes(): Long = cache?.cacheSpace ?: 0L

    /** True when the device has at least [minFreeBytes] of free space for the cache. */
    fun hasRoom(minFreeBytes: Long): Boolean =
        runCatching { appContext.noBackupFilesDir.usableSpace >= minFreeBytes }.getOrDefault(false)

    /**
     * Wraps [plain] (the existing resolving chain) so that a song with a complete cached copy is
     * read from disk and everything else goes through [plain] unchanged.
     */
    fun routedFactory(plain: DataSource.Factory): DataSource.Factory {
        val serving = servingFactory()
        return DataSource.Factory { PlaybackCacheDataSource(plain.createDataSource(), serving.createDataSource(), this) }
    }

    internal fun announceServed(videoId: String, key: String) {
        val meta = readMeta(key) ?: return
        onServedFromCache?.invoke(videoId, meta)
    }

    /**
     * Fetches the whole song from [upstream] into the cache under [key] and commits it, or returns
     * false and leaves nothing behind. Blocking: run it on an IO thread. [shouldContinue] is polled
     * between reads so a cancelled read-ahead stops within one buffer.
     */
    fun fill(
        key: String,
        url: String,
        meta: CachedStreamMeta,
        upstream: DataSource.Factory,
        shouldContinue: () -> Boolean,
    ): Boolean {
        val c = cache ?: return false
        if (isComplete(key)) return true
        // Never extend a partial copy: one fetch, one rendition.
        runCatching { c.removeResource(key) }
        val source = CacheDataSource.Factory()
            .setCache(c)
            .setUpstreamDataSourceFactory(upstream)
            .createDataSource()
        var committed = false
        try {
            val expected = source.open(DataSpec.Builder().setUri(Uri.parse(url)).setKey(key).build())
            // An unknown length cannot be verified, and an unverified copy is never kept.
            if (expected <= 0L) return false
            val buffer = ByteArray(FILL_BUFFER_BYTES)
            var read = 0L
            while (true) {
                if (!shouldContinue()) return false
                val count = source.read(buffer, 0, buffer.size)
                if (count == C.RESULT_END_OF_INPUT) break
                read += count
            }
            source.close()
            if (read != expected) return false
            val clen = parseClen(url)
            if (clen != null && clen != read) return false
            c.applyContentMetadataMutations(
                key,
                ContentMetadataMutations.setContentLength(ContentMetadataMutations(), read).set(META_STREAM, meta.toJson()),
            )
            committed = c.isCached(key, 0L, read)
            return committed
        } catch (error: Exception) {
            AppLog.d(TAG, "Read-ahead stopped: ${error.message}")
            return false
        } finally {
            runCatching { source.close() }
            if (!committed) runCatching { c.removeResource(key) }
        }
    }

    private fun servingFactory(): DataSource.Factory {
        val c = cache ?: return PlaceholderDataSource.FACTORY
        return CacheDataSource.Factory()
            .setCache(c)
            .setUpstreamDataSourceFactory(PlaceholderDataSource.FACTORY)
    }

    private fun open(): SimpleCache? = try {
        val dir = File(appContext.noBackupFilesDir, DIR_NAME).apply { mkdirs() }
        SimpleCache(dir, LeastRecentlyUsedCacheEvictor(maxBytes), StandaloneDatabaseProvider(appContext))
    } catch (error: Throwable) {
        AppLog.w(TAG, "Audio cache unavailable; playback continues without it", error)
        null
    }

    private companion object {
        const val TAG = "Cache"
        // noBackupFilesDir, not cacheDir: the system empties cache dirs under storage pressure, and
        // gigabytes of audio must never be offered to backup.
        const val DIR_NAME = "audio_cache"
        const val META_STREAM = "auralis_stream"
        const val FILL_BUFFER_BYTES = 64 * 1024
        const val MAX_DENIED = 64
    }
}
