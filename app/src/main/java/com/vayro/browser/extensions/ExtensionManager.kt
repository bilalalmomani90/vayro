package com.vayro.browser.extensions

import android.os.Handler
import android.os.Looper
import com.vayro.browser.data.UserScriptRepository
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

/**
 * يدير إضافات المستخدم: القائمة، الحفظ، وسجل التنفيذ. كل تغيير يُعيد تشغيل إضافة التشغيل المدمجة
 * كي تُسجَّل السكربتات الجديدة. كل التعديلات على القائمة تتم على الخيط الرئيسي.
 */
class ExtensionManager(private val repo: UserScriptRepository) {

    /** إضافة التشغيل المدمجة (تنفّذها طبقة المحرك). */
    interface Host {
        fun restart()
    }

    var host: Host? = null

    private val main = Handler(Looper.getMainLooper())
    private var scripts: List<UserScript> = emptyList()
    private val logs = mutableListOf<ScriptLogEntry>()
    private val observers = CopyOnWriteArrayList<() -> Unit>()

    /** هل انتهى تحميل القائمة من القاعدة؟ (الإعداد قبل ذلك فارغ) */
    var isLoaded = false
        private set

    init {
        repo.all { loaded ->
            scripts = loaded
            isLoaded = true
            changed()
        }
    }

    fun all(): List<UserScript> = scripts

    fun addObserver(observer: () -> Unit) { observers.add(observer) }
    fun removeObserver(observer: () -> Unit) { observers.remove(observer) }

    private fun changed() {
        observers.forEach { it() }
        host?.restart()
    }

    fun add(script: UserScript, done: (Long) -> Unit = {}) {
        repo.insert(script) { id ->
            scripts = scripts + script.copy(id = id)
            changed()
            done(id)
        }
    }

    fun update(script: UserScript) {
        scripts = scripts.map { if (it.id == script.id) script else it }
        repo.update(script)
        changed()
    }

    fun setEnabled(id: Long, enabled: Boolean) {
        val current = scripts.firstOrNull { it.id == id } ?: return
        update(current.copy(enabled = enabled))
    }

    fun delete(id: Long) {
        scripts = scripts.filter { it.id != id }
        repo.delete(id)
        changed()
    }

    /** الإعداد الذي تطلبه إضافة التشغيل. */
    fun configJson(): JSONObject = ExtensionConfig.build(scripts)

    // ---- سجل التنفيذ: آخر 100 حدث، في الذاكرة فقط ----
    fun addLog(scriptId: Long, ok: Boolean, message: String) {
        main.post {
            logs.add(0, ScriptLogEntry(System.currentTimeMillis(), scriptId, ok, message))
            while (logs.size > MAX_LOGS) logs.removeAt(logs.size - 1)
        }
    }

    fun logs(): List<ScriptLogEntry> = logs.toList()

    fun nameOf(id: Long): String = scripts.firstOrNull { it.id == id }?.name ?: "#$id"

    private companion object {
        const val MAX_LOGS = 100
    }
}
