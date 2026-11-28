package com.vayro.browser.family

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyLogicTest {

    @Test fun pinFormatIsFourToEightDigits() {
        assertTrue(Pin.isValidFormat("1234"))
        assertTrue(Pin.isValidFormat("12345678"))
        assertFalse(Pin.isValidFormat("123"))
        assertFalse(Pin.isValidFormat("123456789"))
        assertFalse(Pin.isValidFormat("12a4"))
        assertFalse(Pin.isValidFormat(""))
    }

    @Test fun pinHashVerifiesOnlyTheRightPin() {
        val salt = Pin.newSalt()
        val hash = Pin.hash("4321", salt)
        assertTrue(Pin.verify("4321", salt, hash))
        assertFalse(Pin.verify("4322", salt, hash))
        assertNotEquals("4321", hash) // لا يُخزَّن الرمز نفسه
        assertNotEquals(Pin.hash("4321", Pin.newSalt()), hash) // الملح يغيّر الناتج
    }

    @Test fun parserUnderstandsCommonListFormats() {
        val text = """
            # قائمة تجريبية
            ! تعليق
            example.com
            0.0.0.0 ads.test.org
            127.0.0.1 localhost
            ||tracker.net^
            https://www.Bad-Site.com/page
            0.0.0.0 0.0.0.0
            example.com
            bad host here
        """.trimIndent()
        assertEquals(listOf("example.com", "ads.test.org", "tracker.net", "bad-site.com"), BlocklistParser.parse(text))
    }

    @Test fun hostMatchWalksParentDomainsButNotTheTld() {
        val set = setOf("example.com", "com")
        assertTrue(HostMatch.inSet("example.com", set))
        assertTrue(HostMatch.inSet("a.b.example.com", set))
        assertFalse(HostMatch.inSet("notexample.com", set))
        assertFalse(HostMatch.inSet("other.com", set)) // "com" وحده لا يُطابَق
        assertFalse(HostMatch.inSet(null, set))
        assertFalse(HostMatch.inSet("example.com", emptySet()))
    }
}
