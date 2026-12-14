package com.vayro.browser.engine

import android.net.Uri
import android.view.ViewGroup

/** حالة ترجمة الصفحة كما يبلّغها محرك الترجمة المحلي (داخل الجهاز). */
data class PageTranslationState(
    val detectedLanguage: String?, // لغة الصفحة المكتشفة (BCP 47)
    val canTranslate: Boolean,     // هل لغة الصفحة مدعومة للترجمة؟
    val isTranslated: Boolean,     // هل الصفحة مترجمة الآن؟
    val error: String?
)

/**
 * تنفّذها الواجهة لعرض نوافذ الصفحة: التنبيه والتأكيد وإدخال النص والقوائم المنسدلة واختيار الملفات
 * وسؤال مغادرة الصفحة وإعادة إرسال النموذج. بدونها تفشل مواقع كثيرة صامتةً.
 */
/** أنواع حقول التاريخ والوقت في الصفحة. */
enum class DateTimeKind { DATE, MONTH, WEEK, TIME, DATETIME_LOCAL }

interface PromptHandler {
    fun alert(message: String, onDone: () -> Unit)
    fun confirm(message: String, onResult: (Boolean) -> Unit)
    fun text(message: String, default: String, onResult: (String?) -> Unit)
    /** قائمة اختيار (select). النتيجة: فهارس المختار، أو null عند الإلغاء. */
    fun choose(labels: List<String>, multiple: Boolean, preselected: List<Boolean>, onResult: (List<Int>?) -> Unit)
    fun pickFiles(mimeTypes: List<String>, multiple: Boolean, onResult: (List<Uri>?) -> Unit)
    /** مصادقة HTTP: اسم مستخدم وكلمة مرور (أو كلمة المرور وحدها)؛ القيمتان null عند الإلغاء. */
    fun credentials(message: String, askUsername: Boolean, onResult: (String?, String?) -> Unit)
    fun pickDateTime(kind: DateTimeKind, current: String, min: String, max: String, onResult: (String?) -> Unit)
    /** محتوى مضمَّن يطلب استعمال كوكيز الموقع (تحتاجه بعض أنظمة الدخول الموحّد). */
    fun confirmStorageAccess(site: String, onResult: (Boolean) -> Unit)
    /** حفظ كلمة مرور بعد تسجيل دخول جديد: يعيد true بموافقة المستخدم. */
    fun confirmSaveLogin(site: String, username: String, onResult: (Boolean) -> Unit)
    /** عدة حسابات محفوظة لهذا الموقع: يعيد فهرس المختار أو null. */
    fun chooseLogin(site: String, usernames: List<String>, onResult: (Int?) -> Unit)
    /** موقع يطلب عرض إشعارات: يعيد true بموافقة المستخدم. */
    fun confirmSiteNotifications(site: String, onResult: (Boolean) -> Unit)
    fun confirmLeavePage(onResult: (Boolean) -> Unit)
    fun confirmResend(onResult: (Boolean) -> Unit)
}

/** أنواع أذونات المواقع التي تعالجها الواجهة. */
enum class SitePermission { CAMERA, MICROPHONE, LOCATION }

/** تنفذه الواجهة لعرض طلبات الأذونات للمستخدم (المحرك لا يعرف الحوارات). */
interface PermissionHandler {
    fun requestSitePermission(host: String, kinds: Set<SitePermission>, result: (Boolean) -> Unit)
    fun requestAndroidPermissions(permissions: List<String>, result: (Boolean) -> Unit)
}

/**
 * واجهة مجردة لمحرك تبويب واحد (جلسة واحدة). TabManager يملك محركاً لكل تبويب،
 * والواجهة لا تعرف GeckoView.
 */
interface BrowserEngine {

    interface Listener {
        fun onUrlChanged(url: String)
        fun onTitleChanged(title: String)
        fun onLoadingChanged(isLoading: Boolean)
        fun onProgressChanged(progress: Int)
        fun onCanGoBackChanged(canGoBack: Boolean)
        fun onCanGoForwardChanged(canGoForward: Boolean) // جديد (المرحلة 9)
        fun onTranslationState(state: PageTranslationState) // جديد (المرحلة 14): حالة الترجمة
        fun onCrashed() // جديد (المرحلة 13): انهارت عملية المحتوى أو قتلها النظام
        fun onFullScreenChanged(fullScreen: Boolean) // جديد (المرحلة 11): فيديو/محتوى بملء الشاشة
        fun onOpenInNewTab(url: String) // جديد (المرحلة 3): نافذة مسموحة تُفتح كتبويب
    }

    var listener: Listener?
    var permissionHandler: PermissionHandler? // جديد (المرحلة 4)
    var promptHandler: PromptHandler?

    fun attachTo(container: ViewGroup)
    fun detach()
    fun loadUrl(url: String)
    fun reload()
    fun goBack()
    fun goForward()
    fun exitFullScreen()

    /** إيقاف التحميل الجاري (يُستعمل عند كشف حلقة إعادة تحميل). */
    fun stopLoading()

    /** حالة الجلسة الكاملة (السجل ومواضع التمرير) كنص للحفظ، أو null. */
    fun saveState(): String?

    /** استعادة حالة محفوظة؛ false إن تعذّرت فيُحمَّل الرابط بدلها. */
    fun restoreState(state: String): Boolean

    /** وضع موقع سطح المكتب (وكيل مستخدم سطح المكتب + إطار عرض سطح المكتب). reload=false عند إنشاء الجلسة. */
    fun setDesktopMode(enabled: Boolean, reload: Boolean)

    /** حجم نموذج اللغة المطلوب بالبايت (0 = منزَّل بالفعل، null = الزوج غير مدعوم أو تعذر الفحص). */
    fun checkTranslationSize(from: String, to: String, done: (Long?) -> Unit)

    /** يترجم الصفحة الحالية محلياً؛ onDone(null) عند البدء بنجاح أو رسالة الخطأ. */
    fun translatePage(from: String, to: String, downloadModel: Boolean, onDone: (String?) -> Unit)

    fun restoreOriginalPage()

    /** جديد: تعطيل/تفعيل حماية التتبع لموقع هذه الجلسة الحالي (استثناء الموقع). */
    fun setProtectionException(enabled: Boolean)

    fun release()
}
