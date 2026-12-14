package com.vayro.browser.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.vayro.browser.passwords.AesGcmBox
import com.vayro.browser.passwords.LoginMatch
import com.vayro.browser.passwords.LoginSummary
import com.vayro.browser.passwords.StoredLogin
import java.util.UUID

/** حسابات مسجلة: اسم المستخدم والأصل ظاهران في القاعدة، وكلمة المرور مشفّرة AES-GCM بمفتاح Keystore. */
class LoginRepository(private val helper: BrowserDb, private val box: AesGcmBox) {

    private fun rowToLogin(c: Cursor): StoredLogin? {
        val password = box.open(c.getBlob(c.getColumnIndexOrThrow("password_enc"))) ?: return null // مفتاح تغيّر أو بيانات تالفة
        return StoredLogin(
            id = c.getLong(c.getColumnIndexOrThrow("id")),
            guid = c.getString(c.getColumnIndexOrThrow("guid")),
            origin = c.getString(c.getColumnIndexOrThrow("origin")),
            formActionOrigin = c.getString(c.getColumnIndexOrThrow("form_action")),
            httpRealm = c.getString(c.getColumnIndexOrThrow("realm")),
            username = c.getString(c.getColumnIndexOrThrow("username")).orEmpty(),
            password = password
        )
    }

    /** حسابات تصلح لنطاق صفحة (للملء التلقائي)، الأحدث استعمالاً أولاً. */
    fun forDomain(domain: String, done: (List<StoredLogin>) -> Unit) = AsyncDb.query({
        val list = mutableListOf<StoredLogin>()
        helper.readableDatabase.query(
            "logins", null, "origin LIKE ?", arrayOf("%" + domain.lowercase().removePrefix("www.") + "%"),
            null, null, "last_used DESC"
        ).use { c ->
            while (c.moveToNext()) {
                val login = rowToLogin(c) ?: continue
                if (LoginMatch.matchesDomain(login.origin, domain)) list.add(login)
            }
        }
        list
    }, done)

    /** للقائمة: بلا كلمات المرور. */
    fun summaries(done: (List<LoginSummary>) -> Unit) = AsyncDb.query({
        val list = mutableListOf<LoginSummary>()
        helper.readableDatabase.query(
            "logins", arrayOf("id", "guid", "origin", "username"), null, null, null, null, "origin ASC, username ASC"
        ).use { c ->
            while (c.moveToNext()) list.add(LoginSummary(c.getLong(0), c.getString(1), c.getString(2), c.getString(3).orEmpty()))
        }
        list
    }, done)

    /** كلمة مرور حساب واحد عند طلب المستخدم عرضها؛ null إن تعذر فكها. */
    fun passwordOf(id: Long, done: (String?) -> Unit) = AsyncDb.query({
        helper.readableDatabase.query("logins", arrayOf("password_enc"), "id=?", arrayOf(id.toString()), null, null, null).use { c ->
            if (c.moveToFirst()) box.open(c.getBlob(0)) else null
        }
    }, done)

    /** يحفظ حساباً جديداً أو يحدّث كلمة مرور حساب موجود (بالمعرّف أو بالأصل واسم المستخدم). */
    fun save(login: StoredLogin) = AsyncDb.run {
        val db = helper.writableDatabase
        val now = System.currentTimeMillis()
        val existing = findId(db, login)
        val values = ContentValues().apply {
            put("origin", login.origin)
            put("form_action", login.formActionOrigin)
            put("realm", login.httpRealm)
            put("username", login.username)
            put("password_enc", box.seal(login.password))
            put("last_used", now)
        }
        if (existing != null) {
            db.update("logins", values, "id=?", arrayOf(existing.toString()))
        } else {
            values.put("guid", login.guid.ifBlank { UUID.randomUUID().toString() })
            values.put("created", now)
            db.insert("logins", null, values)
        }
    }

    private fun findId(db: SQLiteDatabase, login: StoredLogin): Long? {
        if (login.guid.isNotBlank()) {
            db.query("logins", arrayOf("id"), "guid=?", arrayOf(login.guid), null, null, null).use { c ->
                if (c.moveToFirst()) return c.getLong(0)
            }
        }
        db.query(
            "logins", arrayOf("id"), "origin=? AND username=? AND COALESCE(realm,'')=?",
            arrayOf(login.origin, login.username, login.httpRealm.orEmpty()), null, null, null
        ).use { c -> if (c.moveToFirst()) return c.getLong(0) }
        return null
    }

    fun markUsed(guid: String) = AsyncDb.run {
        helper.writableDatabase.update(
            "logins", ContentValues().apply { put("last_used", System.currentTimeMillis()) }, "guid=?", arrayOf(guid)
        )
    }

    fun delete(id: Long, done: () -> Unit = {}) =
        AsyncDb.query({ helper.writableDatabase.delete("logins", "id=?", arrayOf(id.toString())) }) { done() }
}
