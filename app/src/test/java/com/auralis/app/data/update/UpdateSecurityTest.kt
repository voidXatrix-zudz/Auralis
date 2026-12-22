package com.auralis.app.data.update

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateSecurityTest {
    @Test fun `only https GitHub hosts are trusted`() {
        assertNotNull(UpdateSecurity.trustedUrlOrNull("https://github.com/a/b/releases/download/v1/x.apk"))
        assertNotNull(UpdateSecurity.trustedUrlOrNull("https://release-assets.githubusercontent.com/x?sig=a%3D"))
        listOf(
            "http://github.com/x", "file:///sdcard/x.apk", "javascript:alert(1)", "intent://x",
            "https://github.com.evil.example/x", "https://evil.example/github.com",
            "https://github.com@evil.example/x", "https://evil.example\\@github.com/x",
            "https://github.com:8443/x", "", " https://github.com/x",
        ).forEach { assertNull(it, UpdateSecurity.trustedUrlOrNull(it)) }
    }

    @Test fun `size and hash must match`() {
        val file = File.createTempFile("apk", ".bin").apply { writeText("abc"); deleteOnExit() }
        val hash = UpdateSecurity.sha256Of("sha256:BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD")!!
        assertNull(UpdateSecurity.fileProblem(file, 3L, hash))
        assertNull(UpdateSecurity.fileProblem(file, 0L, null))
        assertNotNull(UpdateSecurity.fileProblem(file, 4L, null))
        assertNotNull(UpdateSecurity.fileProblem(file, 3L, "0".repeat(64)))
        assertNull(UpdateSecurity.sha256Of("null"))
        assertEquals(64, hash.length)
    }

    @Test fun `signer matching`() {
        assertTrue(UpdateSecurity.signersCompatible(setOf("a"), setOf("a"), emptySet()))
        assertTrue(UpdateSecurity.signersCompatible(setOf("a"), setOf("b"), setOf("a", "b")))
        assertFalse(UpdateSecurity.signersCompatible(setOf("a"), setOf("b"), setOf("b")))
        assertFalse(UpdateSecurity.signersCompatible(emptySet(), emptySet(), emptySet()))
    }
}
