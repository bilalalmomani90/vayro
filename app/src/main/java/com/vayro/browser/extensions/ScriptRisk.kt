package com.vayro.browser.extensions

enum class RiskFlag { ALL_SITES, NETWORK, COOKIES, EVAL, PASSWORD, EXTERNAL }

/**
 * فحص صلاحيات تقديري بقراءة نص السكربت وأنماط مواقعه. هذا تنبيه للمستخدم وليس حماية:
 * السكربتات تعمل داخل الصفحة فقط (بلا وصول إلى داخل المتصفح)، لكنها قد تقرأ ما تعرضه تلك الصفحة.
 */
object ScriptRisk {
    private val NETWORK = Regex("""\b(fetch|XMLHttpRequest|WebSocket|sendBeacon|EventSource)\b""")
    private val COOKIES = Regex("""document\s*\.\s*cookie|\blocalStorage\b|\bsessionStorage\b|\bindexedDB\b""")
    private val EVAL = Regex("""\beval\s*\(|new\s+Function\s*\(""")
    private val PASSWORD = Regex("""password""", RegexOption.IGNORE_CASE)
    private val EXTERNAL = Regex("""createElement\s*\(\s*["']script["']|importScripts|\.src\s*=""")

    fun assess(matches: List<String>, js: String): Set<RiskFlag> {
        val flags = linkedSetOf<RiskFlag>()
        if (matches.isEmpty() || matches.any { MatchPattern.isAllSites(it) }) flags.add(RiskFlag.ALL_SITES)
        if (NETWORK.containsMatchIn(js)) flags.add(RiskFlag.NETWORK)
        if (COOKIES.containsMatchIn(js)) flags.add(RiskFlag.COOKIES)
        if (EVAL.containsMatchIn(js)) flags.add(RiskFlag.EVAL)
        if (PASSWORD.containsMatchIn(js)) flags.add(RiskFlag.PASSWORD)
        if (EXTERNAL.containsMatchIn(js)) flags.add(RiskFlag.EXTERNAL)
        return flags
    }
}
