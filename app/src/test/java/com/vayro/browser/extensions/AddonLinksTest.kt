package com.vayro.browser.extensions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AddonLinksTest {

    @Test fun storePageLinksBecomeLatestInstallLinks() {
        val expected = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi"
        assertEquals(expected, AddonLinks.toInstallUrl("https://addons.mozilla.org/en-US/firefox/addon/ublock-origin/"))
        assertEquals(expected, AddonLinks.toInstallUrl("https://addons.mozilla.org/en-US/android/addon/ublock-origin/?src=search"))
        assertEquals(expected, AddonLinks.toInstallUrl("  https://addons.mozilla.org/addon/ublock-origin  "))
        assertEquals(expected, AddonLinks.toInstallUrl("https://addons.mozilla.org/ar/firefox/addon/ublock-origin/"))
    }

    @Test fun directXpiLinksOverHttpsAreKept() {
        val url = "https://example.com/files/my-addon-1.0.xpi"
        assertEquals(url, AddonLinks.toInstallUrl(url))
        assertEquals("https://example.com/a.XPI?x=1", AddonLinks.toInstallUrl("https://example.com/a.XPI?x=1"))
    }

    @Test fun everythingElseIsRejected() {
        assertNull(AddonLinks.toInstallUrl("http://example.com/a.xpi")) // بلا تشفير
        assertNull(AddonLinks.toInstallUrl("https://example.com/page"))
        assertNull(AddonLinks.toInstallUrl("https://example.com/ext.crx")) // Chrome: غير متوافق
        assertNull(AddonLinks.toInstallUrl("ublock origin"))
        assertNull(AddonLinks.toInstallUrl(""))
    }
}
