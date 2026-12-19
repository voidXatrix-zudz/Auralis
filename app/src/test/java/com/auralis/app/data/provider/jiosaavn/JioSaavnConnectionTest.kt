package com.auralis.app.data.provider.jiosaavn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JioSaavnConnectionTest {
    @Test
    fun `accepts only HTTPS JioSaavn hosts`() {
        assertTrue(isJioSaavnHost("www.jiosaavn.com"))
        assertTrue(isJioSaavnHost("aac.saavncdn.com"))
        assertTrue(isJioSaavnHost("JioSaavn.com"))
        assertFalse(isJioSaavnHost("evil-jiosaavn.com"))
        assertFalse(isJioSaavnHost("jiosaavn.com.evil.com"))
        assertFalse(isJioSaavnHost("saavncdn.com.attacker.net"))
        assertFalse(isJioSaavnHost(""))
    }

    @Test
    fun `upgrades HTTP media URLs and rejects foreign or credentialed URLs`() {
        val upgraded = jioSaavnHttpsUrlOrNull("http://aac.saavncdn.com/song_96.mp4")
        assertEquals("https://aac.saavncdn.com/song_96.mp4", upgraded?.toString())
        assertNull(jioSaavnHttpsUrlOrNull("http://evil.com/song.mp4"))
        assertNull(jioSaavnHttpsUrlOrNull("https://user:pass@aac.saavncdn.com/song.mp4"))
        assertNull(jioSaavnHttpsUrlOrNull("ftp://aac.saavncdn.com/song.mp4"))
        assertNull(jioSaavnHttpsUrlOrNull("not a url"))
    }

    @Test
    fun `search falls back from title plus artist to clean title`() {
        assertEquals(
            listOf("Kesariya Arijit Singh", "Kesariya"),
            jioSaavnSearchQueries("Kesariya", "Arijit Singh"),
        )
        assertEquals(
            listOf("Kesariya"),
            jioSaavnSearchQueries("Kesariya", "Unknown artist"),
        )
        assertEquals(
            listOf("Kesariya (From \"Brahmastra\")", "kesariya"),
            jioSaavnSearchQueries("Kesariya (From \"Brahmastra\")", "Unknown artist"),
        )
    }
}
