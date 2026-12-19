package com.auralis.app.playback

import com.auralis.app.data.youtube.ResolvedStream
import com.auralis.app.data.youtube.ResolverKind
import com.auralis.app.domain.model.StreamQuality
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What decides which rendition a song is served as: the quality tier for the current network and
 * whether JioSaavn is tried before YouTube. Both are part of the cache key, so a copy cached under
 * one mode is never served under another.
 */
data class CacheMode(val quality: StreamQuality, val jioFirst: Boolean)

/** Every key of one song starts with this, whatever the mode. */
internal fun cacheKeyPrefix(videoId: String): String = "yt:$videoId@"

/** Cache key by song and mode, never by the signed, single-use stream URL. */
internal fun cacheKeyFor(videoId: String, mode: CacheMode): String =
    cacheKeyPrefix(videoId) + mode.quality.name + if (mode.jioFirst) "#j" else "#y"

/**
 * What the cache remembers about the copy it holds, so Now Playing and Audio Info can describe a
 * song that played without any resolver running. Written last, after the bytes: its presence is
 * the "this copy is complete" marker.
 */
@Serializable
data class CachedStreamMeta(
    val kind: String,
    val format: String = "",
    val mimeType: String? = null,
    val codec: String? = null,
    val extension: String? = null,
    val bitrate: Int? = null,
    val bitDepth: Int? = null,
    val resolver: String? = null,
    val kbps: Int = 0,
) {
    fun toJson(): String = JSON.encodeToString(this)

    /** The YouTube resolver result this copy came from; null for a JioSaavn copy. */
    fun toResolvedStream(): ResolvedStream? {
        if (kind != KIND_YOUTUBE) return null
        return ResolvedStream(
            url = "",
            format = format,
            mimeType = mimeType,
            codec = codec,
            extension = extension,
            bitrate = bitrate,
            bitDepth = bitDepth,
            resolver = resolver?.let { name -> runCatching { ResolverKind.valueOf(name) }.getOrNull() },
        )
    }

    companion object {
        const val KIND_YOUTUBE = "yt"
        const val KIND_JIO = "jio"
        private val JSON = Json { ignoreUnknownKeys = true }

        fun fromJson(text: String?): CachedStreamMeta? =
            text?.let { runCatching { JSON.decodeFromString<CachedStreamMeta>(it) }.getOrNull() }

        fun of(stream: ResolvedStream): CachedStreamMeta = CachedStreamMeta(
            kind = KIND_YOUTUBE,
            format = stream.format,
            mimeType = stream.mimeType,
            codec = stream.codec,
            extension = stream.extension,
            bitrate = stream.bitrate,
            bitDepth = stream.bitDepth,
            resolver = stream.resolver?.name,
        )

        fun jio(kbps: Int): CachedStreamMeta = CachedStreamMeta(kind = KIND_JIO, kbps = kbps)
    }
}
