package com.vayro.browser.passwords

import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * تشفير نصوص بخوارزمية AES-GCM (تشفير موثَّق: أي تلاعب بالبيانات المشفرة يُكشف).
 * الناتج: طول IV في بايت واحد، ثم IV، ثم النص المشفر. الـIV يُولَّد عشوائياً في كل مرة.
 */
class AesGcmBox(private val key: SecretKey) {

    fun seal(plain: String): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key) // مفاتيح Keystore تفرض IV عشوائياً من النظام
        val iv = cipher.iv
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return byteArrayOf(iv.size.toByte()) + iv + data
    }

    /** يفك التشفير؛ يعيد null إن كانت البيانات تالفة أو معدَّلة أو بمفتاح آخر. */
    fun open(blob: ByteArray): String? {
        try {
            if (blob.isEmpty()) return null
            val ivLength = blob[0].toInt() and 0xFF
            if (blob.size < 1 + ivLength + TAG_BYTES) return null
            val iv = blob.copyOfRange(1, 1 + ivLength)
            val data = blob.copyOfRange(1 + ivLength, blob.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            return String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            return null
        } catch (e: RuntimeException) {
            return null
        }
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val TAG_BYTES = 16
    }
}
