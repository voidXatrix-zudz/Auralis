package com.auralis.app.data.provider.jiosaavn

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JioSaavnVersionMatchTest {
    private fun candidate(title: String, durationSeconds: Int = 200) = JioSaavnTrack(
        id = "1",
        title = title,
        album = "Album",
        artists = "Arijit Singh",
        durationSeconds = durationSeconds,
        imageUrl = null,
        encryptedMediaUrl = "encrypted",
        has320Kbps = true,
    )

    private val provider = JioSaavnProvider(OkHttpClient())

    @Test
    fun `version tags separate a remix from the original`() {
        assertEquals(emptySet<String>(), versionTags("Kesariya"))
        assertEquals(setOf("remix"), versionTags("Kesariya (Remix)"))
        assertEquals(setOf("slowed", "reverb"), versionTags("Kesariya [Slowed + Reverb]"))
        assertEquals(setOf("lofi"), versionTags("Kesariya - Lo-Fi"))
    }

    @Test
    fun `remastered and from-movie suffixes are not a different version`() {
        assertEquals(emptySet<String>(), versionTags("Tum Hi Ho - Remastered 2011"))
        assertEquals(emptySet<String>(), versionTags("Kesariya (From \"Brahmastra\")"))
    }

    @Test
    fun `a remix does not match the original even without a duration`() {
        assertFalse(provider.strictlyMatches("Kesariya (Remix)", "Arijit Singh", 0, candidate("Kesariya")))
        assertFalse(provider.strictlyMatches("Kesariya", "Arijit Singh", null, candidate("Kesariya (Live)")))
        assertTrue(provider.strictlyMatches("Kesariya", "Arijit Singh", null, candidate("Kesariya")))
        assertTrue(provider.strictlyMatches("Kesariya (Remix)", "Arijit Singh", null, candidate("Kesariya (Remix)")))
    }

    @Test
    fun `topic channel suffix does not hide an artist match`() {
        assertTrue(artistsOverlap("Arijit Singh - Topic", "Arijit Singh"))
        assertTrue(artistsOverlap("ArijitSinghVEVO", "Arijit Singh"))
        assertFalse(artistsOverlap("Shreya Ghoshal - Topic", "Arijit Singh"))
    }
}
