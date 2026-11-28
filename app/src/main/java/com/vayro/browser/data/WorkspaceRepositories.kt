package com.vayro.browser.data

import android.content.ContentValues
import com.vayro.browser.core.ProtectionLevel
import com.vayro.browser.datasaver.DataSaverMode

/** مساحة عمل. protectionLevel/dataSaverMode = null يعني "اتبع الإعداد العام". */
data class Workspace(
    val id: Long,
    val name: String,
    val emoji: String,
    val protectionLevel: ProtectionLevel? = null,
    val dataSaverMode: DataSaverMode? = null
)
/** موقع أو تطبيق أضافه المستخدم يدوياً (شخصي، لا يُنشر لأحد). */
data class Shortcut(
    val id: Long,
    val title: String,
    val url: String,
    val kind: String = KIND_SITE,
    val categoryId: Long? = null,
    val description: String = "",
    val platform: String = "",
    val icon: String = "" // إيموجي اختياري بدل الحرف الأول
) {
    companion object {
        const val KIND_SITE = "site"
        const val KIND_APP = "app"
        const val PLATFORM_ANDROID = "android"
        const val PLATFORM_WINDOWS = "windows"
    }
}

/** تصنيف شخصي لمواقعك وتطبيقاتك. */
data class Category(val id: Long, val name: String, val position: Int)
data class GroupItem(val id: Long, val url: String, val title: String?)
data class SiteGroup(val id: Long, val name: String, val items: List<GroupItem>)

class WorkspaceRepository(private val helper: BrowserDb) {

    fun all(done: (List<Workspace>) -> Unit) = AsyncDb.query({
        val list = mutableListOf<Workspace>()
        helper.readableDatabase.query(
            "workspaces", arrayOf("id", "name", "emoji", "protection_level", "data_saver"),
            null, null, null, null, "id ASC"
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    Workspace(
                        c.getLong(0), c.getString(1), c.getString(2),
                        c.getString(3)?.let { ProtectionLevel.fromKey(it) },
                        c.getString(4)?.let { DataSaverMode.fromKey(it) }
                    )
                )
            }
        }
        list
    }, done)

    fun create(name: String, emoji: String, done: (Long) -> Unit) = AsyncDb.query({
        helper.writableDatabase.insert("workspaces", null, ContentValues().apply {
            put("name", name)
            put("emoji", emoji)
        })
    }, done)

    /** تعديل الاسم والأيقونة والإعدادات المستقلة (null = اتبع الإعداد العام). */
    fun update(id: Long, name: String, emoji: String, level: ProtectionLevel?, saver: DataSaverMode?) = AsyncDb.run {
        val v = ContentValues()
        v.put("name", name)
        v.put("emoji", emoji)
        v.put("protection_level", level?.key)
        v.put("data_saver", saver?.key)
        helper.writableDatabase.update("workspaces", v, "id=?", arrayOf(id.toString()))
    }

    /** يحذف المساحة وكل ما فيها (مفضلة، اختصارات، مجموعات). */
    fun delete(id: Long) = AsyncDb.run {
        val db = helper.writableDatabase
        val args = arrayOf(id.toString())
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM site_group_items WHERE group_id IN (SELECT id FROM site_groups WHERE workspace_id=?)", args)
            db.delete("site_groups", "workspace_id=?", args)
            db.delete("shortcuts", "workspace_id=?", args)
            db.delete("categories", "workspace_id=?", args)
            db.delete("bookmarks", "workspace_id=?", args)
            db.delete("workspaces", "id=?", args)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}

class ShortcutRepository(private val helper: BrowserDb, private val workspaceId: () -> Long) {

    private fun values(s: Shortcut) = ContentValues().apply {
        put("title", s.title)
        put("url", s.url)
        put("kind", s.kind)
        put("category_id", s.categoryId)
        put("description", s.description)
        put("platform", s.platform)
        put("icon", s.icon)
    }

    fun all(done: (List<Shortcut>) -> Unit) {
        val ws = workspaceId()
        AsyncDb.query({
            val list = mutableListOf<Shortcut>()
            helper.readableDatabase.query(
                "shortcuts", arrayOf("id", "title", "url", "kind", "category_id", "description", "platform", "icon"),
                "workspace_id=?", arrayOf(ws.toString()), null, null, "id ASC"
            ).use { c ->
                while (c.moveToNext()) {
                    list.add(
                        Shortcut(
                            id = c.getLong(0), title = c.getString(1), url = c.getString(2),
                            kind = c.getString(3) ?: Shortcut.KIND_SITE,
                            categoryId = if (c.isNull(4)) null else c.getLong(4),
                            description = c.getString(5).orEmpty(),
                            platform = c.getString(6).orEmpty(),
                            icon = c.getString(7).orEmpty()
                        )
                    )
                }
            }
            list
        }, done)
    }

    fun add(title: String, url: String, done: () -> Unit = {}) = add(Shortcut(0, title, url), done)

    fun add(shortcut: Shortcut, done: () -> Unit = {}) {
        val ws = workspaceId()
        AsyncDb.query({
            helper.writableDatabase.insert("shortcuts", null, values(shortcut).apply { put("workspace_id", ws) })
        }) { done() }
    }

