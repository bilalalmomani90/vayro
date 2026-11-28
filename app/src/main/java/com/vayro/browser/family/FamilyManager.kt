package com.vayro.browser.family

import android.content.Context
import android.os.SystemClock
import com.vayro.browser.data.FamilyHostsRepository

/**
 * الحماية العائلية: PIN يقفل إعدادات الحماية، فرض أقصى حماية، بحث آمن، وقائمة نطاقات يستوردها المستخدم.
 * لا قوائم مدمجة: ما يُحظر هو ما تستورده من مصدر تثق به.
 */
class FamilyManager(context: Context, private val repo: FamilyHostsRepository) {

    private val prefs = context.getSharedPreferences("vayro_family", Context.MODE_PRIVATE)
    private var hosts: Set<String> = emptySet()
    private var unlockedUntil = 0L
    private var failures = 0
    private var lockedUntil = 0L

    init {
        repo.all { hosts = it.toHashSet() }
    }

    val isEnabled: Boolean get() = prefs.getBoolean(KEY_ENABLED, false)
    val hostCount: Int get() = hosts.size

    /** هل هذا المضيف في القائمة المستوردة (والوضع العائلي مفعّل)؟ */
    fun matches(host: String?): Boolean = isEnabled && HostMatch.inSet(host, hosts)

    fun enable(pin: String): Boolean {
        if (!Pin.isValidFormat(pin)) return false
        val salt = Pin.newSalt()
        prefs.edit().putBoolean(KEY_ENABLED, true).putString(KEY_SALT, salt).putString(KEY_HASH, Pin.hash(pin, salt)).apply()
        unlock()
        return true
    }

    /** يتحقق من الرمز مع قفل دقيقة بعد 5 محاولات خاطئة. النجاح يفتح الإعدادات 5 دقائق. */
    fun attempt(pin: String): PinResult {
        val now = SystemClock.elapsedRealtime()
        if (now < lockedUntil) return PinResult.LOCKED
        val salt = prefs.getString(KEY_SALT, null)
        val hash = prefs.getString(KEY_HASH, null)
        if (salt != null && hash != null && Pin.verify(pin, salt, hash)) {
            failures = 0
            unlock()
            return PinResult.OK
        }
        failures++
        if (failures >= MAX_FAILURES) {
            failures = 0
            lockedUntil = now + LOCK_MS
            return PinResult.LOCKED
        }
        return PinResult.WRONG
    }

    fun isUnlocked(): Boolean = SystemClock.elapsedRealtime() < unlockedUntil
    private fun unlock() { unlockedUntil = SystemClock.elapsedRealtime() + UNLOCK_MS }

    /** إيقاف الوضع العائلي يتطلب الرمز. القائمة المستوردة تبقى محفوظة (غير فعّالة) حتى تمسحها. */
    fun disable(pin: String): Boolean {
        if (attempt(pin) != PinResult.OK) return false
        prefs.edit().putBoolean(KEY_ENABLED, false).remove(KEY_SALT).remove(KEY_HASH).apply()
        unlockedUntil = 0
        return true
    }

    fun changePin(oldPin: String, newPin: String): Boolean {
        if (!Pin.isValidFormat(newPin) || attempt(oldPin) != PinResult.OK) return false
        val salt = Pin.newSalt()
        prefs.edit().putString(KEY_SALT, salt).putString(KEY_HASH, Pin.hash(newPin, salt)).apply()
        return true
    }

    fun importHosts(newHosts: List<String>, done: (added: Int) -> Unit) {
        val before = hosts.size
        val merged = hosts + newHosts
        repo.addAll(newHosts) {
            hosts = merged.toHashSet()
            done(hosts.size - before)
        }
    }

    fun clearHosts(done: () -> Unit) {
        repo.clear {
            hosts = emptySet()
            done()
        }
    }

    private companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_SALT = "salt"
        const val KEY_HASH = "hash"
        const val UNLOCK_MS = 5 * 60 * 1000L
        const val LOCK_MS = 60 * 1000L
        const val MAX_FAILURES = 5
    }
}
