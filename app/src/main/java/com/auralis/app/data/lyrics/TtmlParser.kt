package com.auralis.app.data.lyrics

/**
 * Converts Apple-style word-timed TTML (as served by lrc.red / BiniLyrics and the BetterLyrics API)
 * into enhanced LRC, so it flows through the existing [com.auralis.app.domain.lyrics.LrcParser] and
 * the lyrics screens need no changes.
 *
 * Each `<p>` becomes a `[mm:ss.mmm]` line; its timed `<span>` children become inline `<mm:ss.mmm>`
 * word tags. Malformed or lyric-less input yields `null` and never throws.
 */
internal object TtmlParser {

    private val pBlock = Regex("(?s)<p\\b([^>]*)>(.*?)</p>", RegexOption.IGNORE_CASE)
    private val spanBlock = Regex("(?s)<span\\b([^>]*)>(.*?)</span>", RegexOption.IGNORE_CASE)
    private val beginAttr = Regex("\\bbegin\\s*=\\s*\"([^\"]*)\"", RegexOption.IGNORE_CASE)
    private val endAttr = Regex("\\bend\\s*=\\s*\"([^\"]*)\"", RegexOption.IGNORE_CASE)
    private val anyTag = Regex("<[^>]+>")
    private val whitespace = Regex("\\s+")

    private data class SpanToken(
        val startMs: Long,
        val endMs: Long?,
        val text: String,
        val joinsNext: Boolean,
    )

    /** Enhanced-LRC text, or null when [ttml] is blank or carries no timed lines. */
    fun parse(ttml: String?): String? {
        if (ttml.isNullOrBlank()) return null
        val lines = mutableListOf<String>()
        for (match in pBlock.findAll(ttml)) {
            val attrs = match.groupValues[1]
            val lineStart = timeOf(beginAttr.find(attrs)?.groupValues?.get(1)) ?: continue
            val lineEnd = timeOf(endAttr.find(attrs)?.groupValues?.get(1))?.takeIf { it > lineStart }
            val inner = match.groupValues[2]
            val tokens = extractSpanTokens(inner)
            val text = plain(inner)
            lines += when {
                text.isEmpty() -> "[${lrcTimestamp(lineStart)}]"
                tokens.isNotEmpty() -> buildString {
                    append('[').append(lrcTimestamp(lineStart)).append(']')
                    tokens.forEachIndexed { index, token ->
                        append('<').append(lrcTimestamp(token.startMs)).append('>').append(token.text)
                        if (token.endMs != null && token.endMs > token.startMs) {
                            append('<').append(lrcTimestamp(token.endMs)).append('>')
                        }
                        if (!token.joinsNext && index < tokens.lastIndex) {
                            append(' ')
                        }
                    }
                    if (lineEnd != null) {
                        val lastTokenEnd = tokens.last().endMs
                        if (lastTokenEnd == null || lineEnd != lastTokenEnd) {
                            append('<').append(lrcTimestamp(lineEnd)).append('>')
                        }
                    }
                }
                else -> buildString {
                    append('[').append(lrcTimestamp(lineStart)).append(']').append(text)
                    if (lineEnd != null) {
                        append('<').append(lrcTimestamp(lineEnd)).append('>')
                    }
                }
            }
        }
        return lines.takeIf { it.isNotEmpty() }?.joinToString("\n")
    }

