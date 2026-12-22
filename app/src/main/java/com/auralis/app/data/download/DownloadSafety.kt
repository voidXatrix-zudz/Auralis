package com.auralis.app.data.download

import java.io.File

private val VIDEO_ID_PATTERN = Regex("^[A-Za-z0-9_-]{1,64}$")

/** A video id becomes part of file names, so it must never contain path characters. */
internal fun isSafeVideoId(videoId: String): Boolean = VIDEO_ID_PATTERN.matches(videoId)

/** True when [file] resolves to a direct child of [dir]. */
internal fun isDirectChild(file: File, dir: File): Boolean =
    runCatching { file.canonicalFile.parentFile == dir.canonicalFile }.getOrDefault(false)
