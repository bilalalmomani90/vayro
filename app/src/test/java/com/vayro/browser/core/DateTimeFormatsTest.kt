package com.vayro.browser.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DateTimeFormatsTest {

    @Test fun parsesDatesMonthsAndDateTimes() {
        assertEquals(Triple(2025, 3, 7), DateTimeFormats.parseDate("2025-03-07"))
        assertEquals(Triple(2025, 3, 1), DateTimeFormats.parseDate("2025-03"))
        assertEquals(Triple(2025, 3, 7), DateTimeFormats.parseDate("2025-03-07T10:30"))
        assertNull(DateTimeFormats.parseDate("2025-13-07"))
        assertNull(DateTimeFormats.parseDate("hello"))
        assertNull(DateTimeFormats.parseDate(""))
    }

    @Test fun parsesTimes() {
        assertEquals(10 to 30, DateTimeFormats.parseTime("10:30"))
        assertEquals(23 to 5, DateTimeFormats.parseTime("2025-03-07T23:05"))
        assertNull(DateTimeFormats.parseTime("25:00"))
        assertNull(DateTimeFormats.parseTime("abc"))
    }

    @Test fun formatsMatchHtmlInputs() {
        assertEquals("2025-03-07", DateTimeFormats.formatDate(2025, 3, 7))
        assertEquals("2025-03", DateTimeFormats.formatMonth(2025, 3))
        assertEquals("09:05", DateTimeFormats.formatTime(9, 5))
        assertEquals("2025-03-07T09:05", DateTimeFormats.formatDateTime(2025, 3, 7, 9, 5))
    }

    @Test fun isoWeekHandlesYearBoundaries() {
        assertEquals("2025-W01", DateTimeFormats.formatWeek(2024, 12, 30)) // الأسبوع يتبع سنة 2025
        assertEquals("2020-W53", DateTimeFormats.formatWeek(2021, 1, 3))
        assertEquals("2025-W10", DateTimeFormats.formatWeek(2025, 3, 7))
    }
}
