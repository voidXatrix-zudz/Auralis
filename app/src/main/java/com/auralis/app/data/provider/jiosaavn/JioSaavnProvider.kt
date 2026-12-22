package com.auralis.app.data.provider.jiosaavn

import androidx.core.text.HtmlCompat
import com.auralis.app.data.provider.MusicProvider
import com.auralis.app.logging.AppLog
import com.auralis.app.domain.model.Track
import com.auralis.app.domain.model.StreamQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class JioSaavnTrack(
    val id: String,
    val title: String,
    val album: String,
    val artists: String,
    val durationSeconds: Int,
    val imageUrl: String?,
    val encryptedMediaUrl: String,
    val has320Kbps: Boolean?,
    val year: Int? = null,
    val hasLyrics: Boolean = false,
    val artistImageUrl: String? = null,
)

data class JioSaavnResolvedStream(val url: String, val bitrateKbps: Int)

internal fun jioSaavnMaxKbps(quality: StreamQuality): Int = when {
    quality == StreamQuality.BEST -> 320
    quality.approxKbps >= 160 -> 160
    else -> 96
}

internal fun nextLowerJioKbps(served: Int): Int? = when {
    served > 160 -> 160
    served > 96 -> 96
    else -> null
}

internal fun pickDurationSeconds(topLevel: String?, nested: String?): Int =
    listOf(topLevel, nested)
        .firstNotNullOfOrNull { it?.trim()?.toIntOrNull()?.takeIf { seconds -> seconds > 0 } } ?: 0

private val BRACKETED_PATTERN = Regex("\\([^)]*\\)|\\[[^]]*]")
private val FROM_REMASTER_PATTERN = Regex("\\s[-–—]\\s*(from|remaster(ed)?)\\b.*$")
private val BOILERPLATE_PATTERN = Regex("\\b(official video|lyrics|audio)\\b")
private val FEATURING_PATTERN = Regex("\\b(feat\\.?|ft\\.?).*$")
private val NON_WORD_PATTERN = Regex("[^\\p{L}\\p{N}]+")
private val WHITESPACE_PATTERN = Regex("\\s+")
private val ARTIST_SEPARATOR_PATTERN = Regex("[,/&•;]+|\\s+and\\s+", RegexOption.IGNORE_CASE)
private val TOPIC_SUFFIX_PATTERN = Regex("\\s[-–—]\\s*topic\\s*$", RegexOption.IGNORE_CASE)

internal fun normalizeForMatch(value: String): String = value.lowercase()
    .replace(BRACKETED_PATTERN, " ")
    .replace(FROM_REMASTER_PATTERN, " ")
    .replace(BOILERPLATE_PATTERN, " ")
    .replace(FEATURING_PATTERN, " ")
    .replace(NON_WORD_PATTERN, " ")
    .trim().replace(WHITESPACE_PATTERN, " ")

/**
 * Words that mark a different recording of the same song. [normalizeForMatch] drops bracketed text,
 * so "Song (Remix)" and "Song" look identical there; two titles may only be treated as the same
 * song when their tag sets are equal.
 */
private val VERSION_TAG_PATTERNS: List<Pair<String, Regex>> = listOf(
    "remix" to Regex("\\b(remix(ed)?|rmx|bootleg|flip)\\b"),
    "live" to Regex("\\blive\\b"),
    "acoustic" to Regex("\\b(acoustic|unplugged|stripped)\\b"),
    "instrumental" to Regex("\\b(instrumental|karaoke)\\b"),
    "slowed" to Regex("\\bslowed\\b"),
    "reverb" to Regex("\\breverb\\b"),
    "sped" to Regex("\\b(sped up|speed up|nightcore)\\b"),
    "lofi" to Regex("\\blo-?fi\\b"),
    "cover" to Regex("\\bcover\\b"),
    "reprise" to Regex("\\breprise\\b"),
    "mashup" to Regex("\\bmash-?up\\b"),
    "8d" to Regex("\\b8d\\b"),
    "bass" to Regex("\\bbass boosted\\b"),
    "extended" to Regex("\\bextended\\b"),
    "radio" to Regex("\\bradio edit\\b"),
    "demo" to Regex("\\bdemo\\b"),
)

internal fun versionTags(title: String): Set<String> {
    val lower = title.lowercase()
    return VERSION_TAG_PATTERNS.mapNotNullTo(sortedSetOf<String>()) { (tag, pattern) ->
        tag.takeIf { pattern.containsMatchIn(lower) }
    }
}

