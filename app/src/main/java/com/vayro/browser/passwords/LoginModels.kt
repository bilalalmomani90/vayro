package com.vayro.browser.passwords

/** حساب محفوظ بكلمة مروره (تُفك عند الحاجة فقط). */
data class StoredLogin(
    val id: Long,
    val guid: String,
    val origin: String,
    val formActionOrigin: String?,
    val httpRealm: String?,
    val username: String,
    val password: String
)

/** ما يُعرض في القائمة: بلا كلمة المرور. */
data class LoginSummary(val id: Long, val guid: String, val origin: String, val username: String)

/** مطابقة الحسابات بالنطاق (منطق خالص). */
object LoginMatch {

    /** مضيف الأصل بلا مخطط ولا منفذ، أو الأصل نفسه إن لم يُفهم. */
    fun host(origin: String): String =
        origin.substringAfter("://").substringBefore('/').substringBefore(':').lowercase().ifEmpty { origin }

    /**
     * هل حساب هذا الأصل يصلح لنطاق الصفحة؟ تطابق تام، أو أحدهما نطاق فرعي من الآخر.
     * مقصود أنها صارمة: لا نملأ كلمة مرور موقع في موقع آخر لمجرد تشابه النطاق العلوي.
     */
    fun matchesDomain(origin: String, domain: String): Boolean {
        val h = host(origin)
        val d = domain.lowercase().trim().removePrefix("www.")
        val hh = h.removePrefix("www.")
        if (d.isEmpty() || hh.isEmpty()) return false
        return hh == d || hh.endsWith(".$d") || d.endsWith(".$hh")
    }
}
