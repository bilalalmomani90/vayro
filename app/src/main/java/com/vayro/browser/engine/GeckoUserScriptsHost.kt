package com.vayro.browser.engine

import android.util.Log
import com.vayro.browser.extensions.ExtensionManager
import org.json.JSONObject
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

/**
 * إضافة التشغيل المدمجة: تقرأ إضافات المستخدم من التطبيق وتشغّلها في الصفحات.
 * عند أي تغيير نعطّلها ثم نفعّلها فتبدأ خلفيتها من جديد وتسجّل الإعداد الجديد.
 */
class GeckoUserScriptsHost(
    private val runtime: GeckoRuntime,
    private val manager: ExtensionManager
) : ExtensionManager.Host {

    private var extension: WebExtension? = null

    private val delegate = object : WebExtension.MessageDelegate {
        override fun onMessage(
            nativeApp: String,
            message: Any,
            sender: WebExtension.MessageSender
        ): GeckoResult<Any>? {
            val empty = GeckoResult.fromValue(JSONObject() as Any)
            val json = message as? JSONObject ?: return empty
            when (json.optString("type")) {
                "config" -> return GeckoResult.fromValue(manager.configJson() as Any)
                "log" -> manager.addLog(json.optLong("id"), json.optBoolean("ok"), json.optString("message"))
            }
            return empty
        }
    }

    init {
        runtime.webExtensionController.ensureBuiltIn(URI, ID).accept(
            { ext ->
                ext?.setMessageDelegate(delegate, NATIVE_APP)
                extension = ext
                if (manager.isLoaded) restart() // القائمة جاهزة قبل الإضافة: نسجّلها الآن
            },
            { error -> Log.w("VayroExtensions", "scripts host install failed", error) }
        )
    }

    override fun restart() {
        val ext = extension ?: return
        val controller = runtime.webExtensionController
        val source = WebExtensionController.EnableSource.APP
        controller.disable(ext, source).accept(
            { controller.enable(ext, source) },
            { controller.enable(ext, source) }
        )
    }

    private companion object {
        const val URI = "resource://android/assets/userscripts/"
        const val ID = "scripts@vayro.browser"
        const val NATIVE_APP = "browser"
    }
}