internal fun splitArtists(value: String): List<String> =
    value.replace(TOPIC_SUFFIX_PATTERN, "")
        .split(ARTIST_SEPARATOR_PATTERN)
        .map { normalizeForMatch(it).replace(" ", "").removeSuffix("vevo") }
        .filter(String::isNotBlank)

internal fun artistsOverlap(requested: String, candidate: String): Boolean {
    val right = splitArtists(candidate).toSet()
    return splitArtists(requested).any { it in right }
}

internal fun isKnownJioSaavnArtist(artist: String): Boolean =
    artist.isNotBlank() && normalizeForMatch(artist) != "unknown artist"

/** Accepts only HTTPS URLs on JioSaavn-owned hosts, including redirected/resolved media. */
internal fun jioSaavnHttpsUrlOrNull(raw: String): HttpUrl? {
    val normalized = raw.trim().replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
    val url = normalized.toHttpUrlOrNull() ?: return null
    if (!url.isHttps) return null
    if (url.username.isNotEmpty() || url.password.isNotEmpty()) return null
    if (!isJioSaavnHost(url.host)) return null
    return url
}

internal fun isJioSaavnHost(host: String): Boolean {
    val normalized = host.trim().trimEnd('.').lowercase()
    if (normalized.isEmpty()) return false
    return normalized == "jiosaavn.com" || normalized.endsWith(".jiosaavn.com") ||
        normalized == "saavncdn.com" || normalized.endsWith(".saavncdn.com")
}

internal fun jioSaavnSearchQueries(title: String, artist: String): List<String> {
    val cleanTitle = title.trim()
    if (cleanTitle.isEmpty()) return emptyList()
    val cleanArtist = artist.trim().takeIf(::isKnownJioSaavnArtist)
    val primary = if (cleanArtist != null) "$cleanTitle $cleanArtist" else cleanTitle
    val normalized = normalizeForMatch(cleanTitle)
    val fallback = when {
        normalized.isNotBlank() && !normalized.equals(cleanTitle, ignoreCase = true) -> normalized
        cleanArtist != null -> cleanTitle
        else -> null
    }
    return buildList {
        add(primary)
        if (fallback != null && !fallback.equals(primary, ignoreCase = true)) add(fallback)
    }
}

fun JioSaavnTrack.toTrack(): Track = Track(
    id = "$JIOSAAVN_TRACK_PREFIX$id",
    sourceId = JIOSAAVN_SOURCE_ID,
    uri = android.net.Uri.parse("$JIOSAAVN_PLAYBACK_SCHEME://$id").buildUpon()
        .appendQueryParameter("title", title)
        .appendQueryParameter("artist", artists)
        .appendQueryParameter("duration", durationSeconds.toString())
        .build().toString(),
    relativePath = "",
    displayName = title,
    sizeBytes = 0L,
    lastModified = 0L,
    ext = "mp4",
    mime = "audio/mp4",
    title = title,
    artist = artists,
    albumArtist = artists,
    album = album,
    genres = emptyList(),
    trackNumber = null,
    discNumber = null,
    year = year,
    composer = null,
    durationMs = durationSeconds * 1000L,
    codec = null,
    container = "mp4",
    sampleRateHz = null,
    bitDepth = null,
    bitrateBps = null,
    channels = null,
    lossless = false,
    replayGainTrackDb = null,
    replayGainAlbumDb = null,
    artKey = null,
    artColor = null,
    addedAt = 0L,
    tagError = null,
    isRemote = true,
    artworkUrl = null,
    remoteId = id,
    remoteProvider = JIOSAAVN_SOURCE_ID,
    artistArtworkUrl = null,
)

const val JIOSAAVN_TRACK_PREFIX = "js:"
const val JIOSAAVN_SOURCE_ID = "jiosaavn"
const val JIOSAAVN_PLAYBACK_SCHEME = "auralis-js"

class JioSaavnProvider(client: OkHttpClient) : MusicProvider<JioSaavnTrack> {
    override val name: String = "JioSaavn"

    // Keep the shared pool/dispatcher from the app client for connection reuse, but force every
    // request (including redirects) onto HTTPS and onto JioSaavn-owned hosts.
    private val http: OkHttpClient = client.newBuilder()
        .addNetworkInterceptor { chain ->
            val request = chain.request()
            if (!request.url.isHttps || !isJioSaavnHost(request.url.host)) {
                throw IOException("Blocked non-JioSaavn request: ${request.url.host}")
            }
            chain.proceed(request)
        }
        .build()

