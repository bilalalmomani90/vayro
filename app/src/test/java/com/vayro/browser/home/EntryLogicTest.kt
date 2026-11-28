package com.vayro.browser.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntryLogicTest {

    @Test fun playStoreLinksOpenInTheStoreApp() {
        assertEquals("market://details?id=com.example.app", AppLinks.externalUri("https://play.google.com/store/apps/details?id=com.example.app"))
        assertEquals("market://details?id=a.b", AppLinks.externalUri("https://play.google.com/store/apps/details?hl=en&id=a.b&gl=US"))
    }

    @Test fun otherLinksAreNotConverted() {
        assertNull(AppLinks.externalUri("https://example.com/store/apps/details?id=a.b"))
        assertNull(AppLinks.externalUri("https://play.google.com/store/apps/details")) // بلا id
        assertNull(AppLinks.externalUri("https://play.google.com/store/apps/details?id=a b&x=1")) // معرّف غير صالح
        assertNull(AppLinks.externalUri("https://apps.microsoft.com/detail/xyz"))
        assertNull(AppLinks.externalUri("not a url"))
    }

    @Test fun orderingMovesWithinBounds() {
        val ids = listOf(1L, 2L, 3L)
        assertEquals(listOf(2L, 1L, 3L), Ordering.move(ids, 2L, -1))
        assertEquals(listOf(1L, 3L, 2L), Ordering.move(ids, 2L, 1))
        assertEquals(ids, Ordering.move(ids, 1L, -1)) // الأول لا يتجاوز الحد
        assertEquals(ids, Ordering.move(ids, 3L, 1))  // الأخير كذلك
        assertEquals(ids, Ordering.move(ids, 99L, 1)) // معرّف غير موجود
    }
}
