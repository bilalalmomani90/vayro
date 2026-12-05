package com.vayro.browser.tabs

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadLoopDetectorTest {

    @Test fun detectsRapidRepeatedLoads() {
        val d = LoadLoopDetector(maxLoads = 5, windowMs = 1000)
        repeat(4) { assertFalse(d.record(it * 100L)) }
        assertTrue(d.record(400)) // الخامس خلال ثانية
    }

    @Test fun slowLoadsAreFine() {
        val d = LoadLoopDetector(maxLoads = 5, windowMs = 1000)
        repeat(20) { assertFalse(d.record(it * 2000L)) } // تحميل كل ثانيتين: طبيعي
    }

    @Test fun counterResetsAfterDetection() {
        val d = LoadLoopDetector(maxLoads = 3, windowMs = 1000)
        d.record(0); d.record(10)
        assertTrue(d.record(20))
        assertFalse(d.record(30)) // بدأ العدّ من جديد
    }
}
