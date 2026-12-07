package com.vayro.browser.ui

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.vayro.browser.R
import com.vayro.browser.VayroApplication
import com.vayro.browser.databinding.SheetAddonsBinding
import com.vayro.browser.engine.AddonInfo
import com.vayro.browser.engine.AddonPromptHandler
import com.vayro.browser.extensions.AddonLinks

/**
 * إضافات Firefox: تثبيت من رابط (صفحة الإضافة في addons.mozilla.org أو ملف xpi مباشر)،
 * مع نافذة صلاحيات قبل التثبيت، وتفعيل بالضغط، وحذف.
 */
class AddonsBottomSheet : BottomSheetDialogFragment(), AddonPromptHandler {

    private var _binding: SheetAddonsBinding? = null
    private val binding get() = _binding!!
    private val app get() = requireActivity().application as VayroApplication
    private var items: List<AddonInfo> = emptyList()
    private lateinit var adapter: RowAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetAddonsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = RowAdapter(
            actionIcon = R.drawable.ic_delete,
            actionDescription = R.string.dl_action_delete,
            onClick = { row -> items.getOrNull(row.id.toInt())?.let { toggle(it) } },
            onAction = { row -> items.getOrNull(row.id.toInt())?.let { confirmUninstall(it) } }
        )
        binding.addonList.layoutManager = LinearLayoutManager(requireContext())
        binding.addonList.adapter = adapter
        binding.addonInstall.setOnClickListener { showInstallDialog() }
    }

    override fun onStart() {
        super.onStart()
        app.addons.handler = this // نافذة الصلاحيات تظهر من هذه الورقة ما دامت مفتوحة
        refresh()
    }

    override fun onStop() {
        if (app.addons.handler === this) app.addons.handler = null
        super.onStop()
    }

    private fun refresh() {
        app.addons.list(
            { list ->
                items = list
                _binding?.let {
                    adapter.submit(
                        list.mapIndexed { index, addon ->
                            val state = getString(if (addon.enabled) R.string.addon_enabled else R.string.addon_disabled)
                            val count = addon.permissions.size + addon.origins.size
                            Row(index.toLong(), addon.name + " · " + addon.version, state + " · " + getString(R.string.addon_perm_count, count))
                        }
                    )
                    it.addonEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                }
            },
            { _binding?.let { toast(R.string.addon_list_failed) } }
        )
    }

    private fun toast(res: Int) = Toast.makeText(requireContext().applicationContext, res, Toast.LENGTH_SHORT).show()

    private fun toggle(addon: AddonInfo) {
        app.addons.setEnabled(addon.id, !addon.enabled) { ok ->
            if (!ok && _binding != null) toast(R.string.addon_failed)
            if (_binding != null) refresh()
        }
    }

    private fun confirmUninstall(addon: AddonInfo) {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(getString(R.string.confirm_delete_named, addon.name))
            .setPositiveButton(R.string.dl_action_delete) { _, _ ->
                app.addons.uninstall(addon.id) { ok ->
                    if (_binding != null) {
                        if (!ok) toast(R.string.addon_failed)
                        refresh()
                    }
                }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun showInstallDialog() {
        val ctx = requireContext()
        val input = EditText(ctx).apply {
            setHint(R.string.addon_link_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine()
            textDirection = View.TEXT_DIRECTION_LTR
        }
        val pad = (24 * resources.displayMetrics.density).toInt()
        val holder = FrameLayout(ctx).apply { setPadding(pad, pad / 3, pad, 0); addView(input) }
        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.addon_install)
            .setMessage(R.string.addon_install_help)
            .setView(holder)
            .setPositiveButton(R.string.addon_install_go, null)
            .setNegativeButton(R.string.action_cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val url = AddonLinks.toInstallUrl(input.text.toString())
                if (url == null) {
                    toast(R.string.addon_bad_link)
                    return@setOnClickListener
                }
                dialog.dismiss()
                val appCtx = ctx.applicationContext
                Toast.makeText(appCtx, R.string.addon_installing, Toast.LENGTH_SHORT).show()
                app.addons.install(url) { ok ->
                    Toast.makeText(appCtx, if (ok) R.string.addon_installed else R.string.addon_install_failed, Toast.LENGTH_LONG).show()
                    if (_binding != null) refresh()
                }
            }
        }
        dialog.show()
    }

    // ---- AddonPromptHandler: صلاحيات الإضافة قبل التثبيت ----

    override fun confirmInstall(name: String, permissions: List<String>, origins: List<String>, onResult: (Boolean) -> Unit) {
        if (!isAdded) {
            onResult(false)
            return
        }
        val lines = mutableListOf<String>()
        permissions.forEach { lines.add("• " + permissionLabel(it)) }
        if (origins.isNotEmpty()) {
            val all = origins.any { it == "<all_urls>" || it.startsWith("*://*/") }
            lines.add(
                "• " + if (all) getString(R.string.addon_origins_all)
                else getString(R.string.addon_origins_some, origins.take(5).joinToString(", "))
            )
        }
        if (lines.isEmpty()) lines.add(getString(R.string.addon_no_permissions))
        var allowed = false
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.addon_install_title, name))
            .setMessage(getString(R.string.addon_install_msg) + "\n\n" + lines.joinToString("\n"))
            .setPositiveButton(R.string.addon_install_go) { _, _ -> allowed = true }
            .setNegativeButton(R.string.action_cancel, null)
            .setOnDismissListener { onResult(allowed) }
            .show()
    }

    private fun permissionLabel(permission: String): String {
        val res = when (permission) {
            "tabs" -> R.string.addon_perm_tabs
            "storage" -> R.string.addon_perm_storage
            "webRequest", "webRequestBlocking" -> R.string.addon_perm_web_request
            "cookies" -> R.string.addon_perm_cookies
            "history" -> R.string.addon_perm_history
            "bookmarks" -> R.string.addon_perm_bookmarks
            "downloads" -> R.string.addon_perm_downloads
            "notifications" -> R.string.addon_perm_notifications
            "clipboardRead" -> R.string.addon_perm_clipboard_read
            "clipboardWrite" -> R.string.addon_perm_clipboard_write
            "contextMenus", "menus" -> R.string.addon_perm_menus
            "webNavigation" -> R.string.addon_perm_web_navigation
            "nativeMessaging" -> R.string.addon_perm_native
            "geolocation" -> R.string.addon_perm_geolocation
            "activeTab" -> R.string.addon_perm_active_tab
            "scripting" -> R.string.addon_perm_scripting
            else -> return permission // اسم غير معروف: نعرضه كما هو
        }
        return getString(res)
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
