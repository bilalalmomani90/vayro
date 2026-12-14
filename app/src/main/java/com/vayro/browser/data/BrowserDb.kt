package com.vayro.browser.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** قاعدة بيانات محلية للسجل والمفضلة. لا تُرسل أي بيانات خارج الجهاز. */
class BrowserDb(context: Context) : SQLiteOpenHelper(context, "vayro.db", null, 9) {

    private val appContext = context.applicationContext

    override fun onCreate(db: SQLiteDatabase) {
        // url فريد: زيارة نفس الرابط تحدّث السجل ولا تكرره
        db.execSQL(
            "CREATE TABLE history (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "url TEXT NOT NULL UNIQUE, title TEXT, visited_at INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX idx_history_visited ON history(visited_at)")
        createBookmarks(db)
        createBlockLog(db)
        createDownloads(db)
        createWorkspaceTables(db)
        createUserScripts(db)
        createFamilyHosts(db)
        createNotes(db)
        createLogins(db)
    }

    // جديد (v2): سجل الحجب. نخزن اسم المضيف فقط (بدون مسارات أو معاملات) حفاظاً على الخصوصية
    private fun createBlockLog(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE block_log (id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, " +
                "reason TEXT NOT NULL, blocked_host TEXT NOT NULL, page_host TEXT NOT NULL)"
        )
        db.execSQL("CREATE INDEX idx_block_log_ts ON block_log(ts)")
    }

    // v4: المفضلة صارت لكل مساحة عمل (الفريد هو الزوج workspace_id + url)
    private fun createBookmarks(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE bookmarks (id INTEGER PRIMARY KEY AUTOINCREMENT, workspace_id INTEGER NOT NULL DEFAULT 1, " +
                "url TEXT NOT NULL, title TEXT, created_at INTEGER NOT NULL, UNIQUE(workspace_id, url))"
        )
    }

    // v4: مساحات العمل، الاختصارات، مجموعات المواقع
    private fun createWorkspaceTables(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE workspaces (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, emoji TEXT NOT NULL, " +
                "protection_level TEXT, data_saver TEXT)"
        )
        // المساحة الافتراضية رقمها 1 دائماً ولا تُحذف
        db.insert("workspaces", null, ContentValues().apply {
            put("id", 1)
            put("name", appContext.getString(com.vayro.browser.R.string.workspace_default))
            put("emoji", "🏠")
        })
        db.execSQL(
            "CREATE TABLE shortcuts (id INTEGER PRIMARY KEY AUTOINCREMENT, workspace_id INTEGER NOT NULL, title TEXT NOT NULL, " +
                "url TEXT NOT NULL, kind TEXT NOT NULL DEFAULT 'site', category_id INTEGER, description TEXT, platform TEXT, icon TEXT)"
        )
        createCategories(db)
        db.execSQL("CREATE TABLE site_groups (id INTEGER PRIMARY KEY AUTOINCREMENT, workspace_id INTEGER NOT NULL, name TEXT NOT NULL)")
        db.execSQL("CREATE TABLE site_group_items (id INTEGER PRIMARY KEY AUTOINCREMENT, group_id INTEGER NOT NULL, url TEXT NOT NULL, title TEXT)")
    }

    // v9: حسابات مسجلة (كلمات المرور مشفّرة AES-GCM بمفتاح في Keystore، لا نصوص صريحة)
    private fun createLogins(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE logins (id INTEGER PRIMARY KEY AUTOINCREMENT, guid TEXT NOT NULL UNIQUE, origin TEXT NOT NULL, " +
                "form_action TEXT, realm TEXT, username TEXT NOT NULL, password_enc BLOB NOT NULL, " +
                "created INTEGER NOT NULL, last_used INTEGER NOT NULL)"
        )
    }

    // v8: ملاحظات المستخدم (أداة الملاحظات)
    private fun createNotes(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE notes (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, body TEXT NOT NULL, " +
                "updated_at INTEGER NOT NULL)"
        )
    }

    // v7: نطاقات حظر استوردها المستخدم للحماية العائلية (حتى 50 ألفاً)
    private fun createFamilyHosts(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE family_hosts (host TEXT PRIMARY KEY)")
    }

    // v6: تصنيفات شخصية للمواقع والتطبيقات
    private fun createCategories(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE categories (id INTEGER PRIMARY KEY AUTOINCREMENT, workspace_id INTEGER NOT NULL, " +
                "name TEXT NOT NULL, position INTEGER NOT NULL DEFAULT 0)"
        )
    }

    // ترقية v4/v5 → v6: أعمدة جديدة للاختصارات (نوع، تصنيف، وصف، منصة، أيقونة) وجدول التصنيفات
    private fun upgradeEntries(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE shortcuts ADD COLUMN kind TEXT NOT NULL DEFAULT 'site'")
        db.execSQL("ALTER TABLE shortcuts ADD COLUMN category_id INTEGER")
        db.execSQL("ALTER TABLE shortcuts ADD COLUMN description TEXT")
        db.execSQL("ALTER TABLE shortcuts ADD COLUMN platform TEXT")
        db.execSQL("ALTER TABLE shortcuts ADD COLUMN icon TEXT")
        createCategories(db)
    }

    // v5: إضافات المستخدم (سكربتات وأنماط)
    private fun createUserScripts(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE user_scripts (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, matches TEXT NOT NULL, " +
                "css TEXT NOT NULL, js TEXT NOT NULL, run_at TEXT NOT NULL, enabled INTEGER NOT NULL, " +
                "template TEXT, created_at INTEGER NOT NULL)"
        )
    }

    // جديد (v3): جدول التنزيلات (الملفات نفسها تُحفظ في Download/VAYRO وليس في القاعدة)
    private fun createDownloads(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE downloads (id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT NOT NULL, referrer TEXT, " +
                "file_name TEXT NOT NULL, mime TEXT NOT NULL, category TEXT NOT NULL, total_bytes INTEGER NOT NULL, " +
                "downloaded_bytes INTEGER NOT NULL, status TEXT NOT NULL, resumable INTEGER NOT NULL, " +
                "created_at INTEGER NOT NULL, uri TEXT, error TEXT)"
        )
    }

    // الترقية من v1 تضيف جدول سجل الحجب فقط دون المساس ببيانات المستخدم
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createBlockLog(db)
        if (oldVersion < 3) createDownloads(db)
        if (oldVersion < 5) createUserScripts(db)
        if (oldVersion < 4) {
            createWorkspaceTables(db)
            // إعادة بناء جدول المفضلة مع نقل بيانات المستخدم كلها إلى المساحة الافتراضية
            db.execSQL("ALTER TABLE bookmarks RENAME TO bookmarks_old")
            createBookmarks(db)
            db.execSQL(
                "INSERT INTO bookmarks (id, workspace_id, url, title, created_at) " +
                    "SELECT id, 1, url, title, created_at FROM bookmarks_old"
            )
            db.execSQL("DROP TABLE bookmarks_old")
        }
        // المسار 4 أو 5 فقط: مسار <4 أنشأ الجداول بالبنية الجديدة أصلاً
        if (oldVersion in 4..5) upgradeEntries(db)
        // v7: إعدادات مستقلة لكل مساحة عمل (المسار <4 أنشأ الجدول بالأعمدة أصلاً)
        if (oldVersion in 4..6) {
            db.execSQL("ALTER TABLE workspaces ADD COLUMN protection_level TEXT")
            db.execSQL("ALTER TABLE workspaces ADD COLUMN data_saver TEXT")
        }
        if (oldVersion < 7) createFamilyHosts(db)
        if (oldVersion < 8) createNotes(db)
        if (oldVersion < 9) createLogins(db)
    }
}