    private val cachedUrls = ConcurrentHashMap<String, CachedUrl>()
    private val tracksById = ConcurrentHashMap<String, JioSaavnTrack>()
    private val qualityPattern = Regex("_\\d+(?=\\.mp4(?:$|\\?))")
    private val providerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val matchCache = ConcurrentHashMap<String, JioSaavnTrack>()
    private val noMatchUntil = ConcurrentHashMap<String, Long>()
    private val matchInFlight = ConcurrentHashMap<String, Deferred<JioSaavnTrack?>>()
    private val searchCache = ConcurrentHashMap<String, CachedSearch>()
    private val resolveInFlight = ConcurrentHashMap<String, Deferred<JioSaavnResolvedStream?>>()

    override suspend fun search(query: String, limit: Int): List<JioSaavnTrack> = searchOrNull(query, limit).orEmpty()

    private suspend fun searchOrNull(query: String, limit: Int): List<JioSaavnTrack>? = safeCall("search") {
        if (query.isBlank()) return@safeCall emptyList()
        val pageLimit = limit.coerceIn(1, 20)
        val cacheKey = "$pageLimit|${query.trim().lowercase()}"
        val now = System.currentTimeMillis()
        searchCache[cacheKey]?.takeIf { it.expiresAt > now }?.let { return@safeCall it.tracks }
        val url = apiUrl().newBuilder()
            .addQueryParameter("__call", "search.getResults")
            .addQueryParameter("q", query)
            .addQueryParameter("n", "$pageLimit")
            .addQueryParameter("p", "1")
            .build()
        // A failed request must not be cached as "no results"; it also must not poison the
        // negative-match cache, otherwise one offline search hides a track for ten minutes.
        val root = getJson(url) ?: return@safeCall null
        val results = root.optJSONArray("results")
        if (results == null) {
            AppLog.w(TAG, "JioSaavn search response missing results; keys=${root.keys().asSequence().joinToString()}")
            return@safeCall null
        }
        if (results.length() == 0) AppLog.w(TAG, "JioSaavn search returned no results")
        val tracks = buildList {
            for (index in 0 until results.length()) {
                val item = results.optJSONObject(index) ?: continue
                parseTrack(item)?.let { track -> tracksById[track.id] = track; add(track) }
            }
        }
        if (searchCache.size >= SEARCH_CACHE_LIMIT) searchCache.clear()
        searchCache[cacheKey] = CachedSearch(tracks, now + SEARCH_TTL_MS)
        tracks
    }

    suspend fun match(title: String, artist: String, durationSeconds: Int?): JioSaavnTrack? {
        val key = "${normalizeForMatch(title)}|${versionTags(title).joinToString("+")}|${normalizeForMatch(artist)}|${durationSeconds ?: 0}"
        matchCache[key]?.let { cached -> tracksById[cached.id] = cached; return cached }
        if ((noMatchUntil[key] ?: 0L) > System.currentTimeMillis()) return null
        val shared = matchInFlight.computeIfAbsent(key) {
            providerScope.async(start = CoroutineStart.LAZY) {
                try { findMatch(title, artist, durationSeconds, key) } finally { matchInFlight.remove(key) }
            }
        }
        shared.start()
        return shared.await()
    }

    private suspend fun findMatch(title: String, artist: String, durationSeconds: Int?, key: String): JioSaavnTrack? {
        val queries = jioSaavnSearchQueries(title, artist)
        var candidates = emptyList<JioSaavnTrack>()
        var searchFailed = false
        for (query in queries) {
            val result = searchOrNull(query, MATCH_RESULT_LIMIT)
            if (result == null) {
                searchFailed = true
                break
            }
            candidates = result
            val found = result.filter { matches(title, artist, durationSeconds, it) }
                .minByOrNull { candidate ->
                    if (durationSeconds != null && durationSeconds > 0 && candidate.durationSeconds > 0) {
                        kotlin.math.abs(durationSeconds - candidate.durationSeconds)
                    } else {
                        Int.MAX_VALUE
                    }
                }
            if (found != null) {
                if (matchCache.size >= MATCH_CACHE_LIMIT) matchCache.clear()
                matchCache[key] = found
                tracksById[found.id] = found
                return found
            }
        }
        AppLog.w(TAG, "JioSaavn no strict match (${candidates.size} candidates)" +
            (candidates.firstOrNull()?.let { "; top result: ${explainMismatch(title, artist, durationSeconds, it)}" } ?: ""))
        // Only remember a negative result when the search itself completed.
        if (!searchFailed) {
            if (noMatchUntil.size >= MATCH_CACHE_LIMIT) noMatchUntil.clear()
            noMatchUntil[key] = System.currentTimeMillis() + NO_MATCH_TTL_MS
        }
        return null
    }

