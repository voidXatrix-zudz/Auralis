package com.auralis.app.data.provider.jiosaavn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JioSaavnMatchTest {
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
}
