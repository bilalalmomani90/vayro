package com.vayro.browser.extensions

import org.json.JSONArray
import org.json.JSONObject

/** تصدير الإضافة كنص JSON للمشاركة، واستيرادها مع تحقق صارم (الإضافة المستوردة تأتي معطّلة). */
object ScriptCodec {
    private const val MAX_CSS = 100_000
    private const val MAX_JS = 200_000
    private const val MAX_NAME = 80

    fun encode(s: UserScript): String = JSONObject()
        .put("vayro_extension", 1)
        .put("name", s.name)
        .put("matches", JSONArray(s.matches))
        .put("css", s.css)
        .put("js", s.js)
        .put("runAt", s.runAt.value)
        .toString()

    /** يعيد null إن لم يكن النص إضافة فايرو صالحة. */
    fun decode(text: String, now: Long = System.currentTimeMillis()): UserScript? {
        return try {
            val o = JSONObject(text.trim())
            if (o.optInt("vayro_extension", 0) != 1) return null
            val name = o.optString("name").trim().take(MAX_NAME)
            val css = o.optString("css")
            val js = o.optString("js")
            if (name.isEmpty() || (css.isEmpty() && js.isEmpty()) || css.length > MAX_CSS || js.length > MAX_JS) return null
            val arr = o.optJSONArray("matches") ?: return null
            val matches = (0 until arr.length()).map { arr.optString(it) }.filter { MatchPattern.isValid(it) }.distinct()
            if (matches.isEmpty()) return null
            UserScript(0, name, matches, css, js, RunAt.fromValue(o.optString("runAt")), false, null, now)
        } catch (e: Exception) {
            null
        }
    }
}

/** الإعداد الذي تقرؤه إضافة التشغيل المدمجة: المفعَّلة فقط. */
object ExtensionConfig {
    fun build(scripts: List<UserScript>): JSONObject {
        val arr = JSONArray()
        scripts.filter { it.enabled }.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("matches", JSONArray(s.matches))
                    .put("css", s.css)
                    .put("js", s.js)
                    .put("runAt", s.runAt.value)
            )
        }
        return JSONObject().put("scripts", arr)
    }
}
