package com.auralis.app.data.backup

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Reads the whole stream, but gives up as soon as it grows past [limit] bytes. */
internal fun InputStream.readBytesCapped(limit: Int): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        total += read
        if (total > limit) throw IllegalArgumentException("That backup is too large")
        output.write(buffer, 0, read)
    }
    return output.toByteArray()
}

/** [value] clamped to [min]..[max]; [default] when it is NaN or infinite. */
internal fun finiteFloat(value: Double, default: Float, min: Float, max: Float): Float =
    if (value.isFinite()) value.coerceIn(min.toDouble(), max.toDouble()).toFloat() else default
