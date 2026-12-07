package com.vayro.browser.extensions

/** تحويل ما يلصقه المستخدم إلى رابط تثبيت إضافة Firefox صالح (منطق خالص). */
object AddonLinks {
    private val AMO_PAGE = Regex(
        "^https://addons\\.mozilla\\.org/(?:[A-Za-z]{2}(?:-[A-Za-z]{2})?/)?(?:(?:firefox|android)/)?addon/([^/?#]+)"
    )

    /**
     * يقبل: رابط صفحة الإضافة في addons.mozilla.org (يُحوَّل لرابط أحدث نسخة)، أو رابط ملف xpi مباشر عبر https.
     * وما عدا ذلك (http، أو صفحة عادية، أو ملف crx الخاص بـChrome) يعيد null.
     */
    fun toInstallUrl(input: String): String? {
        val text = input.trim()
        if (text.isEmpty() || text.any { it.isWhitespace() }) return null
        AMO_PAGE.find(text)?.let { match ->
            return "https://addons.mozilla.org/firefox/downloads/latest/" + match.groupValues[1] + "/latest.xpi"
        }
        if (!text.startsWith("https://")) return null
        val path = text.substringBefore('#').substringBefore('?')
        return if (path.lowercase().endsWith(".xpi")) text else null
    }
}
