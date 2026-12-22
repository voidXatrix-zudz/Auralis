package com.auralis.app.data.update

import java.io.File
import java.net.URL
import java.security.MessageDigest

/** Pure checks for everything the updater receives from the network. */
internal object UpdateSecurity {
    private val TRUSTED_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )
    private val SHA256_DIGEST = Regex("^sha256:([0-9a-fA-F]{64})$")

    /** The parsed URL when [raw] is HTTPS on a GitHub host, otherwise null. */
    fun trustedUrlOrNull(raw: String?): URL? {
        if (raw.isNullOrBlank()) return null
        if (raw.any { it.isWhitespace() || it.isISOControl() || it == '\\' }) return null
        val url = runCatching { URL(raw) }.getOrNull() ?: return null
        if (!url.protocol.equals("https", ignoreCase = true)) return null
        if (url.userInfo != null) return null
        if (url.port != -1 && url.port != 443) return null
        if (url.host.lowercase() !in TRUSTED_HOSTS) return null
        return url
    }

    /** Hex digest from a GitHub asset "digest" field such as `sha256:ab12...`. */
    fun sha256Of(digestField: String?): String? =
        digestField?.let { SHA256_DIGEST.find(it)?.groupValues?.get(1)?.lowercase() }

    /** Null when [file] matches the published size and hash (each skipped when unknown). */
    fun fileProblem(file: File, expectedSize: Long, expectedSha256: String?): String? {
        if (!file.isFile || file.length() == 0L) return "The downloaded file is empty"
        if (expectedSize > 0L && file.length() != expectedSize) return "The downloaded size does not match the release"
        if (expectedSha256 != null) {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(expectedSha256, ignoreCase = true)) return "The downloaded hash does not match the release"
        }
        return null
    }

    /**
     * True when an APK signed by [archiveCurrent] (rotation history [archiveHistory]) may replace an
     * app signed by [installed].
     */
    fun signersCompatible(installed: Set<String>, archiveCurrent: Set<String>, archiveHistory: Set<String>): Boolean {
        if (installed.isEmpty() || archiveCurrent.isEmpty()) return false
        if (installed == archiveCurrent) return true
        return installed.size == 1 && archiveCurrent.size == 1 && installed.first() in archiveHistory
    }
}
