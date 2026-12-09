package com.auralis.app.data.provider.jiosaavn

import com.auralis.app.domain.model.StreamQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JioSaavnQualityTest {
    @Test
    fun `maps streaming quality to saavn bitrate limit`() {
        assertEquals(320, jioSaavnMaxKbps(StreamQuality.BEST))
        assertEquals(160, jioSaavnMaxKbps(StreamQuality.HIGH))
        assertEquals(96, jioSaavnMaxKbps(StreamQuality.NORMAL))
        assertEquals(96, jioSaavnMaxKbps(StreamQuality.LOW))
    }

    @Test
    fun `steps down one quality level per retry`() {
        assertEquals(160, nextLowerJioKbps(320))
        assertEquals(96, nextLowerJioKbps(160))
        assertNull(nextLowerJioKbps(96))
        assertNull(nextLowerJioKbps(0))
    }
}
