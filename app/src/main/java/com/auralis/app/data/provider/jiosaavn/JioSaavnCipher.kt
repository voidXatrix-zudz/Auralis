package com.auralis.app.data.provider.jiosaavn

import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * DES/ECB with this fixed key is JioSaavn's own media URL obfuscation, required for compatibility.
 * It protects no AURALIS or user data. The result is untrusted: always pass it through
 * [jioSaavnHttpsUrlOrNull] before use. Returns null for malformed input.
 */
internal fun decryptJioSaavnMediaUrl(encrypted: String): String? = runCatching {
    val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec("38346591".toByteArray(Charsets.US_ASCII), "DES"))
    String(cipher.doFinal(Base64.decode(encrypted, Base64.DEFAULT)), Charsets.UTF_8)
}.getOrNull()