    fun update(shortcut: Shortcut) = AsyncDb.run {
        helper.writableDatabase.update("shortcuts", values(shortcut), "id=?", arrayOf(shortcut.id.toString()))
    }

    fun setCategory(id: Long, categoryId: Long?) = AsyncDb.run {
        val v = ContentValues()
        v.put("category_id", categoryId)
        helper.writableDatabase.update("shortcuts", v, "id=?", arrayOf(id.toString()))
    }

    fun delete(id: Long) = AsyncDb.run { helper.writableDatabase.delete("shortcuts", "id=?", arrayOf(id.toString())) }
}

class CategoryRepository(private val helper: BrowserDb, private val workspaceId: () -> Long) {

    fun all(done: (List<Category>) -> Unit) {
        val ws = workspaceId()
        AsyncDb.query({
            val list = mutableListOf<Category>()
            helper.readableDatabase.query(
                "categories", arrayOf("id", "name", "position"), "workspace_id=?", arrayOf(ws.toString()),
                null, null, "position ASC, id ASC"
            ).use { c -> while (c.moveToNext()) list.add(Category(c.getLong(0), c.getString(1), c.getInt(2))) }
            list
        }, done)
    }

    fun create(name: String, done: (Long) -> Unit = {}) {
        val ws = workspaceId()
        AsyncDb.query({
            val db = helper.writableDatabase
            val next = android.database.DatabaseUtils.longForQuery(
                db, "SELECT COALESCE(MAX(position), -1) + 1 FROM categories WHERE workspace_id=?", arrayOf(ws.toString())
            )
            db.insert("categories", null, ContentValues().apply {
                put("workspace_id", ws)
                put("name", name)
                put("position", next)
            })
        }, done)
    }

    fun rename(id: Long, name: String) = AsyncDb.run {
        helper.writableDatabase.update("categories", ContentValues().apply { put("name", name) }, "id=?", arrayOf(id.toString()))
    }

    /** يحذف التصنيف فقط؛ عناصره تبقى بلا تصنيف. */
    fun delete(id: Long) = AsyncDb.run {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val v = ContentValues()
            v.putNull("category_id")
            db.update("shortcuts", v, "category_id=?", arrayOf(id.toString()))
            db.delete("categories", "id=?", arrayOf(id.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** يحفظ الترتيب الجديد (الموضع = ترتيب المعرّف في القائمة). */
    fun saveOrder(orderedIds: List<Long>) = AsyncDb.run {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            orderedIds.forEachIndexed { index, id ->
                db.update("categories", ContentValues().apply { put("position", index) }, "id=?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}

class SiteGroupRepository(private val helper: BrowserDb, private val workspaceId: () -> Long) {

    fun all(done: (List<SiteGroup>) -> Unit) {
        val ws = workspaceId()
        AsyncDb.query({
            val db = helper.readableDatabase
            val names = linkedMapOf<Long, String>()
            db.query("site_groups", arrayOf("id", "name"), "workspace_id=?", arrayOf(ws.toString()), null, null, "id ASC").use { c ->
                while (c.moveToNext()) names[c.getLong(0)] = c.getString(1)
            }
            val items = HashMap<Long, MutableList<GroupItem>>()
            db.rawQuery(
                "SELECT id, group_id, url, title FROM site_group_items WHERE group_id IN " +
                    "(SELECT id FROM site_groups WHERE workspace_id=?) ORDER BY id ASC", arrayOf(ws.toString())
            ).use { c ->
                while (c.moveToNext()) items.getOrPut(c.getLong(1)) { mutableListOf() }
                    .add(GroupItem(c.getLong(0), c.getString(2), c.getString(3)))
            }
            names.map { (id, name) -> SiteGroup(id, name, items[id].orEmpty()) }
        }, done)
    }

    fun create(name: String, done: (Long) -> Unit = {}) {
        val ws = workspaceId()
        AsyncDb.query({
            helper.writableDatabase.insert("site_groups", null, ContentValues().apply {
                put("workspace_id", ws)
                put("name", name)
            })
        }, done)
    }

    fun rename(id: Long, name: String) = AsyncDb.run {
        helper.writableDatabase.update("site_groups", ContentValues().apply { put("name", name) }, "id=?", arrayOf(id.toString()))
    }

    fun delete(id: Long) = AsyncDb.run {
        val db = helper.writableDatabase
        db.delete("site_group_items", "group_id=?", arrayOf(id.toString()))
        db.delete("site_groups", "id=?", arrayOf(id.toString()))
    }

    /** يضيف موقعاً للمجموعة إن لم يكن موجوداً فيها. */
    fun addItem(groupId: Long, url: String, title: String?, done: () -> Unit = {}) = AsyncDb.query({
        val db = helper.writableDatabase
        val exists = android.database.DatabaseUtils.queryNumEntries(
            db, "site_group_items", "group_id=? AND url=?", arrayOf(groupId.toString(), url)
        ) > 0
        if (!exists) {
            db.insert("site_group_items", null, ContentValues().apply {
                put("group_id", groupId)
                put("url", url)
                put("title", title.orEmpty())
            })
        }
    }) { done() }

    fun removeItem(itemId: Long) = AsyncDb.run {
        helper.writableDatabase.delete("site_group_items", "id=?", arrayOf(itemId.toString()))
    }
}