    fun cachedTrack(id: String): JioSaavnTrack? = tracksById[id]

    @Volatile private var lastWarmUpAt = 0L

    fun warmUp() {
        val now = System.currentTimeMillis()
        if (now - lastWarmUpAt < WARM_UP_INTERVAL_MS) return
        lastWarmUpAt = now
        listOf(API_BASE_URL, CDN_WARM_URL).forEach { target ->
            providerScope.launch {
                runCatching {
                    val request = Request.Builder().url(target).header("User-Agent", USER_AGENT).head().build()
                    http.newCall(request).apply { timeout().timeout(2_000L, TimeUnit.MILLISECONDS) }.execute().close()
                }
            }
        }
    }

    fun strictlyMatches(title: String, artist: String, durationSeconds: Int?, candidate: JioSaavnTrack): Boolean =
        matches(title, artist, durationSeconds, candidate)

    suspend fun lyrics(track: JioSaavnTrack): String? = safeCall("lyrics") {
        if (!track.hasLyrics) return@safeCall null
        val url = apiUrl().newBuilder()
            .addQueryParameter("__call", "lyrics.getLyrics")
            .addQueryParameter("lyrics_id", track.id)
            .build()
        val root = getJson(url) ?: return@safeCall null
        html(root.optText("lyrics")).trim().takeIf(String::isNotBlank)
    }

    override suspend fun resolveStream(track: JioSaavnTrack): String? = resolveStreamInfo(track)?.url

    suspend fun resolveStreamInfo(track: JioSaavnTrack, maxKbps: Int = 320): JioSaavnResolvedStream? {
        val cacheKey = "${track.id}@$maxKbps"
        cachedUrls[cacheKey]?.takeIf { it.expiresAt > System.currentTimeMillis() }
            ?.let { return JioSaavnResolvedStream(it.url, it.bitrateKbps) }
        // Coalesce concurrent resolves (playback service, prefetch and cache filler all ask for the
        // same track): one probe/decrypt wins, the rest await its result.
        val shared = resolveInFlight.computeIfAbsent(cacheKey) {
            providerScope.async(start = CoroutineStart.LAZY) {
                try { resolveStreamInfoUncached(track, maxKbps, cacheKey) }
                finally { resolveInFlight.remove(cacheKey) }
            }
        }
        shared.start()
        return shared.await()
    }

    private suspend fun resolveStreamInfoUncached(
        track: JioSaavnTrack,
        maxKbps: Int,
        cacheKey: String,
    ): JioSaavnResolvedStream? = safeCall("resolve") {
        val now = System.currentTimeMillis()
        cachedUrls[cacheKey]?.takeIf { it.expiresAt > now }
            ?.let { return@safeCall JioSaavnResolvedStream(it.url, it.bitrateKbps) }
        val secure = jioSaavnHttpsUrlOrNull(decryptJioSaavnMediaUrl(track.encryptedMediaUrl).orEmpty())?.toString()
            ?: run {
                AppLog.w(TAG, "JioSaavn rejected unsafe media URL")
                return@safeCall null
            }
        if (!qualityPattern.containsMatchIn(secure)) {
            if (cachedUrls.size >= URL_CACHE_LIMIT) cachedUrls.clear()
            cachedUrls[cacheKey] = CachedUrl(secure, 96, now + CACHE_TTL_MS)
            return@safeCall JioSaavnResolvedStream(secure, 96)
        }
        val kbps = when {
            maxKbps >= 320 && track.has320Kbps == true -> 320
            maxKbps >= 320 && track.has320Kbps == null -> {
                val probeUrl = jioSaavnHttpsUrlOrNull(secure.replace(qualityPattern, "_320"))?.toString()
                if (probeUrl != null && withContext(Dispatchers.IO) { rangeProbe(probeUrl) }.isPlayable()) 320 else 160
            }
            maxKbps >= 160 -> 160
            else -> 96
        }
        AppLog.i(TAG, "JioSaavn quality: limit=$maxKbps flag320=${track.has320Kbps} -> $kbps")
        val url = jioSaavnHttpsUrlOrNull(secure.replace(qualityPattern, "_$kbps"))?.toString() ?: run {
            AppLog.w(TAG, "JioSaavn rejected unsafe resolved media URL")
            return@safeCall null
        }
        if (cachedUrls.size >= URL_CACHE_LIMIT) cachedUrls.clear()
        cachedUrls[cacheKey] = CachedUrl(url, kbps, now + CACHE_TTL_MS)
        JioSaavnResolvedStream(url, kbps)
    }

