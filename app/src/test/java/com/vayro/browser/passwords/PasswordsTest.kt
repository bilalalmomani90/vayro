package com.vayro.browser.passwords

import javax.crypto.KeyGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AesGcmBoxTest {

    private fun newKey() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test fun roundTripReturnsTheSameText() {
        val box = AesGcmBox(newKey())
        assertEquals("p@ss wörd ١٢٣", box.open(box.seal("p@ss wörd ١٢٣")))
    }

    @Test fun cipherTextDoesNotContainThePlainText() {
        val sealed = AesGcmBox(newKey()).seal("secret-password")
        assertFalse(String(sealed, Charsets.ISO_8859_1).contains("secret-password"))
    }

    @Test fun eachEncryptionUsesAFreshIv() {
        val box = AesGcmBox(newKey())
        assertFalse(box.seal("same").contentEquals(box.seal("same")))
    }

    @Test fun tamperedDataIsRejected() {
        val box = AesGcmBox(newKey())
        val sealed = box.seal("secret")
        sealed[sealed.size - 1] = (sealed[sealed.size - 1].toInt() xor 1).toByte()
        assertNull(box.open(sealed))
    }

    @Test fun wrongKeyIsRejected() {
        val sealed = AesGcmBox(newKey()).seal("secret")
        assertNull(AesGcmBox(newKey()).open(sealed))
    }

    @Test fun garbageIsRejectedWithoutCrashing() {
        val box = AesGcmBox(newKey())
        assertNull(box.open(ByteArray(0)))
        assertNull(box.open(byteArrayOf(12, 1, 2, 3)))
        assertNull(box.open(ByteArray(40) { 7 }))
        assertNotEquals("x", box.open(byteArrayOf(0)))
    }
}

class LoginMatchTest {

    @Test fun hostIsExtractedFromOrigins() {
        assertEquals("example.com", LoginMatch.host("https://example.com"))
        assertEquals("accounts.example.com", LoginMatch.host("https://Accounts.Example.com:8443/login"))
    }

    @Test fun exactAndSubdomainMatchesAreAccepted() {
        assertTrue(LoginMatch.matchesDomain("https://example.com", "example.com"))
        assertTrue(LoginMatch.matchesDomain("https://www.example.com", "example.com"))
        assertTrue(LoginMatch.matchesDomain("https://example.com", "login.example.com")) // الصفحة نطاق فرعي من الحساب
        assertTrue(LoginMatch.matchesDomain("https://login.example.com", "example.com"))
    }

    @Test fun lookalikesAndSharedSuffixesAreRejected() {
        assertFalse(LoginMatch.matchesDomain("https://notexample.com", "example.com"))
        assertFalse(LoginMatch.matchesDomain("https://example.org", "example.com"))
        assertFalse(LoginMatch.matchesDomain("https://a.co.uk", "b.co.uk")) // لا نخلط مواقع تتشارك لاحقة
        assertFalse(LoginMatch.matchesDomain("", "example.com"))
        assertFalse(LoginMatch.matchesDomain("https://example.com", ""))
    }
}
