package com.vayro.browser.core

import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.IsoFields
import java.util.Locale

/** صيغ حقول التاريخ والوقت في HTML (date، month، week، time، datetime-local). منطق خالص. */
object DateTimeFormats {
    private val DATE = Regex("^(\\d{4})-(\\d{2})(?:-(\\d{2}))?")
    private val TIME = Regex("(?:T|^)(\\d{2}):(\\d{2})")

    /** (سنة، شهر، يوم) من نص مثل 2025-03-07 أو 2025-03 أو 2025-03-07T10:30؛ null إن لم يصلح. */
    fun parseDate(text: String): Triple<Int, Int, Int>? {
        val m = DATE.find(text.trim()) ?: return null
        val y = m.groupValues[1].toInt()
        val mo = m.groupValues[2].toInt()
        val d = m.groupValues[3].ifEmpty { "1" }.toInt()
        if (mo !in 1..12 || d !in 1..31) return null
        return Triple(y, mo, d)
    }

    /** (ساعة، دقيقة) من نص مثل 10:30 أو 2025-03-07T10:30. */
    fun parseTime(text: String): Pair<Int, Int>? {
        val m = TIME.find(text.trim()) ?: return null
        val h = m.groupValues[1].toInt()
        val mi = m.groupValues[2].toInt()
        if (h !in 0..23 || mi !in 0..59) return null
        return h to mi
    }

    fun formatDate(y: Int, m: Int, d: Int): String = String.format(Locale.ROOT, "%04d-%02d-%02d", y, m, d)
    fun formatMonth(y: Int, m: Int): String = String.format(Locale.ROOT, "%04d-%02d", y, m)
    fun formatTime(h: Int, mi: Int): String = String.format(Locale.ROOT, "%02d:%02d", h, mi)
    fun formatDateTime(y: Int, m: Int, d: Int, h: Int, mi: Int): String = formatDate(y, m, d) + "T" + formatTime(h, mi)

    /** أسبوع ISO بصيغة 2025-W01 (قد تختلف سنة الأسبوع عن سنة التاريخ في أواخر ديسمبر وأوائل يناير). */
    fun formatWeek(y: Int, m: Int, d: Int): String {
        val date = LocalDate.of(y, m, d)
        return String.format(
            Locale.ROOT, "%04d-W%02d", date.get(IsoFields.WEEK_BASED_YEAR), date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
        )
    }

    fun toMillis(y: Int, m: Int, d: Int): Long =
        LocalDate.of(y, m, d).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
}
