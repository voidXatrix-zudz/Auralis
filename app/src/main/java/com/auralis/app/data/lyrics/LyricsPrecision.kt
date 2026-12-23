package com.auralis.app.data.lyrics

import com.auralis.app.domain.model.Track
import java.text.Normalizer
import kotlin.math.abs

/** Conservative, deterministic checks applied to every remote response before it reaches the UI. */
internal object LyricsPrecision {
    private val noise = Regex("(?i)(\\[official\\s+(video|audio|music video)]|\\((remaster(ed)?|live|official video|feat\\.? [^)]*)[^)]*\\)|\\s[-–]\\s(live|remaster(ed)?).*$)")
    private val nonLyric = Regex("(?i)^(instrumental|no lyrics( found)?|lyrics provided by|paroles de|embed|advertisement|subscribe to).*$")
    private val tags = Regex("\\[[^]]*]")
    private val spaces = Regex("\\s+")

    fun normalize(value: String): String = Normalizer.normalize(value.lowercase().replace(noise, " "), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace('_', ' ')
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .replace(spaces, " ").trim()

    fun artistNames(value: String): List<String> = value
        .replace(Regex("(?i)\\b(feat(uring)?|ft)\\.?\\s+"), ",")
        .replace(Regex("\\s+/\\s+"), ",")
        .split(',', '&', ';', '·', '|', '×', '+')
        .map { it.trim() }.filter(String::isNotBlank).distinct()

    data class Check(val accepted: Boolean, val score: Int, val reason: String, val verified: Boolean = true)

    fun sanitize(raw: String): String {
        val decoded = raw.replace("&amp;", "&", true).replace("&quot;", "\"", true)
            .replace("&#39;", "'", true).replace("&apos;", "'", true)
            .replace("&lt;", "<", true).replace("&gt;", ">", true)
            .replace(Regex("&#(\\d+);")) { match -> match.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: match.value }
        val seen = HashSet<String>()
        return decoded.replace("\r\n", "\n").replace('\r', '\n').lineSequence()
            .filterNot { line -> nonLyric.matches(normalize(tags.replace(line, "").trim())) }
            .filter { line ->
                val stamp = Regex("^\\[(\\d{1,3}:\\d{1,2}[.:]\\d{1,3})](.*)$").matchEntire(line.trim())
                if (stamp == null) true else seen.add("${stamp.groupValues[1]}|${normalize(stamp.groupValues[2])}")
            }
            .joinToString("\n").trim()
    }

    fun check(
        track: Track,
        raw: String,
        candidateTitle: String? = null,
        candidateArtist: String? = null,
        candidateDurationMs: Long? = null,
    ): Check {
        val originalTextLines = raw.lineSequence().map { normalize(tags.replace(it, "").trim()) }
            .filter(String::isNotBlank).toList()
        if (originalTextLines.isNotEmpty() && originalTextLines.all(nonLyric::matches)) {
            return Check(false, 0, "boilerplate/instrumental", verified = false)
        }
        val lines = sanitize(raw).replace("\r", "").lineSequence().map(String::trim)
            .filterNot { Regex("(?i)^\\[(ti|ar|al|length|offset):").containsMatchIn(it) }
            .toList()
        val lyricLines = lines
            .map { tags.replace(it, "").replace(Regex("<\\d{1,2}:\\d{2}(\\.\\d{1,3})?>"), "").trim() }
            .filter(String::isNotBlank)
        if (raw.isBlank() || lyricLines.isEmpty()) return Check(false, 0, "empty", verified = false)
        val normalizedLines = lyricLines.map(::normalize).filter(String::isNotBlank)
        if (normalizedLines.any { nonLyric.matches(it) }) return Check(false, 0, "boilerplate/instrumental", verified = false)
        if (normalizedLines.size < 4 || normalizedLines.joinToString(" ").length < 40) return Check(false, 0, "too short", verified = false)

        val headers = Regex("(?im)^\\[(ti|ar|al|length):\\s*([^]]*)]").findAll(raw)
            .associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }
        val title = headers["ti"]?.takeIf(String::isNotBlank) ?: candidateTitle?.takeIf(String::isNotBlank)
        val artist = headers["ar"]?.takeIf(String::isNotBlank) ?: candidateArtist?.takeIf(String::isNotBlank)
        val hasMetadata = title != null || artist != null

        // Enforce version-tag parity BEFORE stripping edit/noise suffixes.
        if (title != null && LyricsMatcher.versionOf(track.title) != LyricsMatcher.versionOf(title)) {
            return Check(false, 0, "version mismatch", verified = false)
        }

        val titleScore = title?.let { similarity(track.title, it) } ?: 0.55
        val wantedArtists = artistNames(track.artist).map(::normalize)
        val actualArtists = artist?.let(::artistNames)?.map(::normalize).orEmpty()
        val artistScore = when {
            wantedArtists.isEmpty() || actualArtists.isEmpty() -> 0.50
            wantedArtists.any { want -> actualArtists.any { got -> similarity(want, got) >= 0.72 } } -> 1.0
            else -> 0.0
        }
        if (title != null && titleScore < 0.72) return Check(false, 0, "title mismatch", verified = false)
        if (artist != null && wantedArtists.isNotEmpty() && artistScore == 0.0) {
            return Check(false, 0, "artist mismatch", verified = false)
        }

        val requestedDuration = track.durationMs.takeIf { it > 0 }
        val declaredDuration = headers["length"]?.let(::durationMs) ?: candidateDurationMs?.takeIf { it > 0 }
        val timestamps = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]").findAll(raw)
            .mapNotNull { m ->
                val fraction = m.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                (m.groupValues[1].toLongOrNull() ?: return@mapNotNull null) * 60_000L +
                    (m.groupValues[2].toLongOrNull() ?: return@mapNotNull null) * 1_000L + fraction
            }.toList()
        val lastTime = timestamps.maxOrNull()
        val isSynced = timestamps.isNotEmpty()

