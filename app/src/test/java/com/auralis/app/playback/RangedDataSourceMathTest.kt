package com.auralis.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RangedDataSourceMathTest {
    @Test
    fun `content range total is read from the last number`() {
        assertEquals(5_242_880L, parseContentRangeTotal("bytes 0-1048575/5242880"))
        assertEquals(10L, parseContentRangeTotal(" bytes 5-9/10 "))
    }

    @Test
    fun `content range with unknown total or garbage gives null`() {
        assertNull(parseContentRangeTotal("bytes 0-99/*"))
        assertNull(parseContentRangeTotal("bytes */1000"))
        assertNull(parseContentRangeTotal("nonsense"))
        assertNull(parseContentRangeTotal(null))
    }

    @Test
    fun `clen is read from a signed url`() {
        assertEquals(4_194_304L, parseClen("https://rr1.googlevideo.com/videoplayback?itag=251&clen=4194304&dur=240"))
        assertEquals(7L, parseClen("https://x/y?clen=7"))
        assertNull(parseClen("https://x/y?itag=251"))
        assertNull(parseClen(null))
    }

    @Test
    fun `chunk length is capped by what the caller still wants`() {
        assertEquals(1_048_576L, nextChunkLength(1_048_576L, -1L))
        assertEquals(1_048_576L, nextChunkLength(1_048_576L, 9_000_000L))
        assertEquals(300L, nextChunkLength(1_048_576L, 300L))
    }

    @Test
    fun `opened length combines request length and known total`() {
        // unbounded request, known total: everything from the position
        assertEquals(900L, openedLength(100L, 1_000L, -1L))
        // bounded request inside the resource
        assertEquals(200L, openedLength(100L, 1_000L, 200L))
        // bounded request running past the end is clipped
        assertEquals(900L, openedLength(100L, 1_000L, 5_000L))
        // unknown total keeps the request length, or stays unknown
        assertEquals(200L, openedLength(100L, -1L, 200L))
        assertEquals(-1L, openedLength(100L, -1L, -1L))
        // position at or past the end leaves nothing
        assertEquals(0L, openedLength(1_000L, 1_000L, -1L))
        assertEquals(0L, openedLength(2_000L, 1_000L, 10L))
    }
}
