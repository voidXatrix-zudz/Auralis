package com.auralis.app.playback

/**
 * Every tunable of the fast-playback layer in one place, so a regression can be bisected by
 * flipping one constant instead of hunting through three files.
 */
internal object PlaybackTuning {
    /** Serve streamed audio as bounded range requests ([RangedDataSource]) instead of one long read. */
    const val RANGED_PLAYBACK = true

    /** Range size for live playback reads. */
    const val RANGE_CHUNK_BYTES = 1L shl 20

    /** Range size for the background read-ahead fetch. */
    const val FILL_CHUNK_BYTES = 2L shl 20

    /** Disk budget of the audio cache (least recently used entries go first). */
    const val CACHE_MAX_BYTES = 512L * 1024 * 1024

    /** Read-ahead is skipped when the device has less free space than this. */
    const val CACHE_MIN_FREE_BYTES = 256L * 1024 * 1024

    /** Wait this long after a queue change so the current song's own buffering wins the bandwidth. */
    const val READ_AHEAD_DELAY_MS = 8_000L

    /** How many upcoming songs get their bytes fetched. */
    const val READ_AHEAD_DEPTH = 1

    /** Read-ahead of whole songs on metered connections (cellular / metered Wi-Fi). */
    const val READ_AHEAD_ON_METERED = false

    /** OkHttp's stock limit is 5 in-flight requests per host; a stream, a read-ahead and a resolve add up. */
    const val HTTP_MAX_REQUESTS_PER_HOST = 16
    const val HTTP_POOL_IDLE_CONNECTIONS = 16
}
