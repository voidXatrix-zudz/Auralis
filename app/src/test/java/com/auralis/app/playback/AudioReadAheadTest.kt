package com.auralis.app.playback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AudioReadAheadTest {
    private fun track(id: String) = UpcomingTrack("yt:$id", id, "auralis-yt://$id")

    @Test
    fun `fetches only the lookahead and only after the delay`() = runTest {
        val filled = mutableListOf<String>()
        val ahead = AudioReadAhead(this, 8_000L, 1, { true }) { filled += it.videoId }
        ahead.onUpcoming(listOf(track("a"), track("b")))
        advanceTimeBy(7_999L); runCurrent()
        assertTrue(filled.isEmpty())
        advanceTimeBy(2L); runCurrent()
        assertEquals(listOf("a"), filled)
        ahead.cancel()
    }

    @Test
    fun `a different list restarts the delay and replaces the pending fetch`() = runTest {
        val filled = mutableListOf<String>()
        val ahead = AudioReadAhead(this, 8_000L, 1, { true }) { filled += it.videoId }
        ahead.onUpcoming(listOf(track("a")))
        advanceTimeBy(4_000L); runCurrent()
        ahead.onUpcoming(listOf(track("b")))
        advanceTimeBy(5_000L); runCurrent() // t = 9 s: "a" would have fired by now
        assertTrue(filled.isEmpty())
        advanceTimeBy(3_100L); runCurrent() // t = 12.1 s: "b" fires
        assertEquals(listOf("b"), filled)
        ahead.cancel()
    }

    @Test
    fun `the same list again does not restart anything`() = runTest {
        val filled = mutableListOf<String>()
        val ahead = AudioReadAhead(this, 8_000L, 1, { true }) { filled += it.videoId }
        ahead.onUpcoming(listOf(track("a")))
        advanceTimeBy(6_000L); runCurrent()
        ahead.onUpcoming(listOf(track("a")))
        advanceTimeBy(2_100L); runCurrent() // 8.1 s after the FIRST call
        assertEquals(listOf("a"), filled)
        ahead.cancel()
    }

    @Test
    fun `nothing is fetched when the policy says no`() = runTest {
        val filled = mutableListOf<String>()
        val ahead = AudioReadAhead(this, 1_000L, 1, { false }) { filled += it.videoId }
        ahead.onUpcoming(listOf(track("a")))
        advanceTimeBy(5_000L); runCurrent()
        assertTrue(filled.isEmpty())
        ahead.cancel()
    }

    @Test
    fun `an empty list cancels the pending fetch`() = runTest {
        val filled = mutableListOf<String>()
        val ahead = AudioReadAhead(this, 8_000L, 1, { true }) { filled += it.videoId }
        ahead.onUpcoming(listOf(track("a")))
        advanceTimeBy(1_000L); runCurrent()
        ahead.onUpcoming(emptyList())
        advanceTimeBy(20_000L); runCurrent()
        assertTrue(filled.isEmpty())
        ahead.cancel()
    }
}
