package com.auralis.app.data.provider.jiosaavn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JioSaavnMatchTest {
    private fun candidate(
        title: String = "Kesariya",
        artists: String = "Arijit Singh",
        durationSeconds: Int = 268,
    ) = JioSaavnTrack(
        id = "1",
        title = title,
        album = "Brahmastra",
        artists = artists,
        durationSeconds = durationSeconds,
        imageUrl = null,
        encryptedMediaUrl = "encrypted",
        has320Kbps = true,
    )

    @Test
    fun `normalizes common title suffixes`() {
        assertEquals("apna bana le", normalizeForMatch("Apna Bana Le - From \"Bhediya\""))
        assertEquals("kesariya", normalizeForMatch("Kesariya (From \"Brahmastra\")"))
        assertEquals("tum hi ho", normalizeForMatch("Tum Hi Ho - Remastered 2011"))
    }

    @Test
    fun `matches artist names independent of punctuation and order`() {
        assertTrue(artistsOverlap("A. R. Rahman", "AR Rahman"))
        assertTrue(artistsOverlap("Arijit Singh • Pritam", "Pritam, Arijit Singh"))
        assertFalse(artistsOverlap("Arijit Singh", "Shreya Ghoshal"))
    }

    @Test
    fun `matches when the source card has no duration`() {
        // Home two-row cards carry durationMs = 0; title + artist must still identify the song.
        val provider = JioSaavnProvider(okhttp3.OkHttpClient())
        assertTrue(provider.strictlyMatches("Kesariya", "Arijit Singh", 0, candidate()))
        assertTrue(provider.strictlyMatches("Kesariya", "Arijit Singh", null, candidate()))
        assertTrue(provider.strictlyMatches("Kesariya", "Arijit Singh • Pritam", 0, candidate()))
    }

    @Test
    fun `still rejects a different artist`() {
        val provider = JioSaavnProvider(okhttp3.OkHttpClient())
        assertFalse(provider.strictlyMatches("Kesariya", "Shreya Ghoshal", 0, candidate()))
        assertFalse(provider.strictlyMatches("Kesariya", "Shreya Ghoshal", 268, candidate()))
    }

    @Test
    fun `does not match on title alone when neither artist nor duration is known`() {
        val provider = JioSaavnProvider(okhttp3.OkHttpClient())
        assertFalse(provider.strictlyMatches("Kesariya", "Unknown artist", 0, candidate()))
        assertFalse(provider.strictlyMatches("Kesariya", "", null, candidate()))
    }

    @Test
    fun `uses duration when both sides provide one`() {
        val provider = JioSaavnProvider(okhttp3.OkHttpClient())
        assertTrue(provider.strictlyMatches("Kesariya", "Arijit Singh", 265, candidate()))
        assertFalse(provider.strictlyMatches("Kesariya", "Arijit Singh", 300, candidate()))
    }
}