        // Hard duration gate for synced lyrics.
        var durationPenalty = 0
        if (requestedDuration != null && declaredDuration != null) {
            val delta = abs(requestedDuration - declaredDuration)
            if (isSynced && delta > 5_000L) {
                return Check(false, 0, "duration mismatch", verified = false)
            } else if (delta > 2_000L && delta <= 4_500L) {
                durationPenalty = 14
            } else if (delta > 4_500L) {
                durationPenalty = 20
            }
        }
        // When duration metadata is missing, validate BOTH upper and lower timestamp bounds.
        if (requestedDuration != null && lastTime != null) {
            if (lastTime > requestedDuration + 3_000L) {
                return Check(false, 0, "timestamps exceed track duration", verified = false)
            }
            if (declaredDuration == null && requestedDuration >= 90_000L && lastTime < (requestedDuration * 0.55).toLong()) {
                return Check(false, 0, "timestamps too short for track duration", verified = false)
            }
        }

        val durationScore = if (requestedDuration == null || declaredDuration == null) 0.50
            else when (abs(requestedDuration - declaredDuration)) {
                in 0..2_000 -> 1.0
                in 2_001..4_500 -> 0.55
                else -> 0.25
            }
        val rawScore = ((titleScore * 50) + (artistScore * 35) + (durationScore * 10) + 5).toInt() - durationPenalty
        val verified = hasMetadata && (requestedDuration == null || declaredDuration != null || lastTime != null)
        // Header-less / unverified hits MUST stay below WORD_FAST_SCORE (70) so verified hits win.
        val score = if (verified) rawScore.coerceIn(0, 100) else rawScore.coerceIn(0, 66)
        val accepted = if (verified) score >= MIN_SCORE else (isSynced && score >= 52)
        return Check(accepted, score, if (accepted) (if (verified) "accepted" else "unverified-fallback") else "below threshold", verified = verified)
    }

    fun similarity(a: String, b: String): Double {
        val x = normalize(a).split(' ').filter(String::isNotBlank).toSet()
        val y = normalize(b).split(' ').filter(String::isNotBlank).toSet()
        if (x.isEmpty() || y.isEmpty()) return 0.0
        return 2.0 * x.intersect(y).size / (x.size + y.size)
    }

    fun lyricSimilarity(a: String, b: String): Double {
        fun lines(raw: String) = raw.lineSequence()
            .filterNot { Regex("(?i)^\\[(ti|ar|al|length|offset):").containsMatchIn(it.trim()) }
            .map { normalize(tags.replace(it, "").replace(Regex("<[^>]+>"), "")) }
            .filter { it.length >= 3 }
            .toSet()
        val left = lines(a)
        val right = lines(b)
        if (left.isEmpty() || right.isEmpty()) return 0.0
        val common = left.count { x -> right.any { y -> similarity(x, y) >= 0.78 } }
        return 2.0 * common / (left.size + right.size)
    }

    internal fun durationMs(raw: String): Long? = runCatching {
        val parts = raw.split(':')
        when (parts.size) {
            2 -> (parts[0].toLong() * 60_000L) + (parts[1].toDouble() * 1_000).toLong()
            3 -> (parts[0].toLong() * 3_600_000L) + (parts[1].toLong() * 60_000L) + (parts[2].toDouble() * 1_000).toLong()
            else -> null
        }
    }.getOrNull()

    private const val MIN_SCORE = 72
}
