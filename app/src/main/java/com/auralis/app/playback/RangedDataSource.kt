package com.auralis.app.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import java.io.IOException

private const val UNSET = -1L // same value as C.LENGTH_UNSET
private const val MAX_EMPTY_CHUNKS = 3

private val CONTENT_RANGE = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""", RegexOption.IGNORE_CASE)
private val CLEN = Regex("[?&]clen=(\\d+)")

/** Total resource size from `Content-Range: bytes 0-1048575/5242880`, or null when absent or `*`. */
internal fun parseContentRangeTotal(value: String?): Long? {
    val match = CONTENT_RANGE.matchEntire(value?.trim().orEmpty()) ?: return null
    return match.groupValues[3].toLongOrNull()
}

/** The `clen` query parameter signed googlevideo URLs carry: the full stream size in bytes. */
internal fun parseClen(url: String?): Long? =
    url?.let { CLEN.find(it)?.groupValues?.get(1)?.toLongOrNull() }

/** Size of the next range request: one chunk, or whatever the caller still wants if that is less. */
internal fun nextChunkLength(chunkBytes: Long, requestRemaining: Long): Long =
    if (requestRemaining == UNSET) chunkBytes else minOf(chunkBytes, requestRemaining)

/** What [DataSource.open] must return: bytes readable from [position], or [UNSET] when unknown. */
internal fun openedLength(position: Long, total: Long, requestLength: Long): Long {
    val available = if (total == UNSET) UNSET else (total - position).coerceAtLeast(0L)
    return when {
        requestLength == UNSET -> available
        available == UNSET -> requestLength
        else -> minOf(requestLength, available)
    }
}

/**
 * Serves one logical read as a run of bounded HTTP range requests.
 *
 * googlevideo paces a long, open-ended response to roughly playback speed after the first
 * megabyte, while the same bytes requested as bounded ranges arrive at line rate (the app's own
 * downloader, [com.auralis.app.data.download.ChunkedDownloader], exists for the same reason).
 * Ranges are cheap here: every request reuses the pooled HTTP/2 connection.
 *
 * Safe fallbacks: when the server ignores `Range` (no `Content-Range` on the first response) the
 * source re-opens the original unbounded request once and behaves like a plain pass-through, and a
 * server that keeps answering with empty ranges ends the read after [MAX_EMPTY_CHUNKS] tries
 * instead of spinning.
 *
 * Must sit BELOW the URL resolver: it relies on the resolved https URL (and its `clen`).
 */
class RangedDataSource(
    private val upstream: DataSource,
    private val chunkBytes: Long = DEFAULT_CHUNK_BYTES,
) : DataSource {
    private var request: DataSpec? = null
    private var nextPosition = 0L
    private var remaining = UNSET
    private var total = UNSET
    private var chunkRemaining = 0L
    private var chunkDelivered = 0L
    private var chunkOpen = false
    private var passthrough = false
    private var finished = false
    private var emptyChunks = 0

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    @Throws(IOException::class)
    override fun open(dataSpec: DataSpec): Long {
        reset()
        request = dataSpec
        nextPosition = dataSpec.position
        remaining = dataSpec.length
        total = parseClen(dataSpec.uri.toString()) ?: UNSET
        try {
            openChunk()
        } catch (error: IOException) {
            closeQuietly()
            throw error
        }
        val contentRange = headerValue(upstream.responseHeaders, "Content-Range")
        if (contentRange == null) {
            // The server ignored Range (HTTP 200). Chunking would re-download from byte 0 every
            // time, so go back to one plain request for the rest of this open.
            closeChunk()
            passthrough = true
            return try {
                upstream.open(dataSpec).also { chunkOpen = true }
            } catch (error: IOException) {
                closeQuietly()
                throw error
            }
        }
        parseContentRangeTotal(contentRange)?.let { total = it }
        remaining = openedLength(nextPosition, total, remaining)
        return remaining
    }

    @Throws(IOException::class)
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (passthrough) return upstream.read(buffer, offset, length)
        while (true) {
            if (finished || remaining == 0L) return C.RESULT_END_OF_INPUT
            if (!chunkOpen || chunkRemaining == 0L) {
                if (total != UNSET && nextPosition >= total) {
                    finished = true
                    return C.RESULT_END_OF_INPUT
                }
                closeChunk()
                try {
                    openChunk()
                } catch (error: HttpDataSource.InvalidResponseCodeException) {
                    // 416 past the end of the resource: that is simply the end of the stream.
                    if (error.responseCode == 416 && nextPosition > (request?.position ?: 0L)) {
                        finished = true
                        return C.RESULT_END_OF_INPUT
                    }
                    throw error
                }
            }
            val count = upstream.read(buffer, offset, minOf(length.toLong(), chunkRemaining).toInt())
            if (count == C.RESULT_END_OF_INPUT) {
                // A short chunk: the resource ended, or the server stopped early. Re-open at the
                // current position; an empty answer repeated a few times means the real end.
                val delivered = chunkDelivered
                closeChunk()
                if (delivered == 0L) {
                    if (++emptyChunks >= MAX_EMPTY_CHUNKS) {
                        finished = true
                        return C.RESULT_END_OF_INPUT
                    }
                } else {
                    emptyChunks = 0
                }
                continue
            }
            nextPosition += count
            chunkRemaining -= count
            chunkDelivered += count
            if (remaining != UNSET) remaining -= count
            emptyChunks = 0
            return count
        }
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    @Throws(IOException::class)
    override fun close() {
        try {
            closeChunk()
        } finally {
            reset()
        }
    }

    private fun openChunk() {
        val spec = request ?: throw IOException("RangedDataSource is not open")
        val wanted = nextChunkLength(chunkBytes, remaining)
        upstream.open(spec.buildUpon().setPosition(nextPosition).setLength(wanted).build())
        chunkOpen = true
        chunkRemaining = wanted
        chunkDelivered = 0L
    }

    private fun closeChunk() {
        if (!chunkOpen) return
        chunkOpen = false
        chunkRemaining = 0L
        upstream.close()
    }

    private fun closeQuietly() {
        try {
            closeChunk()
        } catch (ignored: IOException) {
        }
        reset()
    }

    private fun reset() {
        request = null
        nextPosition = 0L
        remaining = UNSET
        total = UNSET
        chunkRemaining = 0L
        chunkDelivered = 0L
        chunkOpen = false
        passthrough = false
        finished = false
        emptyChunks = 0
    }

    private fun headerValue(headers: Map<String, List<String>>, name: String): String? =
        headers.entries.firstOrNull { it.key?.equals(name, ignoreCase = true) == true }?.value?.firstOrNull()

    class Factory(
        private val upstream: DataSource.Factory,
        private val chunkBytes: Long = DEFAULT_CHUNK_BYTES,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = RangedDataSource(upstream.createDataSource(), chunkBytes)
    }

    companion object {
        const val DEFAULT_CHUNK_BYTES = 1L shl 20
    }
}
