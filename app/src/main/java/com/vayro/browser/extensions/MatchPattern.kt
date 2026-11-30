package com.vayro.browser.extensions

import com.vayro.browser.core.HostUtil

// أنماط المواقع بصيغة WebExtensions: مخطط ثم مضيف ثم مسار، والنجمة رمز بديل. (منطق خالص)
// تنبيه: لا نكتب أمثلة الأنماط داخل التعليقات لأن تتابع الشرطة والنجمة يفتح تعليقاً متداخلاً في Kotlin.
object MatchPattern {
    const val ALL_URLS = "<all_urls>"

    private val VALID = Regex("^(\\*|https?)://(\\*|\\*\\.[^/*]+|[^/*]+)/.*$")
    private val ANY_HOST = Regex("^(\\*|https?)://\\*/.*$")

    fun isValid(pattern: String) = pattern == ALL_URLS || VALID.matches(pattern)

    /** هل النمط يشمل كل المواقع؟ (يُنبَّه المستخدم لهذا قبل التفعيل). */
    fun isAllSites(pattern: String) = pattern == ALL_URLS || ANY_HOST.matches(pattern)

    /** يحوّل سطراً كتبه المستخدم إلى نمط: النطاق العادي (مثل example.com) يصبح نمطاً يشمل النطاق وكل فروعه. */
    fun fromUserInput(line: String): String? {
        val text = line.trim()
        if (text.isEmpty()) return null
        if (text == ALL_URLS || text.contains("://")) return text.takeIf { isValid(it) }
        val host = HostUtil.normalizeInput(text) ?: return null
        return "*://*.$host/*"
    }

    /** يقسم نصاً متعدد الأسطر إلى (أنماط صالحة، مدخلات مرفوضة). السطور الفارغة تُتجاهل. */
    fun parseLines(text: String): Pair<List<String>, List<String>> {
        val valid = mutableListOf<String>()
        val invalid = mutableListOf<String>()
        text.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            val pattern = fromUserInput(line)
            if (pattern != null) valid.add(pattern) else invalid.add(line)
        }
        return valid.distinct() to invalid
    }
}
