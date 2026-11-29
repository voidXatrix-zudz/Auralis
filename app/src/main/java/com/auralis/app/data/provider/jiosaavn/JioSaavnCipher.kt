package com.auralis.app.data.provider.jiosaavn

import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

internal fun decryptJioSaavnMediaUrl(encrypted: String): String {
    val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec("38346591".toByteArray(Charsets.US_ASCII), "DES"))
    return String(cipher.doFinal(Base64.decode(encrypted, Base64.DEFAULT)), Charsets.UTF_8)
}