    private suspend fun getJson(url: HttpUrl): JSONObject? = withContext(Dispatchers.IO) {
        if (!url.isHttps || !isJioSaavnHost(url.host)) {
            AppLog.w(TAG, "JioSaavn blocked insecure API URL")
            return@withContext null
        }
        withTimeout(REQUEST_TIMEOUT_MS) {
            val request = Request.Builder().url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .header("Cookie", "L=english; gdpr_acceptance=true; DL=english")
                .get().build()
            http.newCall(request).apply { timeout().timeout(REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS) }.execute().use { response ->
                if (!response.isSuccessful) {
                    AppLog.w(TAG, "JioSaavn HTTP ${response.code}")
                    null
                } else {
                    val preview = response.peekBody(MAX_RESPONSE_BYTES + 1L)
                    if (preview.contentLength() > MAX_RESPONSE_BYTES) {
                        AppLog.w(TAG, "JioSaavn response too large")
                        null
                    } else {
                        val body = preview.string()
                        if (body.isBlank()) {
                            AppLog.w(TAG, "JioSaavn empty response")
                            null
                        } else runCatching { JSONObject(body) }.getOrElse {
                            AppLog.w(TAG, "JioSaavn invalid JSON")
                            null
                        }
                    }
                }
            }
        }
    }

    private fun parseTrack(item: JSONObject): JioSaavnTrack? {
        val details = item.optJSONObject("more_info")
        val encrypted = item.optText("encrypted_media_url").ifBlank {
            details?.optText("encrypted_media_url").orEmpty()
        }
        if (encrypted.isBlank()) {
            AppLog.w(TAG, "JioSaavn song missing media URL; keys=${item.keys().asSequence().joinToString()}")
            return null
        }
        val artists = item.optText("primary_artists").ifBlank {
            details?.optText("artistMap")?.let { raw -> runCatching { JSONObject(raw).optJSONArray("primary_artists")?.joinNames() }.getOrNull() }.orEmpty()
        }.ifBlank { item.optText("singers") }
        val flag = details?.optText("320kbps")?.toBooleanStrictOrNull()
            ?: item.optText("320kbps").toBooleanStrictOrNull()
        val hasLyrics = (details?.optText("has_lyrics") ?: item.optText("has_lyrics"))
            .let { it.equals("true", ignoreCase = true) || it == "1" }
        return JioSaavnTrack(
            id = item.optText("id").ifBlank { details?.optText("id").orEmpty() },
            title = html(item.optText("title")),
            album = html(item.optText("album")),
            artists = html(artists),
            durationSeconds = pickDurationSeconds(item.optText("duration"), details?.optText("duration")),
            imageUrl = null,
            encryptedMediaUrl = encrypted,
            has320Kbps = flag,
            year = (details?.optText("year")?.takeIf(String::isNotBlank) ?: item.optText("year")).toIntOrNull(),
            hasLyrics = hasLyrics,
            artistImageUrl = null,
        ).takeIf { it.id.isNotBlank() && it.title.isNotBlank() }
    }

    private fun matches(title: String, artist: String, duration: Int?, candidate: JioSaavnTrack): Boolean {
        val wanted = normalizeForMatch(title)
        if (wanted.isBlank() || wanted != normalizeForMatch(candidate.title)) return false
        if (versionTags(title) != versionTags(candidate.title)) return false
        // "Unknown artist" is what the Home card mapper writes when a card has no subtitle; it is
        // the absence of artist information, not an artist name, so it cannot rule a match out.
        val knownArtist = isKnownJioSaavnArtist(artist)
        if (knownArtist && !artistsOverlap(artist, candidate.artists)) return false
        val requested = duration?.takeIf { it > 0 }
        val actual = candidate.durationSeconds.takeIf { it > 0 }
        if (requested != null && actual != null) {
            return kotlin.math.abs(requested - actual) <= DURATION_TOLERANCE_SECONDS
        }
        // Home shelves are parsed from YouTube's two-row cards, which carry no duration at all
        // (durationMs = 0). An exact normalized title plus a matching artist is already a strong
        // identification, so play the JioSaavn copy instead of silently falling back to YouTube.
        // With no artist either, there is nothing left to verify; stay strict in that case.
        return knownArtist
    }

