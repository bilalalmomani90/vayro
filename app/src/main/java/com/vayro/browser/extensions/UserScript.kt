package com.vayro.browser.extensions

/** وقت تشغيل السكربت داخل الصفحة (قيم contentScripts.register). */
enum class RunAt(val value: String) {
    START("document_start"), END("document_end"), IDLE("document_idle");

    companion object {
        fun fromValue(v: String?) = values().firstOrNull { it.value == v } ?: IDLE
    }
}

/** إضافة من صنع المستخدم: أنماط مواقع + CSS و/أو JavaScript تعمل داخل صفحات تلك المواقع فقط. */
data class UserScript(
    val id: Long,
    val name: String,
    val matches: List<String>,
    val css: String,
    val js: String,
    val runAt: RunAt,
    val enabled: Boolean,
    val template: String?, // null = كتبها المستخدم بالكود
    val createdAt: Long
)

/** سطر في سجل التنفيذ (في الذاكرة فقط، ولا يُحفظ). */
data class ScriptLogEntry(val time: Long, val scriptId: Long, val ok: Boolean, val message: String)
