package com.vayro.browser.data

import android.content.ContentValues

/** ملاحظة محلية (لا تُرسل لأي مكان). */
data class Note(val id: Long, val title: String, val body: String, val updatedAt: Long)

class NoteRepository(private val helper: BrowserDb) {

    private fun values(n: Note) = ContentValues().apply {
        put("title", n.title)
        put("body", n.body)
        put("updated_at", n.updatedAt)
    }

    /** الأحدث تعديلاً أولاً. */
    fun all(done: (List<Note>) -> Unit) = AsyncDb.query({
        val list = mutableListOf<Note>()
        helper.readableDatabase.query(
            "notes", arrayOf("id", "title", "body", "updated_at"), null, null, null, null, "updated_at DESC"
        ).use { c ->
            while (c.moveToNext()) list.add(Note(c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getLong(3)))
        }
        list
    }, done)

    fun insert(note: Note, done: () -> Unit = {}) =
        AsyncDb.query({ helper.writableDatabase.insert("notes", null, values(note)) }) { done() }

    fun update(note: Note, done: () -> Unit = {}) = AsyncDb.query({
        helper.writableDatabase.update("notes", values(note), "id=?", arrayOf(note.id.toString()))
    }) { done() }

    fun delete(id: Long, done: () -> Unit = {}) =
        AsyncDb.query({ helper.writableDatabase.delete("notes", "id=?", arrayOf(id.toString())) }) { done() }
}
