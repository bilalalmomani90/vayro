package com.vayro.browser.engine

import android.annotation.SuppressLint
import android.os.SystemClock
import android.webkit.URLUtil
import android.view.MotionEvent
import android.view.ViewGroup
import com.vayro.browser.core.BlockReason
import com.vayro.browser.core.HostUtil
import com.vayro.browser.diagnostics.CrashLog
import com.vayro.browser.downloads.DownloadCenter
import com.vayro.browser.downloads.DownloadRequest
import com.vayro.browser.protection.ProtectionManager
import com.vayro.browser.passwords.LoginMatch
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.Autocomplete
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.TranslationsController
import org.mozilla.geckoview.WebResponse

/** تنفيذ BrowserEngine باستخدام GeckoView؛ كل كائن = جلسة = تبويب واحد. */
class GeckoBrowserEngine(
    private val runtime: GeckoRuntime,
    private val protection: ProtectionManager,
    private val downloads: DownloadCenter,
    private val isPrivate: Boolean, // جديد (المرحلة 10): جلسة خاصة بكوكيز معزولة
    private val blockAutoplay: () -> Boolean // وضع توفير البيانات يمنع التشغيل التلقائي
) : BrowserEngine {

    override var listener: BrowserEngine.Listener? = null
    override var permissionHandler: PermissionHandler? = null
    override var promptHandler: PromptHandler? = null

    private val session = GeckoSession(GeckoSessionSettings.Builder().usePrivateMode(isPrivate).build())
    private var geckoView: GeckoView? = null

    // رابط الصفحة الحالي (لقرارات الحماية) وآخر لمسة للمستخدم (لتمييز النوافذ/التحويلات التلقائية)
    private var currentUrl: String? = null
    private var lastState: GeckoSession.SessionState? = null // آخر حالة جلسة أبلغ بها المحرك

    // أذونات الصفحة الحالية: منها إذن حماية التتبع الذي يُستخدم كاستثناء للموقع
    private var pagePermissions: List<GeckoSession.PermissionDelegate.ContentPermission> = emptyList()
    private var lastTouchAt = 0L
    // لا نسجل الحجب في سجل التقارير أثناء التصفح الخاص
    private fun reportBlock(reason: BlockReason, blockedUrl: String, pageUrl: String?) {
        if (!isPrivate) protection.report(reason, blockedUrl, pageUrl)
    }

    private fun recentTouch(windowMs: Long = TOUCH_WINDOW_MS) = SystemClock.uptimeMillis() - lastTouchAt <= windowMs

    init {
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onSessionStateChange(session: GeckoSession, sessionState: GeckoSession.SessionState) {
                lastState = sessionState // نخزّن الكائن فقط، والتسلسل يتم عند الحفظ
            }

            override fun onPageStart(session: GeckoSession, url: String) {
                listener?.onLoadingChanged(true)
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                listener?.onLoadingChanged(false)
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                listener?.onProgressChanged(progress)
            }
        }

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: List<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                pagePermissions = perms
                url?.let {
                    currentUrl = it
                    listener?.onUrlChanged(it)
                }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                listener?.onCanGoBackChanged(canGoBack)
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                listener?.onCanGoForwardChanged(canGoForward)
            }

            // منع التحويلات التلقائية المريبة (أقصى حماية فقط)
            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny>? {
                if (request.target != GeckoSession.NavigationDelegate.TARGET_WINDOW_CURRENT) return null
                val url = request.uri
                if (protection.isTempAllowed(url)) return null // سماح مؤقت من المستخدم
                // موقع في قائمة المحظورات التي أنشأها المستخدم
                if (protection.isUrlBlocked(url)) {
                    reportBlock(BlockReason.BLOCKED, url, currentUrl)
                    protection.listener?.onSiteBlocked(url)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                val blocked = protection.shouldBlockRedirect(
                    currentUrl, url, request.isDirectNavigation, request.isRedirect, recentTouch()
                )
                if (!blocked) return null
                reportBlock(BlockReason.REDIRECT, url, currentUrl)
                protection.listener?.onRedirectBlocked(url)
                return GeckoResult.fromValue(AllowOrDeny.DENY)
            }

            // نافذة جديدة (window.open / target=_blank): نفتحها كتبويب أو نحجبها
            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                if (protection.popupAllowed(currentUrl, recentTouch())) {
                    listener?.onOpenInNewTab(uri)
                } else {
                    reportBlock(BlockReason.POPUP, uri, currentUrl)
                    protection.listener?.onPopupBlocked(uri)
                }
                return null // نمنع نافذة Gecko؛ التبويب يُفتح عبر TabManager (بدون window.opener)
            }
        }

        // نوافذ منبثقة حجبها Gecko لأنها لم تتبع لمسة: نحجبها ونسجلها
        session.promptDelegate = object : GeckoSession.PromptDelegate {
            // تنبيه alert: نعرضه ثم نغلقه
            override fun onAlertPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.AlertPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val handler = promptHandler ?: return GeckoResult.fromValue(prompt.dismiss())
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                handler.alert(prompt.message.orEmpty()) { result.complete(prompt.dismiss()) }
                return result
            }

            // تأكيد confirm: موافق أو إلغاء
            override fun onButtonPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ButtonPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val handler = promptHandler ?: return GeckoResult.fromValue(prompt.dismiss())
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                handler.confirm(prompt.message.orEmpty()) { ok ->
                    result.complete(
                        prompt.confirm(
                            if (ok) GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE
                            else GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE
                        )
                    )
                }
                return result
            }

            // إدخال نص prompt
            override fun onTextPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.TextPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val handler = promptHandler ?: return GeckoResult.fromValue(prompt.dismiss())
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                handler.text(prompt.message.orEmpty(), prompt.defaultValue.orEmpty()) { value ->
                    result.complete(if (value == null) prompt.dismiss() else prompt.confirm(value))
                }
                return result
            }

            // القوائم المنسدلة select: بدونها لا تظهر خيارات القوائم في المواقع
            override fun onChoicePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ChoicePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val handler = promptHandler ?: return GeckoResult.fromValue(prompt.dismiss())
                val items = leaves(prompt.choices)
                if (items.isEmpty()) return GeckoResult.fromValue(prompt.dismiss())
                val multiple = prompt.type == GeckoSession.PromptDelegate.ChoicePrompt.Type.MULTIPLE
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                handler.choose(items.map { it.label.orEmpty() }, multiple, items.map { it.selected }) { picked ->
                    result.complete(
                        when {
                            picked.isNullOrEmpty() -> prompt.dismiss()
                            multiple -> prompt.confirm(picked.map { items[it].id }.toTypedArray())
                            else -> prompt.confirm(items[picked.first()].id)
                        }
                    )
                }
                return result
            }

            // اختيار ملفات للرفع <input type=file>
            override fun onFilePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.FilePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val handler = promptHandler ?: return GeckoResult.fromValue(prompt.dismiss())
                val context = geckoView?.context ?: return GeckoResult.fromValue(prompt.dismiss())
                val multiple = prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE
                val mimes = prompt.mimeTypes?.toList().orEmpty().filter { it.contains('/') }
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                handler.pickFiles(mimes, multiple) { uris ->
                    result.complete(
                        when {
                            uris.isNullOrEmpty() -> prompt.dismiss()
                            multiple -> prompt.confirm(context, uris.toTypedArray())
                            else -> prompt.confirm(context, uris.first())
                        }
                    )
                }
                return result
            }

            // بعد تسجيل دخول: هل تحفظ كلمة المرور؟
            override fun onLoginSave(
                session: GeckoSession,
                request: GeckoSession.PromptDelegate.AutocompleteRequest<Autocomplete.LoginSaveOption>
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val handler = promptHandler ?: return GeckoResult.fromValue(request.dismiss())
                val option = request.options.firstOrNull() ?: return GeckoResult.fromValue(request.dismiss())
                val entry = option.value
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                handler.confirmSaveLogin(LoginMatch.host(entry.origin.orEmpty()), entry.username.orEmpty()) { save ->
                    result.complete(if (save) request.confirm(option) else request.dismiss())
                }
                return result
            }

            // أكثر من حساب محفوظ لهذا الموقع: يختار المستخدم أيها يملأ
            override fun onLoginSelect(
                session: GeckoSession,
                request: GeckoSession.PromptDelegate.AutocompleteRequest<Autocomplete.LoginSelectOption>
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val handler = promptHandler ?: return GeckoResult.fromValue(request.dismiss())
                val options = request.options
                if (options.isEmpty()) return GeckoResult.fromValue(request.dismiss())
                val site = LoginMatch.host(options[0].value.origin.orEmpty())
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                handler.chooseLogin(site, options.map { it.value.username.orEmpty() }) { index ->
                    result.complete(if (index == null) request.dismiss() else request.confirm(options[index]))
                }
                return result
            }

            // مصادقة HTTP (نافذة اسم المستخدم وكلمة المرور من الخادم)
            override fun onAuthPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.AuthPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val handler = promptHandler ?: return GeckoResult.fromValue(prompt.dismiss())
                val onlyPassword = (prompt.authOptions.flags and
                    GeckoSession.PromptDelegate.AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD) != 0
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                handler.credentials(prompt.message.orEmpty(), !onlyPassword) { user, password ->
                    result.complete(
                        when {
                            password == null -> prompt.dismiss()
                            onlyPassword -> prompt.confirm(password)
                            else -> prompt.confirm(user.orEmpty(), password)
                        }
                    )
                }
                return result
            }

            // حقول التاريخ والوقت
            override fun onDateTimePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.DateTimePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val handler = promptHandler ?: return GeckoResult.fromValue(prompt.dismiss())
                val kind = when (prompt.type) {
                    GeckoSession.PromptDelegate.DateTimePrompt.Type.DATE -> DateTimeKind.DATE
                    GeckoSession.PromptDelegate.DateTimePrompt.Type.MONTH -> DateTimeKind.MONTH
                    GeckoSession.PromptDelegate.DateTimePrompt.Type.WEEK -> DateTimeKind.WEEK
                    GeckoSession.PromptDelegate.DateTimePrompt.Type.TIME -> DateTimeKind.TIME
                    GeckoSession.PromptDelegate.DateTimePrompt.Type.DATETIME_LOCAL -> DateTimeKind.DATETIME_LOCAL
                    else -> return GeckoResult.fromValue(prompt.dismiss())
                }
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                handler.pickDateTime(
                    kind, prompt.defaultValue.orEmpty(), prompt.minValue.orEmpty(), prompt.maxValue.orEmpty()
                ) { value ->
                    result.complete(if (value == null) prompt.dismiss() else prompt.confirm(value))
                }
                return result
            }

            // مغادرة صفحة فيها تغييرات غير محفوظة
            override fun onBeforeUnloadPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.BeforeUnloadPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val handler = promptHandler ?: return GeckoResult.fromValue(prompt.confirm(AllowOrDeny.ALLOW))
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                handler.confirmLeavePage { leave ->
                    result.complete(prompt.confirm(if (leave) AllowOrDeny.ALLOW else AllowOrDeny.DENY))
                }
                return result
            }

            // إعادة تحميل صفحة نتجت عن إرسال نموذج: يجب سؤال المستخدم قبل إعادة الإرسال
            override fun onRepostConfirmPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.RepostConfirmPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                val handler = promptHandler ?: return GeckoResult.fromValue(prompt.confirm(AllowOrDeny.DENY))
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                handler.confirmResend { ok ->
                    result.complete(prompt.confirm(if (ok) AllowOrDeny.ALLOW else AllowOrDeny.DENY))
                }
                return result
            }

            override fun onPopupPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.PopupPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? {
                if (protection.popupExplicitlyAllowed(currentUrl)) {
                    return GeckoResult.fromValue(prompt.confirm(AllowOrDeny.ALLOW))
                }
                val target = prompt.targetUri ?: ""
                reportBlock(BlockReason.POPUP, target, currentUrl)
                protection.listener?.onPopupBlocked(target)
                return GeckoResult.fromValue(prompt.confirm(AllowOrDeny.DENY))
            }
        }

        // حجب الإعلانات والمتتبعات عبر حماية التتبع في Gecko، وتسجيل كل حجب فعلي
        session.contentBlockingDelegate = object : ContentBlocking.Delegate {
            override fun onContentBlocked(session: GeckoSession, event: ContentBlocking.BlockEvent) {
                if (!event.isBlocking) return
                val category = event.antiTrackingCategory
                val reason = when {
                    category and ContentBlocking.AntiTracking.AD != 0 -> BlockReason.AD
                    category != 0 -> BlockReason.TRACKER
                    else -> return
                }
                reportBlock(reason, event.uri, currentUrl)
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                listener?.onTitleChanged(title.orEmpty())
            }

            // جديد (المرحلة 13): عملية المحتوى انهارت أو قُتلت لقلة الذاكرة؛ الجلسة لم تعد صالحة
            override fun onCrash(session: GeckoSession) {
                CrashLog.note("Content process crashed")
                listener?.onCrashed()
            }

            override fun onKill(session: GeckoSession) {
                CrashLog.note("Content process killed by the system")
                listener?.onCrashed()
            }

            // جديد (المرحلة 11): الصفحة تطلب ملء الشاشة (زر ملء الشاشة في مشغل الفيديو)
            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                listener?.onFullScreenChanged(fullScreen)
            }

            // جديد (المرحلة 5): ملف لا يستطيع المحرك عرضه = تنزيل؛ نمرره لمركز التنزيلات
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val headers = response.headers
                fun header(name: String) = headers.entries.firstOrNull { it.key.equals(name, true) }?.value
                val mime = header("content-type")?.substringBefore(';')?.trim().orEmpty()
                val name = URLUtil.guessFileName(response.uri, header("content-disposition"), mime.ifBlank { null })
