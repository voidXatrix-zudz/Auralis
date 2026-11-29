package com.auralis.app.domain.model

import android.os.Bundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

@Serializable
enum class StreamSource {
    JIOSAAVN, YOUTUBE_INNERTUBE, YOUTUBE_NEWPIPE, YOUTUBE_JS, DOWNLOADED, LOCAL, UNKNOWN,
}

@Serializable
data class StreamInfo(
    val source: StreamSource = StreamSource.UNKNOWN,
    val qualityLabel: String? = null,
    val codec: String? = null,
    val container: String? = null,
    val bitrateKbps: Int? = null,
    val sampleRateHz: Int? = null,
    val fallbackUsed: Boolean = false,
    val fallbackReason: String? = null,
    val bitDepth: Int? = null,
)

const val STREAM_INFO_SOURCE = "auralis.stream.source"
const val STREAM_INFO_QUALITY = "auralis.stream.quality"
const val STREAM_INFO_CODEC = "auralis.stream.codec"
const val STREAM_INFO_CONTAINER = "auralis.stream.container"
const val STREAM_INFO_BITRATE = "auralis.stream.bitrate"
const val STREAM_INFO_SAMPLE_RATE = "auralis.stream.sample_rate"
const val STREAM_INFO_BIT_DEPTH = "auralis.stream.bit_depth"
const val STREAM_INFO_FALLBACK = "auralis.stream.fallback"
const val STREAM_INFO_FALLBACK_REASON = "auralis.stream.fallback_reason"

fun Bundle.putStreamInfo(info: StreamInfo?) {
    if (info == null) return
    putString(STREAM_INFO_SOURCE, info.source.name)
    putString(STREAM_INFO_QUALITY, info.qualityLabel)
    putString(STREAM_INFO_CODEC, info.codec)
    putString(STREAM_INFO_CONTAINER, info.container)
    putInt(STREAM_INFO_BITRATE, info.bitrateKbps ?: 0)
    putInt(STREAM_INFO_SAMPLE_RATE, info.sampleRateHz ?: 0)
    putInt(STREAM_INFO_BIT_DEPTH, info.bitDepth ?: 0)
    putBoolean(STREAM_INFO_FALLBACK, info.fallbackUsed)
    putString(STREAM_INFO_FALLBACK_REASON, info.fallbackReason)
}

fun Bundle?.streamInfo(): StreamInfo? {
    val bundle = this ?: return null
    val source = bundle.getString(STREAM_INFO_SOURCE)?.let { runCatching { StreamSource.valueOf(it) }.getOrNull() }
        ?: return null
    return StreamInfo(
        source = source,
        qualityLabel = bundle.getString(STREAM_INFO_QUALITY),
        codec = bundle.getString(STREAM_INFO_CODEC),
        container = bundle.getString(STREAM_INFO_CONTAINER),
        bitrateKbps = bundle.getInt(STREAM_INFO_BITRATE).takeIf { it > 0 },
        sampleRateHz = bundle.getInt(STREAM_INFO_SAMPLE_RATE).takeIf { it > 0 },
        bitDepth = bundle.getInt(STREAM_INFO_BIT_DEPTH).takeIf { it > 0 },
        fallbackUsed = bundle.getBoolean(STREAM_INFO_FALLBACK),
        fallbackReason = bundle.getString(STREAM_INFO_FALLBACK_REASON),
    )
}

object StreamInfoRegistry {
    private const val MAX_ENTRIES = 64
    private val _items = MutableStateFlow<Map<String, StreamInfo>>(emptyMap())
    val items = _items.asStateFlow()

    fun publish(mediaId: String, info: StreamInfo) {
        if (mediaId.isBlank()) return
        _items.update { current ->
            val next = LinkedHashMap<String, StreamInfo>(current.size + 1)
            current.forEach { (key, value) -> if (key != mediaId) next[key] = value }
            next[mediaId] = info
            while (next.size > MAX_ENTRIES) next.remove(next.keys.first())
            next
        }
    }

    fun current(mediaId: String?): StreamInfo? = mediaId?.let { _items.value[it] }
}

fun StreamSource.displayName(): String = when (this) {
    StreamSource.JIOSAAVN -> "JioSaavn"
    StreamSource.YOUTUBE_INNERTUBE -> "YouTube · InnerTube"
    StreamSource.YOUTUBE_NEWPIPE -> "YouTube · NewPipe"
    StreamSource.YOUTUBE_JS -> "YouTube · YouTube.js"
    StreamSource.DOWNLOADED -> "Downloaded"
    StreamSource.LOCAL -> "Local file"
    StreamSource.UNKNOWN -> "Unknown"
}
