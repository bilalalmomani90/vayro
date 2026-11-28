package com.vayro.browser.data

/** نطاقات حظر استوردها المستخدم للحماية العائلية. التطبيق لا يحمل أي قائمة جاهزة. */
class FamilyHostsRepository(private val helper: BrowserDb) {

    fun all(done: (List<String>) -> Unit) = AsyncDb.query({
        val list = ArrayList<String>()
        helper.readableDatabase.query("family_hosts", arrayOf("host"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) list.add(c.getString(0))
        }
        list
    }, done)

    /** يضيف نطاقات جديدة (المكرر يُتجاهل) داخل معاملة واحدة لسرعة الاستيراد. */
    fun addAll(hosts: List<String>, done: () -> Unit) = AsyncDb.query({
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val stmt = db.compileStatement("INSERT OR IGNORE INTO family_hosts(host) VALUES (?)")
            hosts.forEach { h ->
                stmt.clearBindings()
                stmt.bindString(1, h)
                stmt.executeInsert()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }) { done() }

    fun clear(done: () -> Unit) = AsyncDb.query({ helper.writableDatabase.delete("family_hosts", null, null) }) { done() }
}
