package com.auralis.ui.nowplaying.lyrics

private const val MIN_GAP_MS = 4_000L
private const val MOSTLY_RIGHT = 0.85f
private const val GROUP_AGENT = "v1000"
private const val OTHER_AGENT = "v2000"

fun List<LyricLine>.withInstrumentalGaps(): List<LyricLine> {
    if (isEmpty()) return this
    val output = ArrayList<LyricLine>(size + 4)
    if (first().timeMs >= MIN_GAP_MS) output += LyricLine(0L, "")
    forEachIndexed { index, line ->
        output += line
        val next = getOrNull(index + 1) ?: return@forEachIndexed
        if (!line.hasKnownEnd) return@forEachIndexed
        val silence = next.timeMs - line.endMs
        if (silence >= MIN_GAP_MS && line.endMs > line.timeMs) output += LyricLine(line.endMs, "")
    }
    return output
}

/** Assigns alternating duet lanes when a lyrics source provides singer identity. */
fun lineAlignments(singers: List<String?>, types: Map<String, String>): List<LyricAlignment> {
    var left = true
    var lastVoice: String? = null
    var rightward = 0
    var placed = 0
    val sides = singers.map { singer ->
        if (singer.isNullOrEmpty()) return@map LyricAlignment.Start
        val type = types[singer] ?: when (singer) {
            GROUP_AGENT -> "group"
            OTHER_AGENT -> "other"
            else -> "person"
        }
        placed++
        if (type == "group") return@map LyricAlignment.Start
        when {
            lastVoice == null -> left = type != "other"
            singer != lastVoice -> left = !left
        }
        lastVoice = singer
        if (left) LyricAlignment.Start else {
            rightward++
            LyricAlignment.End
        }
    }
    if (placed == 0 || rightward.toFloat() / placed < MOSTLY_RIGHT) return sides
    return sides.map { if (it == LyricAlignment.Start) LyricAlignment.End else LyricAlignment.Start }
}

internal class TimedRun(val startMs: Long, val endMs: Long, val raw: String)

/** Combines adjacent timed syllable runs into the source's word boundaries. */
internal fun wordsFromRuns(runs: List<TimedRun>, spacingIsExplicit: Boolean = false): List<LyricWord> {
    val glue = spacingIsExplicit || runs.any { run -> run.raw.any(Char::isWhitespace) }
    val words = ArrayList<LyricWord>()
    val current = StringBuilder()
    val syllables = ArrayList<LyricSyllable>()
    var wordStart = 0L
    var wordEnd = 0L

    fun flush() {
        if (current.isNotEmpty()) {
            val text = current.toString()
            words += LyricWord(wordStart, maxOf(wordStart, wordEnd), text, LyricSyllable.normalized(syllables, text.length))
        }
        current.setLength(0)
        syllables.clear()
    }

    for (run in runs) {
        val content = run.raw.trim()
        if (content.isEmpty()) {
            flush()
            continue
        }
        val joins = glue && current.isNotEmpty() && !run.raw.first().isWhitespace() &&
            !current.last().isUnspacedScript() && !content.first().isUnspacedScript()
        if (!joins) flush()
        if (current.isEmpty()) {
            wordStart = run.startMs
            wordEnd = run.startMs
        }
        val charStart = current.length
        current.append(content)
        val safeEnd = maxOf(run.startMs, run.endMs)
        syllables += LyricSyllable(run.startMs, safeEnd, charStart, current.length)
        wordEnd = maxOf(wordEnd, safeEnd)
        if (!glue || run.raw.last().isWhitespace()) flush()
    }
    flush()
    return words
}

private fun Char.isUnspacedScript(): Boolean =
    this in '\u3400'..'\u9fff' || this in '\u3040'..'\u30ff' ||
        this in '\u3000'..'\u303f' || this in '\uff00'..'\uffef' || this in '\u0e00'..'\u0e7f'

/** Moves a final parenthesized backing phrase onto its own timing lane when word boundaries allow it. */
fun List<LyricLine>.withBackgroundVocals(): List<LyricLine> = map(LyricLine::splitTrailingBracket)

private fun LyricLine.splitTrailingBracket(): LyricLine {
    if (background != null || isGap) return this
    val open = trailingBracketStart(text) ?: return this
    val lead = text.substring(0, open).trimEnd()
    val backingText = text.substring(open).trim()
    if (lead.isEmpty() || backingText.none(Char::isLetterOrDigit)) return this
    if (words.isEmpty()) {
        return copy(text = lead, background = LyricLine(timeMs, backingText, sungUntilMs = sungUntilMs))
    }
    var offset = 0
    var split = -1
    for (index in words.indices) {
        if (offset == open) {
            split = index
            break
        }
        if (offset > open) break
        offset += words[index].text.length + 1
    }
    if (split <= 0) return this
    val backingWords = words.drop(split)
    return copy(
        text = lead,
        words = words.take(split),
        background = LyricLine(backingWords.first().startMs, backingText, backingWords),
    )
}

private fun trailingBracketStart(text: String): Int? {
    if (!text.endsWith(')')) return null
    var depth = 0
    for (index in text.indices.reversed()) {
        when (text[index]) {
            ')' -> depth++
            '(' -> {
                depth--
                if (depth == 0) return index.takeIf { it > 0 }
            }
        }
    }
    return null
}
