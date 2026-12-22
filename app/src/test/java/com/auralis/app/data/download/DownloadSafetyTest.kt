package com.auralis.app.data.download

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadSafetyTest {
    @Test fun `only plain ids are accepted`() {
        assertTrue(isSafeVideoId("dQw4w9WgXcQ"))
        listOf("", "../evil", "a/b", "foo\\bar", "a.b", "x".repeat(65)).forEach { assertFalse(it, isSafeVideoId(it)) }
    }

    @Test fun `containment rejects escapes`() {
        val dir = File("music")
        assertTrue(isDirectChild(File(dir, "a.mp3"), dir))
        assertFalse(isDirectChild(File(dir, "../a.mp3"), dir))
        assertFalse(isDirectChild(File(dir, "sub/a.mp3"), dir))
    }
}