    private fun extractSpanTokens(inner: String): List<SpanToken> {
        val rawMatches = spanBlock.findAll(inner).toList()
        if (rawMatches.isEmpty()) return emptyList()

        data class RawSpan(
            val range: IntRange,
            val startMs: Long,
            val endMs: Long?,
            val trimmed: String,
            val hasLeadingSpace: Boolean,
            val hasTrailingSpace: Boolean,
        )

        val timed = rawMatches.mapNotNull { span ->
            val attrs = span.groupValues[1]
            val start = timeOf(beginAttr.find(attrs)?.groupValues?.get(1)) ?: return@mapNotNull null
            val end = timeOf(endAttr.find(attrs)?.groupValues?.get(1))?.takeIf { it > start }
            val decoded = decode(span.groupValues[2].replace(anyTag, ""))
            val trimmed = decoded.replace(whitespace, " ").trim()
            if (trimmed.isEmpty()) return@mapNotNull null
            RawSpan(
                range = span.range,
                startMs = start,
                endMs = end,
                trimmed = trimmed,
                hasLeadingSpace = decoded.firstOrNull()?.isWhitespace() == true,
                hasTrailingSpace = decoded.lastOrNull()?.isWhitespace() == true,
            )
        }
        if (timed.isEmpty()) return emptyList()

        return timed.mapIndexed { index, current ->
            val next = timed.getOrNull(index + 1)
            val joinsNext = if (next == null) {
                false
            } else {
                val between = decode(inner.substring(current.range.last + 1, next.range.first).replace(anyTag, ""))
                val hasGapSpace = between.any { it.isWhitespace() }
                !current.hasTrailingSpace && !next.hasLeadingSpace && !hasGapSpace
            }
            SpanToken(
                startMs = current.startMs,
                endMs = current.endMs,
                text = current.trimmed,
                joinsNext = joinsNext,
            )
        }
    }

    /** Text of a `<p>`/`<span>` with its tags removed and XML entities decoded. */
    private fun plain(inner: String): String = decode(inner.replace(anyTag, "")).replace(whitespace, " ").trim()

    /** `ss.mmm`, `mm:ss.mmm` or `hh:mm:ss.mmm` to milliseconds. */
    private fun timeOf(value: String?): Long? {
        val text = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val parts = text.split(':')
        return runCatching {
            when (parts.size) {
                1 -> seconds(parts[0])
                2 -> parts[0].toLong() * 60_000L + seconds(parts[1])
                3 -> parts[0].toLong() * 3_600_000L + parts[1].toLong() * 60_000L + seconds(parts[2])
                else -> null
            }
        }.getOrNull()
    }

    private fun seconds(value: String): Long {
        val dot = value.indexOf('.')
        if (dot < 0) return value.toLong() * 1_000L
        val whole = value.substring(0, dot).toLongOrNull() ?: return 0L
        val fraction = value.substring(dot + 1).padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        return whole * 1_000L + fraction
    }

    private fun decode(value: String): String {
        if ('&' !in value) return value
        return buildString(value.length) {
            var index = 0
            while (index < value.length) {
                val amp = value.indexOf('&', index)
                if (amp < 0) {
                    append(value, index, value.length)
                    break
                }
                append(value, index, amp)
                val semi = value.indexOf(';', amp)
                val entity = if (semi in (amp + 1)..(amp + 10)) value.substring(amp + 1, semi) else null
                val decoded = when {
                    entity == null -> null
                    entity == "amp" -> "&"
                    entity == "lt" -> "<"
                    entity == "gt" -> ">"
                    entity == "quot" -> "\""
                    entity == "apos" -> "'"
                    entity.startsWith("#x") || entity.startsWith("#X") ->
                        entity.substring(2).toIntOrNull(16)?.let { code -> String(Character.toChars(code)) }
                    entity.startsWith("#") ->
                        entity.substring(1).toIntOrNull()?.let { code -> String(Character.toChars(code)) }
                    else -> null
                }
                if (decoded == null) {
                    append(value, amp, (semi.takeIf { it >= 0 }?.plus(1)) ?: (amp + 1))
                    index = if (semi >= 0) semi + 1 else amp + 1
                } else {
                    append(decoded)
                    index = semi + 1
                }
            }
        }
    }
}

/** Milliseconds to an LRC `mm:ss.mmm` timestamp, shared by the TTML and LyricsPlus conversions. */
internal fun lrcTimestamp(ms: Long): String {
    val value = ms.coerceAtLeast(0L)
    return "%02d:%02d.%03d".format(value / 60_000, (value % 60_000) / 1_000, value % 1_000)
}
