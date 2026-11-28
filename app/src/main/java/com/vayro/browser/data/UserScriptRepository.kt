package com.vayro.browser.data

import android.content.ContentValues
import com.vayro.browser.extensions.RunAt
import com.vayro.browser.extensions.UserScript

class UserScriptRepository(private val helper: BrowserDb) {

    private fun values(s: UserScript) = ContentValues().apply {
        put("name", s.name)
        put("matches", s.matches.joinToString("\n"))
        put("css", s.css)
        put("js", s.js)
        put("run_at", s.runAt.value)
        put("enabled", if (s.enabled) 1 else 0)
        put("template", s.template)
        put("created_at", s.createdAt)
    }

    fun all(done: (List<UserScript>) -> Unit) = AsyncDb.query({
        val list = mutableListOf<UserScript>()
        helper.readableDatabase.query("user_scripts", null, null, null, null, null, "id ASC").use { c ->
            while (c.moveToNext()) {
                list.add(
                    UserScript(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        name = c.getString(c.getColumnIndexOrThrow("name")),
                        matches = c.getString(c.getColumnIndexOrThrow("matches")).lines().filter { it.isNotBlank() },
                        css = c.getString(c.getColumnIndexOrThrow("css")),
                        js = c.getString(c.getColumnIndexOrThrow("js")),
                        runAt = RunAt.fromValue(c.getString(c.getColumnIndexOrThrow("run_at"))),
                        enabled = c.getInt(c.getColumnIndexOrThrow("enabled")) == 1,
                        template = c.getString(c.getColumnIndexOrThrow("template")),
                        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"))
                    )
                )
            }
        }
        list
    }, done)

    fun insert(s: UserScript, done: (Long) -> Unit) =
        AsyncDb.query({ helper.writableDatabase.insert("user_scripts", null, values(s)) }, done)

    fun update(s: UserScript) = AsyncDb.run {
        helper.writableDatabase.update("user_scripts", values(s), "id=?", arrayOf(s.id.toString()))
    }

    fun delete(id: Long) = AsyncDb.run {
        helper.writableDatabase.delete("user_scripts", "id=?", arrayOf(id.toString()))
    }
}