    private fun explainMismatch(title: String, artist: String, duration: Int?, c: JioSaavnTrack): String {
        val titleOk = normalizeForMatch(title) == normalizeForMatch(c.title)
        val artistOk = artistsOverlap(artist, c.artists)
        val delta = if (duration != null && c.durationSeconds > 0) kotlin.math.abs(duration - c.durationSeconds).toString() else "unknown"
        return "title=${if (titleOk) "ok" else "diff"} artist=${if (artistOk) "ok" else "diff"} durationDelta=$delta"
    }

    private fun Int.isPlayable(): Boolean = this == 200 || this == 206

    private fun rangeProbe(url: String): Int = try {
        val request = Request.Builder().url(url)
            .header("User-Agent", USER_AGENT)
            .header("Range", "bytes=0-1")
            .get().build()
        http.newCall(request).apply { timeout().timeout(QUALITY_PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS) }
            .execute().use { it.code }
    } catch (error: Exception) {
        AppLog.w(TAG, "JioSaavn quality probe failed: ${error.javaClass.simpleName}")
        -1
    }

    private fun JSONArray.joinNames(): String = (0 until length()).mapNotNull { index ->
        optJSONObject(index)?.optText("name")?.takeIf(String::isNotBlank) ?: optText(index)?.takeIf(String::isNotBlank)
    }.joinToString(", ")

    private fun JSONObject.optText(name: String): String = optString(name).takeUnless { it.equals("null", true) }.orEmpty()

    private fun JSONArray.optText(index: Int): String? = optString(index).takeUnless { it.equals("null", true) }

    private fun html(value: String): String = HtmlCompat.fromHtml(value, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()

    private fun apiUrl(): HttpUrl = API_BASE_URL.toHttpUrl().newBuilder()
        .addQueryParameter("_format", "json").addQueryParameter("_marker", "0")
        .addQueryParameter("api_version", "4").addQueryParameter("ctx", "web6dot0").build()

    private suspend fun <T> safeCall(label: String, block: suspend () -> T): T? = try {
        withTimeout(REQUEST_TIMEOUT_MS) { block() }
    } catch (error: TimeoutCancellationException) {
        currentCoroutineContext().ensureActive()
        AppLog.w(TAG, "JioSaavn $label timed out")
        null
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        AppLog.w(TAG, "JioSaavn $label failed: ${error.javaClass.simpleName}")
        null
    }

    private data class CachedUrl(val url: String, val bitrateKbps: Int, val expiresAt: Long)
    private data class CachedSearch(val tracks: List<JioSaavnTrack>, val expiresAt: Long)

    companion object {
        const val API_BASE_URL = "https://www.jiosaavn.com/api.php"
        private const val CDN_WARM_URL = "https://aac.saavncdn.com/"
        private const val WARM_UP_INTERVAL_MS = 60_000L
        private const val TAG = "JioSaavn"
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
        private const val REQUEST_TIMEOUT_MS = 4_000L
        private const val QUALITY_PROBE_TIMEOUT_MS = 1_200L
        private const val CACHE_TTL_MS = 30 * 60 * 1000L
        private const val SEARCH_TTL_MS = 5 * 60 * 1000L
        private const val MAX_RESPONSE_BYTES = 2L * 1024 * 1024
        private const val SEARCH_CACHE_LIMIT = 128
        private const val URL_CACHE_LIMIT = 256
        private const val DURATION_TOLERANCE_SECONDS = 5
        private const val MATCH_RESULT_LIMIT = 10
        private const val MATCH_CACHE_LIMIT = 300
        private const val NO_MATCH_TTL_MS = 10 * 60 * 1000L

        fun matchesYouTubeTrack(saavn: Track, youtube: Track): Boolean {
            val wanted = normalizeForMatch(saavn.title)
            if (wanted.isBlank() || wanted != normalizeForMatch(youtube.title)) return false
            if (versionTags(saavn.title) != versionTags(youtube.title)) return false
            if (!artistsOverlap(saavn.artist, youtube.artist)) return false
            return saavn.durationMs > 0L && youtube.durationMs > 0L &&
                kotlin.math.abs(saavn.durationMs - youtube.durationMs) <= DURATION_TOLERANCE_SECONDS * 1_000L
        }

    }
}