// نمرّر مجرى بيانات المحرك نفسه: هو المصدر الوحيد للروابط blob: و data: وردود النماذج
                val request = DownloadRequest(
                    response.uri, name, mime, header("content-length")?.toLongOrNull() ?: -1L, currentUrl, response.body
                )
                // تنزيل لم يسبقه لمس خلال 15 ثانية (قد يتأخر الخادم) يُحجب في المتقدم والأقصى
                if (protection.shouldBlockAutoDownload(currentUrl, recentTouch(DOWNLOAD_TOUCH_WINDOW_MS))) {
                    reportBlock(BlockReason.DOWNLOAD, request.url, currentUrl)
                    try { request.body?.close() } catch (_: Exception) {}
                    protection.listener?.onDownloadBlocked(request.copy(body = null))
                    return
                }
                downloads.request(request)
            }
        }

        // الأذونات: الكاميرا والميكروفون والموقع تمر عبر حوار صريح؛ الإشعارات تُرفض (غير مدعومة بعد)
        session.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<out String>?,
                callback: GeckoSession.PermissionDelegate.Callback
            ) {
                val handler = permissionHandler
                if (handler == null || permissions == null) {
                    callback.reject()
                    return
                }
                handler.requestAndroidPermissions(permissions.toList()) { ok ->
                    if (ok) callback.grant() else callback.reject()
                }
            }

            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int>? {
                val result = GeckoResult<Int>()
                when (perm.permission) {
                    GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> {
                        val handler = permissionHandler
                        if (handler == null) {
                            result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                        } else {
                            val host = HostUtil.hostOf(perm.uri) ?: perm.uri
                            handler.requestSitePermission(host, setOf(SitePermission.LOCATION)) { allowed ->
                                result.complete(
                                    if (allowed) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                                    else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                                )
                            }
                        }
                    }
                    // إشعارات الموقع: نسأل المستخدم بدل الرفض الصامت
                    GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> {
                        val handler = promptHandler
                        if (handler == null) {
                            result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                        } else {
                            handler.confirmSiteNotifications(HostUtil.hostOf(perm.uri) ?: perm.uri) { allowed ->
                                result.complete(
                                    if (allowed) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                                    else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                                )
                            }
                        }
                    }
                    // وصول محتوى مضمَّن لكوكيز الموقع (الدخول الموحّد): نسأل المستخدم بدل الرفض الصامت
                    GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS -> {
                        val handler = promptHandler
                        if (handler == null) {
                            result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                        } else {
                            handler.confirmStorageAccess(HostUtil.hostOf(perm.uri) ?: perm.uri) { allowed ->
                                result.complete(
                                    if (allowed) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                                    else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                                )
                            }
                        }
                    }
                    // التشغيل التلقائي: يُمنع (مسموع وصامت) عند تفعيل توفير البيانات
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE ->
                        result.complete(
                            if (blockAutoplay()) GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                            else GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                        )
                    else -> return null // بقية الأنواع على سلوك Gecko الافتراضي
                }
                return result
            }

            override fun onMediaPermissionRequest(
                session: GeckoSession,
                uri: String,
                video: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
                audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
                callback: GeckoSession.PermissionDelegate.MediaCallback
            ) {
                val handler = permissionHandler
                val kinds = mutableSetOf<SitePermission>()
                if (!video.isNullOrEmpty()) kinds.add(SitePermission.CAMERA)
                if (!audio.isNullOrEmpty()) kinds.add(SitePermission.MICROPHONE)
                if (handler == null || kinds.isEmpty()) {
                    callback.reject()
                    return
                }
                handler.requestSitePermission(HostUtil.hostOf(uri) ?: uri, kinds) { allowed ->
                    if (allowed) callback.grant(video?.firstOrNull(), audio?.firstOrNull()) else callback.reject()
                }
            }
        }

        // جديد (المرحلة 14): الترجمة المحلية. نص الصفحة يُترجَم داخل الجهاز ولا يُرسل لأي خادم
        session.setTranslationsSessionDelegate(object : TranslationsController.SessionTranslation.Delegate {
            override fun onTranslationStateChange(
                session: GeckoSession,
                translationState: TranslationsController.SessionTranslation.TranslationState?
            ) {
                val detected = translationState?.detectedLanguages
                val translated = translationState != null &&
                    translationState.requestedTranslationPair != null &&
                    translationState.error == null &&
                    translationState.hasVisibleChange
                listener?.onTranslationState(
                    PageTranslationState(
                        detectedLanguage = detected?.docLangTag,
                        canTranslate = detected?.isDocLangTagSupported == true,
                        isTranslated = translated,
                        error = translationState?.error
                    )
                )
            }
        })

        session.open(runtime)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun attachTo(container: ViewGroup) {
        detach()
        val view = GeckoView(container.context)
        // نسجل وقت آخر لمسة دون استهلاك الحدث (نعيد false)
        view.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) lastTouchAt = SystemClock.uptimeMillis()
            false
        }
        view.setSession(session)
        container.addView(
            view,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        geckoView = view
        session.setActive(true)
    }

    override fun detach() {
        val view = geckoView ?: return
        (view.parent as? ViewGroup)?.removeView(view)
        view.releaseSession()
        geckoView = null
        session.setActive(false)
    }

    override fun loadUrl(url: String) = session.loadUri(url)

    override fun reload() = session.reload()

    override fun goBack() = session.goBack()

    override fun goForward() = session.goForward()

    override fun exitFullScreen() = session.exitFullScreen()

    override fun stopLoading() = session.stop()

    override fun saveState(): String? = lastState?.toString()?.takeIf { it.length <= MAX_STATE_CHARS }

    override fun restoreState(state: String): Boolean {
        val parsed = GeckoSession.SessionState.fromString(state) ?: return false
        session.restoreState(parsed)
        return true
    }

    /** عناصر القائمة القابلة للاختيار فقط (نفرد المجموعات ونتجاهل الفواصل والمعطّل). */
    private fun leaves(
        choices: Array<GeckoSession.PromptDelegate.ChoicePrompt.Choice>?
    ): List<GeckoSession.PromptDelegate.ChoicePrompt.Choice> =
        choices.orEmpty().flatMap { c ->
            val sub = c.items
            when {
                sub != null -> leaves(sub)
                c.separator || c.disabled -> emptyList()
                else -> listOf(c)
            }
        }

    override fun setDesktopMode(enabled: Boolean, reload: Boolean) {
        val settings = session.settings
        settings.setUserAgentMode(
            if (enabled) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        )
        settings.setViewportMode( // عرض الصفحة بعرض 980 بكسل كما في متصفح سطح المكتب
            if (enabled) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        )
        if (reload) session.reload()
    }

    override fun checkTranslationSize(from: String, to: String, done: (Long?) -> Unit) {
        TranslationsController.RuntimeTranslation.checkPairDownloadSize(from, to)
            .accept({ size -> done(size) }, { done(null) })
    }

    override fun translatePage(from: String, to: String, downloadModel: Boolean, onDone: (String?) -> Unit) {
        val translation = session.sessionTranslation
        if (translation == null) {
            onDone("translation engine unavailable")
            return
        }
        val options = TranslationsController.SessionTranslation.TranslationOptions.Builder()
            .downloadModel(downloadModel)
            .build()
        translation.translate(from, to, options)
            .accept({ onDone(null) }, { error -> onDone(error?.message ?: "translation failed") })
    }

    override fun restoreOriginalPage() {
        session.sessionTranslation?.restoreOriginalPage()
    }

    // الاستثناء يُحفظ الآن كإذن PERMISSION_TRACKING (ALLOW = السماح للمتتبعات = حماية مطفأة لهذا الموقع)
    // لأن ContentBlockingController.addException/removeException أُزيلت من GeckoView
    override fun setProtectionException(enabled: Boolean) {
        val permission = pagePermissions.firstOrNull {
            it.permission == GeckoSession.PermissionDelegate.PERMISSION_TRACKING
        } ?: return // لا صفحة محمّلة بعد
        runtime.storageController.setPermission(
            permission,
            if (enabled) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
            else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
        )
    }

    override fun release() {
        geckoView?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.releaseSession()
        }
        geckoView = null
        session.close()
    }

    private companion object {
        const val TOUCH_WINDOW_MS = 1500L
        const val DOWNLOAD_TOUCH_WINDOW_MS = 15_000L
        const val MAX_STATE_CHARS = 150_000 // حد حجم الحالة المحفوظة لكل تبويب
    }
}
