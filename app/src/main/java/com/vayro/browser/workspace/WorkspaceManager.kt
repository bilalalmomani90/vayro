package com.vayro.browser.workspace

import android.content.Context
import com.vayro.browser.core.ProtectionLevel
import com.vayro.browser.data.WorkspaceRepository
import com.vayro.browser.datasaver.DataSaverMode
import com.vayro.browser.tabs.PrefsSessionStore
import com.vayro.browser.tabs.TabManager

/**
 * مساحات العمل: لكل مساحة تبويباتها (TabManager خاص) ومفضلتها واختصاراتها ومجموعاتها.
 * عند التبديل تُحفظ المساحة القديمة وتُحرَّر محركاتها، فلا يبقى في الذاكرة إلا المساحة النشطة.
 */
class WorkspaceManager(
    private val context: Context,
    private val repo: WorkspaceRepository,
    private val onSettings: (ProtectionLevel?, DataSaverMode?) -> Unit,
    private val tabManagerFactory: (workspaceId: Long) -> TabManager
) {
    interface Listener {
        fun onWorkspaceChanged()
    }

    var listener: Listener? = null

    private val prefs = context.getSharedPreferences("vayro_workspaces", Context.MODE_PRIVATE)
    var currentId: Long = prefs.getLong(KEY_CURRENT, DEFAULT_ID)
        private set

    private var manager: TabManager? = null

    init {
        loadSettings(currentId) // إعدادات المساحة الحالية عند بدء التطبيق
    }

    /** يقرأ إعدادات المساحة المستقلة ويطبّقها (null = اتبع الإعداد العام). */
    private fun loadSettings(id: Long) {
        repo.all { list ->
            val ws = list.firstOrNull { it.id == id }
            onSettings(ws?.protectionLevel, ws?.dataSaverMode)
        }
    }

    /** تعديل الاسم والأيقونة والإعدادات؛ تُطبَّق فوراً إن كانت المساحة الحالية. */
    fun update(id: Long, name: String, emoji: String, level: ProtectionLevel?, saver: DataSaverMode?) {
        repo.update(id, name, emoji, level, saver)
        if (id == currentId) onSettings(level, saver)
    }

    /** مدير تبويبات المساحة الحالية (يُنشأ عند أول طلب). */
    val tabManager: TabManager
        get() = manager ?: tabManagerFactory(currentId).also { manager = it }

    fun all(done: (List<com.vayro.browser.data.Workspace>) -> Unit) = repo.all(done)

    fun create(name: String, emoji: String, done: (Long) -> Unit) = repo.create(name, emoji, done)

    fun switchTo(id: Long) {
        if (id == currentId) return
        manager?.shutdown()
        manager = null
        currentId = id
        prefs.edit().putLong(KEY_CURRENT, id).apply()
        loadSettings(id) // لكل مساحة مستوى حمايتها ووضع توفيرها
        listener?.onWorkspaceChanged()
    }

    /** حذف مساحة (الافتراضية لا تُحذف). إن كانت حالية ننتقل إلى الافتراضية أولاً. */
    fun delete(id: Long) {
        if (id == DEFAULT_ID) return
        if (id == currentId) switchTo(DEFAULT_ID)
        repo.delete(id)
        PrefsSessionStore.clear(context, id)
    }

    companion object {
        const val DEFAULT_ID = 1L
        private const val KEY_CURRENT = "current_id"
    }
}
