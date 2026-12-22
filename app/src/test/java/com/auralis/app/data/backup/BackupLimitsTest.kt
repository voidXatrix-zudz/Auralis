package com.auralis.app.data.backup

import java.io.InputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupLimitsTest {
    @Test fun `an endless stream is abandoned just past the limit`() {
        var served = 0L
        val endless = object : InputStream() {
            override fun read() = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                served += len
                return len
            }
        }
        val failure = runCatching { endless.readBytesCapped(1_000_000) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(served < 1_200_000)
    }

    @Test fun `a stream at the limit is read whole`() {
        assertEquals(100, ByteArray(100).inputStream().readBytesCapped(100).size)
    }

    @Test fun `non-finite numbers fall back and others are clamped`() {
        assertEquals(1f, finiteFloat(Double.NaN, 1f, 0.5f, 2f), 0f)
        assertEquals(1f, finiteFloat(Double.POSITIVE_INFINITY, 1f, 0.5f, 2f), 0f)
        assertEquals(0.5f, finiteFloat(-5.0, 1f, 0.5f, 2f), 0f)
        assertEquals(1f, finiteFloat(999.0, 1f, 0f, 1f), 0f)
    }
}
