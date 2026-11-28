package com.vayro.browser.family

import com.vayro.browser.core.HostUtil
import java.security.MessageDigest
import java.security.SecureRandom

/** رمز PIN للحماية العائلية: تحقق من الصيغة، وتجزئة مملَّحة. هذا يحمي إعدادات العائلة من الأطفال، لا من مهاجم متمرس. */
object Pin {
    private const val ITERATIONS = 20_000

    fun isValidFormat(pin: String) = pin.length in 4..8 && pin.all { it.isDigit() }

    fun newSalt(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hash(pin: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        var data = "$salt:$pin".toByteArray(Charsets.UTF_8)
        repeat(ITERATIONS) { data = md.digest(data) } // التكرار يبطّئ التخمين
        return data.joinToString("") { "%02x".format(it) }
    }

    fun verify(pin: String, salt: String, expectedHash: String): Boolean =
        MessageDigest.isEqual(hash(pin, salt).toByteArray(), expectedHash.toByteArray())
}

/** قراءة قوائم الحظر التي يستوردها المستخدم: نطاق في كل سطر، أو صيغة hosts، أو ||domain^. */
object BlocklistParser {
    const val MAX_ENTRIES = 50_000
    private val WHITESPACE = Regex("\\s+")
    private val IPV4 = Regex("^(\\d{1,3}\\.){3}\\d{1,3}$")

    fun parse(text: String): List<String> {
        val out = LinkedHashSet<String>()
        for (raw in text.lineSequence()) {
            var line = raw.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) continue
            line = line.substringBefore('#').trim() // تعليق في آخر السطر
            val parts = line.split(WHITESPACE)
            // صيغة hosts: "0.0.0.0 example.com" أو "127.0.0.1 example.com"
            val candidate = if (parts.size >= 2 && (parts[0] == "0.0.0.0" || parts[0] == "127.0.0.1")) parts[1] else parts[0]
            val cleaned = candidate.removePrefix("||").removeSuffix("^").trim()
            val host = HostUtil.normalizeInput(cleaned) ?: continue
            if (IPV4.matches(host)) continue // عناوين IP لا تصلح كنطاقات حظر
            out.add(host)
            if (out.size >= MAX_ENTRIES) break
        }
        return out.toList()
    }
}

/** مطابقة سريعة لنطاق في مجموعة كبيرة: نفحص المضيف ثم نطاقاته الأب (بدون النطاق العلوي وحده). */
object HostMatch {
    fun inSet(host: String?, set: Set<String>): Boolean {
        if (host == null || set.isEmpty()) return false
        var h: String = host
        while (true) {
            if (h in set) return true
            val dot = h.indexOf('.')
            if (dot < 0) return false
            h = h.substring(dot + 1)
            if (!h.contains('.')) return false // لا نطابق نطاقاً علوياً وحده مثل com
        }
    }
}

enum class PinResult { OK, WRONG, LOCKED }
