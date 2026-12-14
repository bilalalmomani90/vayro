package com.vayro.browser.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebAppLogicTest {

    @Test fun sameSiteLinksStayInsideTheApp() {
        assertTrue(WebAppLogic.stayInApp("https://app.example.com/home", "https://app.example.com/settings"))
        assertTrue(WebAppLogic.stayInApp("https://www.example.com", "https://login.example.com/auth"))
    }

    @Test fun otherSitesOpenInTheBrowser() {
        assertFalse(WebAppLogic.stayInApp("https://app.example.com", "https://other.org/x"))
        assertFalse(WebAppLogic.stayInApp("https://example.com", "https://notexample.com"))
        assertFalse(WebAppLogic.stayInApp("https://example.com", "not a url"))
    }
}
