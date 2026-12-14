package com.vayro.browser.engine

import com.vayro.browser.data.LoginRepository
import com.vayro.browser.passwords.LoginSettings
import com.vayro.browser.passwords.StoredLogin
import org.mozilla.geckoview.Autocomplete
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime

/** يربط مخزن الحسابات المشفّر بمحرك فايرو: جلب الحسابات للملء، وحفظ الجديد، وتسجيل الاستعمال. */
class GeckoPasswords(
    runtime: GeckoRuntime,
    private val repository: LoginRepository,
    private val settings: LoginSettings
) {

    init {
        runtime.setAutocompleteStorageDelegate(object : Autocomplete.StorageDelegate {

            override fun onLoginFetch(domain: String): GeckoResult<Array<Autocomplete.LoginEntry>>? {
                if (!settings.enabled) return GeckoResult.fromValue(emptyArray<Autocomplete.LoginEntry>())
                val result = GeckoResult<Array<Autocomplete.LoginEntry>>()
                repository.forDomain(domain) { logins -> result.complete(logins.map { toEntry(it) }.toTypedArray()) }
                return result
            }

            override fun onLoginSave(login: Autocomplete.LoginEntry) {
                if (!settings.enabled) return
                repository.save(
                    StoredLogin(
                        0, login.guid.orEmpty(), login.origin.orEmpty(), login.formActionOrigin, login.httpRealm,
                        login.username.orEmpty(), login.password.orEmpty()
                    )
                )
            }

            override fun onLoginUsed(login: Autocomplete.LoginEntry, usedFields: Int) {
                login.guid?.let { repository.markUsed(it) }
            }
        })
    }

    private fun toEntry(login: StoredLogin): Autocomplete.LoginEntry =
        Autocomplete.LoginEntry.Builder()
            .guid(login.guid)
            .origin(login.origin)
            .formActionOrigin(login.formActionOrigin)
            .httpRealm(login.httpRealm)
            .username(login.username)
            .password(login.password)
            .build()
}
