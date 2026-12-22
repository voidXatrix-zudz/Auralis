package com.auralis.app.data.youtube

/** What the embedded JavaScript is allowed to request through `__nativeFetch`. */
internal object JsFetchPolicy {
    const val MAX_BODY_BYTES = 10L * 1024 * 1024

    private val DOMAINS = listOf("youtube.com", "googlevideo.com", "googleapis.com", "ytimg.com", "ggpht.com")
    private val METHODS = setOf("GET", "POST", "HEAD")

    fun isAllowedUrl(isHttps: Boolean, host: String, port: Int): Boolean {
        val name = host.lowercase()
        return isHttps && port == 443 && DOMAINS.any { name == it || name.endsWith(".$it") }
    }

    fun isAllowedMethod(method: String): Boolean = method in METHODS
}
