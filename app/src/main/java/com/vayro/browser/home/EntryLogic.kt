package com.vayro.browser.home

import java.net.URI

/** روابط التطبيقات (منطق خالص). */
object AppLinks {
    private val PACKAGE_ID = Regex("[A-Za-z0-9_.]+")

    /**
     * رابط متجر Google Play يُفتح في تطبيق المتجر نفسه (market://) إن كان رابط تفاصيل تطبيق صالحاً.
     * غير ذلك يعيد null فيُفتح الرابط في المتصفح كما هو.
     */
    fun externalUri(url: String): String? {
        val uri = try { URI(url) } catch (e: Exception) { return null }
        if (uri.host?.lowercase() != "play.google.com") return null
        if (uri.path?.startsWith("/store/apps/details") != true) return null
        val id = uri.rawQuery?.split('&')
            ?.map { it.split('=', limit = 2) }
            ?.firstOrNull { it[0] == "id" }
            ?.getOrNull(1)
        if (id.isNullOrBlank() || !PACKAGE_ID.matches(id)) return null
        return "market://details?id=$id"
    }
}

/** ترتيب قوائم المعرّفات (للتصنيفات). */
object Ordering {
    /** يحرّك معرّفاً موضعاً لأعلى (delta=-1) أو لأسفل (+1) دون تجاوز الحدود. */
    fun move(ids: List<Long>, id: Long, delta: Int): List<Long> {
        val from = ids.indexOf(id)
        if (from < 0) return ids
        val to = (from + delta).coerceIn(0, ids.size - 1)
        if (to == from) return ids
        val mutable = ids.toMutableList()
        mutable.removeAt(from)
        mutable.add(to, id)
        return mutable
    }
}
