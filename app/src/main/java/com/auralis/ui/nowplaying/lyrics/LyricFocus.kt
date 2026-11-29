package com.auralis.ui.nowplaying.lyrics

/** Indices of vocals which are active now, including overlaps with known sung ends. */
fun activeLyricRows(lines: List<LyricLine>, positionMs: Long): List<Int> {
    val latest = lines.indexOfLast { it.timeMs <= positionMs }
    if (latest < 0) return emptyList()
    return (0..latest).filter { index ->
        val line = lines[index]
        val backingLead = line.background?.words?.firstOrNull()?.startMs?.minus(250L)
        index == latest || (!line.isGap &&
            (((line.hasKnownEnd || line.background?.hasKnownEnd == true) && positionMs < line.endMs) ||
                (backingLead != null && positionMs >= backingLead && positionMs < line.endMs)))
    }
}

/** Start the scroll run before a downbeat so the focused row settles as its first word arrives. */
fun scrollLead(lines: List<LyricLine>, positionMs: Long): Int {
    if (lines.isEmpty()) return -1
    val next = lines.indexOfFirst { it.timeMs > positionMs }
    return when {
        next < 0 -> lines.lastIndex
        next == 0 -> 0
        else -> next - 1
    }
}
