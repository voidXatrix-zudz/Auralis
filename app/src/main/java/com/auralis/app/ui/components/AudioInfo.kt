package com.auralis.app.ui.components

import com.auralis.app.domain.audio.isHiRes
import com.auralis.app.domain.audio.isLossless
import com.auralis.app.domain.model.Track
import com.auralis.app.domain.model.StreamInfo
import com.auralis.app.domain.model.StreamSource
import com.auralis.app.data.youtube.AUDIO_UNKNOWN

/** Text for the audio-quality capsule, or null when the file has nothing worth showing. */
data class QualityBadgeContent(val tag: String?, val details: String)

fun Track.qualityBadgeContent(): QualityBadgeContent? {
    val parts = listOfNotNull(
        codec?.takeIf { it.isNotBlank() }?.uppercase(),
        bitDepth?.takeIf { it > 0 }?.let { "$it-bit" },
        sampleRateHz?.takeIf { it > 0 }?.let { "%.1f kHz".format(it / 1000f) },
    )
    val tag = when {
        isHiRes -> "HI-RES"
        isLossless -> "LOSSLESS"
        else -> null
    }
    if (tag == null && parts.isEmpty()) return null
    return QualityBadgeContent(tag, parts.joinToString(" · "))
}

/** Formats the one-line codec/quality label shared by all Now Playing layouts. */
fun audioQualityLabel(streamInfo: StreamInfo?): String {
    if (streamInfo == null || streamInfo.source == StreamSource.UNKNOWN) return AUDIO_UNKNOWN
    val codec = canonicalAudioCodec(streamInfo.codec) ?: return AUDIO_UNKNOWN
    return when (codec) {
        "FLAC", "ALAC", "WAV" -> streamInfo.bitDepth?.takeIf { it > 0 }?.let { "$codec · $it-bit" } ?: codec
        else -> streamInfo.bitrateKbps?.takeIf { it > 0 }?.let { "$codec · $it kbps" } ?: codec
    }
}

internal fun canonicalAudioCodec(value: String?): String? {
    val normalized = value.orEmpty().lowercase()
    return when {
        "flac" in normalized -> "FLAC"
        "alac" in normalized -> "ALAC"
        "wav" in normalized || "wave" in normalized -> "WAV"
        "opus" in normalized -> "Opus"
        "vorbis" in normalized -> "Vorbis"
        "mp3" in normalized || "mpeg" in normalized -> "MP3"
        "aac" in normalized || "mp4a" in normalized -> "AAC"
        else -> null
    }
}
