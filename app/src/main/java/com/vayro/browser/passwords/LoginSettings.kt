package com.vayro.browser.passwords

import android.content.Context

/** هل يعرض فايرو حفظ كلمات المرور وملأها؟ (مفعّل افتراضياً) */
class LoginSettings(context: Context) {
    private val prefs = context.getSharedPreferences("vayro_logins", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    private companion object {
        const val KEY_ENABLED = "enabled"
    }
}
