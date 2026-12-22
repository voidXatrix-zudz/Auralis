package com.auralis.app.data.youtube

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JsFetchPolicyTest {
    @Test fun `YouTube and Google API hosts are allowed`() {
        listOf("www.youtube.com", "music.youtube.com", "youtubei.googleapis.com", "r1---sn.googlevideo.com")
            .forEach { assertTrue(it, JsFetchPolicy.isAllowedUrl(true, it, 443)) }
    }

    @Test fun `everything else is refused`() {
        listOf("127.0.0.1", "192.168.1.1", "localhost", "evil.example", "youtube.com.evil.example", "notyoutube.com")
            .forEach { assertFalse(it, JsFetchPolicy.isAllowedUrl(true, it, 443)) }
        assertFalse(JsFetchPolicy.isAllowedUrl(false, "www.youtube.com", 80))
        assertFalse(JsFetchPolicy.isAllowedUrl(true, "www.youtube.com", 8443))
        assertFalse(JsFetchPolicy.isAllowedMethod("DELETE"))
    }
}
