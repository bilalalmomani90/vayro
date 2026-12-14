package com.vayro.browser.engine

import com.vayro.browser.diagnostics.CrashLog
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

/** معلومات إضافة Firefox مثبَّتة (غير المدمجة). */
data class AddonInfo(
    val id: String,
    val name: String,
    val version: String,
    val enabled: Boolean,
    val permissions: List<String>,
    val origins: List<String>
)

/** تنفّذها الواجهة لعرض صلاحيات إضافة قيد التثبيت وأخذ موافقة المستخدم. */
interface AddonPromptHandler {
    fun confirmInstall(name: String, permissions: List<String>, origins: List<String>, onResult: (Boolean) -> Unit)
}

/**
 * إدارة إضافات Firefox الموقَّعة عبر GeckoView: تثبيت من رابط وتفعيل وإيقاف وحذف.
 * إضافات Chrome لا تعمل هنا. وأزرار الإضافات ونوافذها المنبثقة غير معروضة بعد، فالإضافات
 * التي تعمل في الخلفية أو تعدّل الصفحات هي التي تعمل.
 */
class GeckoAddons(private val runtime: GeckoRuntime) {

    var handler: AddonPromptHandler? = null

    private val controller get() = runtime.webExtensionController
    private var known: Map<String, WebExtension> = emptyMap()

    init {
        controller.setPromptDelegate(object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>
            ): GeckoResult<WebExtension.PermissionPromptResponse>? {
                val ui = handler
                    ?: return GeckoResult.fromValue(WebExtension.PermissionPromptResponse(false, false, false))
                val result = GeckoResult<WebExtension.PermissionPromptResponse>()
                val name = extension.metaData?.name ?: extension.id
                ui.confirmInstall(name, permissions.toList(), origins.toList()) { allowed ->
                    // لا نسمح بالتصفح الخاص ولا بجمع بيانات الاستخدام
                    result.complete(WebExtension.PermissionPromptResponse(allowed, false, false))
                }
                return result
            }
        })
    }

    private fun toInfo(ext: WebExtension) = AddonInfo(
        id = ext.id,
        name = ext.metaData?.name ?: ext.id,
        version = ext.metaData?.version.orEmpty(),
        enabled = ext.metaData?.enabled ?: false,
        permissions = ext.metaData?.requiredPermissions?.toList().orEmpty(),
        origins = ext.metaData?.requiredOrigins?.toList().orEmpty()
    )

    /** الإضافات المثبَّتة بيد المستخدم (دون المدمجة في التطبيق). */
    fun list(done: (List<AddonInfo>) -> Unit, onError: () -> Unit) {
        controller.list().accept(
            { list ->
                val items = list.orEmpty().filter { !it.isBuiltIn }
                known = items.associateBy { it.id }
                done(items.map { toInfo(it) })
            },
            { onError() }
        )
    }

    fun install(url: String, done: (Boolean) -> Unit) {
        controller.install(url).accept(
            { done(true) },
            { error ->
                CrashLog.note("addon install failed: " + error?.javaClass?.simpleName) // نوع الخطأ فقط
                done(false)
            }
        )
    }

    fun setEnabled(id: String, enabled: Boolean, done: (Boolean) -> Unit) {
        val ext = known[id] ?: return done(false)
        val source = WebExtensionController.EnableSource.USER
        val result = if (enabled) controller.enable(ext, source) else controller.disable(ext, source)
        result.accept({ done(true) }, { done(false) })
    }

    fun uninstall(id: String, done: (Boolean) -> Unit) {
        val ext = known[id] ?: return done(false)
        controller.uninstall(ext).accept({ done(true) }, { done(false) })
    }
}
