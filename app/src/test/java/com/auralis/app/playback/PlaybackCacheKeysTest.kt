package com.auralis.app.playback

import com.auralis.app.data.youtube.ResolvedStream
import com.auralis.app.data.youtube.ResolverKind
import com.auralis.app.domain.model.StreamQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackCacheKeysTest {
    @Test
    fun `key is song plus quality plus source order and never a url`() {
        assertEquals("yt:abc@HIGH#y", cacheKeyFor("abc", CacheMode(StreamQuality.HIGH, jioFirst = false)))
        assertEquals("yt:abc@HIGH#j", cacheKeyFor("abc", CacheMode(StreamQuality.HIGH, jioFirst = true)))
    }

    @Test
    fun `different modes never share a key`() {
        val keys = StreamQuality.entries.flatMap { quality ->
            listOf(true, false).map { cacheKeyFor("abc", CacheMode(quality, it)) }
        }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun `every key of a song starts with its prefix and no other song's does`() {
        val key = cacheKeyFor("abc", CacheMode(StreamQuality.BEST, false))
        assertTrue(key.startsWith(cacheKeyPrefix("abc")))
        // a longer id that merely starts with the same letters must not match
        assertTrue(!cacheKeyFor("abcd", CacheMode(StreamQuality.BEST, false)).startsWith(cacheKeyPrefix("abc")))
        assertNotEquals(cacheKeyPrefix("abc"), cacheKeyPrefix("abd"))
    }

    @Test
    fun `youtube meta survives a json round trip`() {
        val stream = ResolvedStream(
            url = "https://example.invalid/a",
            format = "WEBM",
            mimeType = "audio/webm",
            codec = "opus",
            extension = "webm",
            bitrate = 133_000,
            resolver = ResolverKind.INNERTUBE,
        )
        val restored = CachedStreamMeta.fromJson(CachedStreamMeta.of(stream).toJson())
        assertNotNull(restored)
        val back = restored!!.toResolvedStream()!!
        assertEquals("", back.url)
        assertEquals("WEBM", back.format)
        assertEquals("audio/webm", back.mimeType)
        assertEquals("opus", back.codec)
        assertEquals(133_000, back.bitrate)
        assertEquals(ResolverKind.INNERTUBE, back.resolver)
    }

    @Test
    fun `jio meta carries its bitrate and has no resolved stream`() {
        val restored = CachedStreamMeta.fromJson(CachedStreamMeta.jio(320).toJson())!!
        assertEquals(CachedStreamMeta.KIND_JIO, restored.kind)
        assertEquals(320, restored.kbps)
        assertNull(restored.toResolvedStream())
    }

    @Test
    fun `bad or missing json gives null instead of throwing`() {
        assertNull(CachedStreamMeta.fromJson(null))
        assertNull(CachedStreamMeta.fromJson("not json"))
    }
}
