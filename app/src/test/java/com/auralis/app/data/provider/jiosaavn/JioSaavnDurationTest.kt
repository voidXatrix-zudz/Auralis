package com.auralis.app.data.provider.jiosaavn

import org.junit.Assert.assertEquals
import org.junit.Test

class JioSaavnDurationTest {
    @Test
    fun `duration uses the first positive parsed value`() {
        assertEquals(262, pickDurationSeconds("262", null))
        assertEquals(262, pickDurationSeconds("", "262"))
        assertEquals(262, pickDurationSeconds("0", "262"))
        assertEquals(0, pickDurationSeconds(null, null))
        assertEquals(0, pickDurationSeconds("abc", "  "))
    }
}