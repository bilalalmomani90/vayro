package com.vayro.browser.ui

import android.app.ActivityManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.vayro.browser.R
import com.vayro.browser.VayroApplication
import com.vayro.browser.core.HostUtil
import com.vayro.browser.core.UrlResolver
import com.vayro.browser.databinding.ActivityWebappBinding
import com.vayro.browser.engine.BrowserEngine
import com.vayro.browser.engine.PageTranslationState
import com.vayro.browser.engine.PermissionHandler
import com.vayro.browser.engine.SitePermission

/**
 * موقع يعمل كتطبيق: نافذة مستقلة في قائمة التطبيقات الأخيرة بلا شريط عنوان، تُفتح من اختصار على الشاشة الرئيسية.
 * تستعمل محرك فايرو نفسه (الكوكيز والحماية والتنزيلات والإضافات كما في المتصفح)، فتبقى حساباتك مسجَّلة.
 * الروابط إلى مواقع أخرى تُفتح في فايرو بدل أن تخرج هذه النافذة عن موقعها.
 */
class WebAppActivity : AppCompatActivity(), BrowserEngine.Listener, PermissionHandler {

    private lateinit var binding: ActivityWebappBinding
    private val app get() = application as VayroApplication
    private var engine: BrowserEngine? = null
    private var startUrl = ""
    private var currentUrl: String? = null
    private var canGoBack = false
    private var fullScreen = false
    private var crashes = 0
    private var customTitle: String? = null
    private val prompts = PromptDialogs(this) // يسجّل منتقي الملفات قبل بدء النشاط

    private var pendingAndroidResult: ((Boolean) -> Unit)? = null
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        pendingAndroidResult?.invoke(granted.values.all { it })
        pendingAndroidResult = null
    }

    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            when {
                fullScreen -> engine?.exitFullScreen()
                canGoBack -> engine?.goBack()
                else -> finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent?.data?.toString()
        if (url == null || !UrlResolver.isWebUrl(url)) {
            finish()
            return
        }
        startUrl = url
        customTitle = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
        binding = ActivityWebappBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val label = customTitle ?: HostUtil.hostOf(url).orEmpty()
        binding.webAppTitle.text = label
        setTaskDescription(ActivityManager.TaskDescription(label)) // اسم النافذة في التطبيقات الأخيرة
        onBackPressedDispatcher.addCallback(this, backCallback)
        binding.webBtnClose.setOnClickListener { finish() }
        binding.webBtnReload.setOnClickListener { engine?.reload() }
        binding.webBtnOpen.setOnClickListener { openInBrowser(currentUrl ?: startUrl) }
        start()
    }

    private fun start() {
        val e = app.createEngine(false)
        e.listener = this
        e.permissionHandler = this
        e.promptHandler = prompts
        e.attachTo(binding.webEngineContainer)
        e.loadUrl(startUrl)
        engine = e
    }

    /** يفتح الرابط في فايرو (نافذة المتصفح الرئيسية). */
    private fun openInBrowser(url: String) {
        startActivity(
            Intent(this, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse(url))
        )
    }

    private fun applyFullScreen(full: Boolean) {
        if (full == fullScreen) return
        fullScreen = full
        binding.webAppBar.visibility = if (full) View.GONE else View.VISIBLE
        val controller = WindowCompat.getInsetsController(window, binding.webRoot)
        if (full) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // ---- BrowserEngine.Listener ----

    override fun onUrlChanged(url: String) { currentUrl = url }

    override fun onTitleChanged(title: String) {
        if (customTitle == null) binding.webAppTitle.text = title
    }

    override fun onLoadingChanged(isLoading: Boolean) {
        binding.webProgress.visibility = if (isLoading) View.VISIBLE else View.INVISIBLE
    }

    override fun onProgressChanged(progress: Int) = binding.webProgress.setProgressCompat(progress, true)

    override fun onCanGoBackChanged(canGoBack: Boolean) { this.canGoBack = canGoBack }

    override fun onCanGoForwardChanged(canGoForward: Boolean) {}

    override fun onTranslationState(state: PageTranslationState) {}

    override fun onCrashed() {
        // انهارت عملية المحتوى: نعيد المحاولة مرتين ثم نغلق النافذة
        crashes++
        if (crashes > 2) {
            finish()
            return
        }
        engine?.release()
        binding.webEngineContainer.removeAllViews()
        start()
    }

    override fun onFullScreenChanged(fullScreen: Boolean) = applyFullScreen(fullScreen)

    override fun onOpenInNewTab(url: String) {
        if (WebAppLogic.stayInApp(startUrl, url)) engine?.loadUrl(url) else openInBrowser(url)
    }

    // ---- PermissionHandler: كاميرا وميكروفون وموقع للمواقع التي تحتاجها (اجتماعات، خرائط...) ----

    override fun requestSitePermission(host: String, kinds: Set<SitePermission>, result: (Boolean) -> Unit) {
        val names = kinds.joinToString(getString(R.string.perm_and)) {
            getString(
                when (it) {
                    SitePermission.CAMERA -> R.string.perm_camera
                    SitePermission.MICROPHONE -> R.string.perm_microphone
                    SitePermission.LOCATION -> R.string.perm_location
                }
            )
        }
        var answered = false // نضمن الرد مرة واحدة فقط
        fun answer(value: Boolean) {
            if (!answered) {
                answered = true
                result(value)
            }
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.perm_title, host, names))
            .setPositiveButton(R.string.perm_allow) { _, _ -> answer(true) }
            .setNegativeButton(R.string.perm_block) { _, _ -> answer(false) }
            .setOnCancelListener { answer(false) }
            .show()
    }

    override fun requestAndroidPermissions(permissions: List<String>, result: (Boolean) -> Unit) {
        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            result(true)
            return
        }
        pendingAndroidResult = result
        permissionLauncher.launch(missing.toTypedArray())
    }

    override fun onDestroy() {
        engine?.permissionHandler = null
        engine?.promptHandler = null
        engine?.release()
        super.onDestroy()
    }

    companion object {
        const val ACTION_OPEN = "com.vayro.browser.action.OPEN_WEB_APP"
        const val EXTRA_TITLE = "title"
    }
}
