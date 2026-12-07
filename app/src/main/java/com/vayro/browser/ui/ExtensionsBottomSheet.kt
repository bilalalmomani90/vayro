package com.vayro.browser.ui

import android.content.DialogInterface
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.vayro.browser.R
import com.vayro.browser.VayroApplication
import com.vayro.browser.core.HostUtil
import com.vayro.browser.databinding.DialogScriptEditorBinding
import com.vayro.browser.databinding.SheetExtensionsBinding
import com.vayro.browser.extensions.MatchPattern
import com.vayro.browser.extensions.RiskFlag
import com.vayro.browser.extensions.RunAt
import com.vayro.browser.extensions.ScriptCodec
import com.vayro.browser.extensions.ScriptRisk
import com.vayro.browser.extensions.Templates
import com.vayro.browser.extensions.UserScript

/**
 * إدارة إضافات المستخدم: إنشاء من قالب (بلا كود) أو بالكود، تفعيل، تعديل، مشاركة، استيراد، وسجل التنفيذ.
 * كل تفعيل يمر بفحص صلاحيات تقديري يُعرض للمستخدم قبل الموافقة.
 */
class ExtensionsBottomSheet : BottomSheetDialogFragment() {

    private var _binding: SheetExtensionsBinding? = null
    private val binding get() = _binding!!
    private val app get() = requireActivity().application as VayroApplication
    private val manager get() = app.extensions
    private lateinit var adapter: ScriptAdapter
    private val observer: () -> Unit = { if (_binding != null) render() }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetExtensionsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = ScriptAdapter(::onToggle, { showEditor(it) }, ::share, ::confirmDelete)
        binding.extList.layoutManager = LinearLayoutManager(requireContext())
        binding.extList.itemAnimator = null
        binding.extList.adapter = adapter
        binding.templateButton.setOnClickListener { showTemplatePicker() }
        binding.codeButton.setOnClickListener { showEditor(null) }
        binding.importButton.setOnClickListener { showImport() }
        binding.logButton.setOnClickListener { showLog() }
        binding.addonsButton.setOnClickListener {
            val fm = requireActivity().supportFragmentManager
            dismiss()
            AddonsBottomSheet().show(fm, "addons")
        }
    }

    override fun onStart() {
        super.onStart()
        manager.addObserver(observer)
        render()
    }

    override fun onStop() {
        manager.removeObserver(observer)
        super.onStop()
    }

    private fun render() {
        val list = manager.all()
        adapter.submitList(list)
        binding.extEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun toast(@StringRes res: Int) = Toast.makeText(requireContext(), res, Toast.LENGTH_SHORT).show()
    private fun toast(text: String) = Toast.makeText(requireContext(), text, Toast.LENGTH_LONG).show()

    // ---------- تفعيل وحذف ومشاركة ----------

    private fun onToggle(script: UserScript, enabled: Boolean) {
        if (!enabled) {
            manager.setEnabled(script.id, false)
            return
        }
        confirmRisks(
            ScriptRisk.assess(script.matches, script.js),
            onConfirm = { manager.setEnabled(script.id, true) },
            onCancel = { adapter.notifyDataSetChanged() } // نعيد المفتاح لحالته
        )
    }

    private fun confirmDelete(script: UserScript) {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(getString(R.string.confirm_delete_named, script.name))
            .setPositiveButton(R.string.dl_action_delete) { _, _ -> manager.delete(script.id) }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun share(script: UserScript) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, script.name)
            putExtra(Intent.EXTRA_TEXT, ScriptCodec.encode(script))
        }
        startActivity(Intent.createChooser(send, getString(R.string.ext_share)))
    }

    /** فحص الصلاحيات: إن وُجدت ملاحظات تُعرض قبل التفعيل، والمستخدم يقرر. */
    private fun confirmRisks(flags: Set<RiskFlag>, onConfirm: () -> Unit, onCancel: () -> Unit = {}) {
        if (flags.isEmpty()) {
            onConfirm()
            return
        }
        val text = flags.joinToString("\n") { "• " + getString(riskText(it)) }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.ext_risk_title)
            .setMessage(text)
            .setPositiveButton(R.string.ext_enable_anyway) { _, _ -> onConfirm() }
            .setNegativeButton(R.string.action_cancel) { _, _ -> onCancel() }
            .setOnCancelListener { onCancel() }
            .show()
    }

    private fun riskText(flag: RiskFlag) = when (flag) {
        RiskFlag.ALL_SITES -> R.string.risk_all_sites
        RiskFlag.NETWORK -> R.string.risk_network
        RiskFlag.COOKIES -> R.string.risk_cookies
        RiskFlag.EVAL -> R.string.risk_eval
        RiskFlag.PASSWORD -> R.string.risk_password
        RiskFlag.EXTERNAL -> R.string.risk_external
    }

    // ---------- نموذج الحوار: لا يُغلق عند خطأ في المدخلات ----------

    private fun showForm(@StringRes title: Int, content: View, @StringRes neutral: Int? = null, onSave: (reload: Boolean) -> Boolean) {
        val builder = MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setView(content)
            .setPositiveButton(R.string.action_save, null)
            .setNegativeButton(R.string.action_cancel, null)
        if (neutral != null) builder.setNeutralButton(neutral, null)
        val dialog = builder.create()
        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener { if (onSave(false)) dialog.dismiss() }
            if (neutral != null) {
                dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener { if (onSave(true)) dialog.dismiss() }
            }
        }
        dialog.show()
    }

    private fun afterSave(reload: Boolean) {
        toast(R.string.ext_saved)
        if (reload) {
            // نمهل الإضافة لحظة لتسجّل التغيير ثم نعيد تحميل الصفحة الحالية لرؤية الأثر
            val tabs = app.tabManager
            Handler(Looper.getMainLooper()).postDelayed({ tabs.selected.engineOrNull?.reload() }, 1500)
        }
    }

    // ---------- الإنشاء من قالب (بلا كود) ----------

    private fun showTemplatePicker() {
        val labels = listOf(R.string.tpl_hide, R.string.tpl_dark, R.string.tpl_text, R.string.tpl_scroll, R.string.tpl_video).map { getString(it) }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.tpl_title)
            .setItems(labels.toTypedArray()) { _, which -> showTemplateDialog(Templates.Kind.values()[which]) }
            .show()
    }

    private fun showTemplateDialog(kind: Templates.Kind) {
        val ctx = requireContext()
        val param = EditText(ctx)
        when (kind) {
            Templates.Kind.HIDE -> {
                param.setHint(R.string.tpl_hide_hint)
                param.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                param.minLines = 3
            }
            Templates.Kind.TEXT -> {
                param.setHint(R.string.tpl_text_hint)
                param.inputType = InputType.TYPE_CLASS_NUMBER
                param.setText("130")
            }
            else -> param.visibility = View.GONE // الداكن والزر العائم بلا مدخلات
        }
        val sites = EditText(ctx).apply {
            setHint(R.string.ext_sites_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_VARIATION_URI
            minLines = 2
            // الموقع المفتوح حالياً كقيمة مقترحة
            HostUtil.hostOf(app.tabManager.selected.url)?.let { setText(it) }
        }
        val pad = (24 * resources.displayMetrics.density).toInt()
        val content = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 3, pad, 0)
            addView(param)
            addView(sites)
        }
        showForm(R.string.tpl_title, content) { _ -> saveTemplate(kind, param.text.toString(), sites.text.toString()) }
    }

    private fun saveTemplate(kind: Templates.Kind, paramText: String, sitesText: String): Boolean {
        val (parsed, invalid) = MatchPattern.parseLines(sitesText)
        if (invalid.isNotEmpty()) {
            toast(getString(R.string.ext_invalid_pattern, invalid.first()))
            return false
        }
        val patterns = parsed.ifEmpty { listOf(MatchPattern.ALL_URLS) }
        var css = ""
        var js = ""
        var runAt = RunAt.START
        val titleRes: Int
        when (kind) {
            Templates.Kind.HIDE -> {
                titleRes = R.string.tpl_hide
                val (built, badSelector) = Templates.hideElements(paramText)
                if (badSelector != null) {
                    toast(if (badSelector.isEmpty()) getString(R.string.ext_nothing) else getString(R.string.ext_bad_selector, badSelector))
                    return false
                }
                css = built.orEmpty()
            }
            Templates.Kind.DARK -> {
                titleRes = R.string.tpl_dark
                css = Templates.darkMode()
            }
            Templates.Kind.TEXT -> {
                titleRes = R.string.tpl_text
                val percent = paramText.trim().toIntOrNull()
                if (percent == null || percent !in 50..300) {
                    toast(R.string.ext_text_invalid)
                    return false
                }
                css = Templates.textSize(percent)
            }
            Templates.Kind.SCROLL -> {
                titleRes = R.string.tpl_scroll
                js = Templates.scrollTopButton()
                runAt = RunAt.IDLE
            }
            Templates.Kind.VIDEO -> {
                titleRes = R.string.tpl_video
                js = Templates.videoSpeedControls()
                runAt = RunAt.IDLE
            }
        }
        val scope = patterns.first().let {
            if (MatchPattern.isAllSites(it)) getString(R.string.ext_scope_all) else it.removePrefix("*://*.").removeSuffix("/*")
        }
        val script = UserScript(0, getString(titleRes) + " — " + scope, patterns, css, js, runAt, true, kind.key, System.currentTimeMillis())
        confirmRisks(ScriptRisk.assess(patterns, js), onConfirm = { manager.add(script) { toast(R.string.ext_saved) } })
        return true
    }

    // ---------- الإنشاء/التعديل بالكود ----------

    private fun showEditor(existing: UserScript?) {
        val b = DialogScriptEditorBinding.inflate(layoutInflater)
        b.etName.setText(existing?.name.orEmpty())
        b.etSites.setText(existing?.matches?.joinToString("\n").orEmpty())
        b.etCss.setText(existing?.css.orEmpty())
        b.etJs.setText(existing?.js.orEmpty())
        b.runAtGroup.check(
            when (existing?.runAt ?: RunAt.IDLE) {
                RunAt.START -> R.id.runStart
                RunAt.END -> R.id.runEnd
                RunAt.IDLE -> R.id.runIdle
            }
        )
        showForm(if (existing == null) R.string.ext_new_code else R.string.ext_edit, b.root, R.string.ext_save_reload) { reload ->
            saveEditor(existing, b, reload)
        }
    }

    private fun saveEditor(existing: UserScript?, b: DialogScriptEditorBinding, reload: Boolean): Boolean {
        val name = b.etName.text.toString().trim()
        if (name.isEmpty()) {
            toast(R.string.ext_name_required)
            return false
        }
        val (parsed, invalid) = MatchPattern.parseLines(b.etSites.text.toString())
        if (invalid.isNotEmpty()) {
            toast(getString(R.string.ext_invalid_pattern, invalid.first()))
            return false
        }
        val css = b.etCss.text.toString()
        val js = b.etJs.text.toString()
        if (css.isBlank() && js.isBlank()) {
            toast(R.string.ext_nothing)
            return false
        }
        val patterns = parsed.ifEmpty { listOf(MatchPattern.ALL_URLS) }
        val runAt = when (b.runAtGroup.checkedButtonId) {
            R.id.runStart -> RunAt.START
            R.id.runEnd -> RunAt.END
            else -> RunAt.IDLE
        }
        val script = UserScript(
            existing?.id ?: 0L, name, patterns, css, js, runAt,
            existing?.enabled ?: true, existing?.template, existing?.createdAt ?: System.currentTimeMillis()
        )
        val persist = {
            if (existing == null) manager.add(script) { afterSave(reload) } else { manager.update(script); afterSave(reload) }
        }
        // إضافة مفعَّلة تمر بفحص الصلاحيات؛ المعطّلة تُحفظ مباشرة (يُفحص عند تفعيلها)
        if (script.enabled) confirmRisks(ScriptRisk.assess(patterns, js), onConfirm = { persist() }) else persist()
        return true
    }

    // ---------- استيراد وسجل ----------

    private fun showImport() {
        val ctx = requireContext()
        val input = EditText(ctx).apply {
            setHint(R.string.ext_import_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 5
        }
        val pad = (24 * resources.displayMetrics.density).toInt()
        val holder = LinearLayout(ctx).apply { setPadding(pad, pad / 3, pad, 0); addView(input) }
        showForm(R.string.ext_import, holder) { _ ->
            val script = ScriptCodec.decode(input.text.toString())
            if (script == null) {
                toast(R.string.ext_import_invalid)
                false
            } else {
                manager.add(script) { toast(R.string.ext_imported) } // تأتي معطّلة: يراجعها المستخدم ثم يفعّلها
                true
            }
        }
    }

    private fun showLog() {
        val logs = manager.logs()
        val text = if (logs.isEmpty()) {
            getString(R.string.ext_log_empty)
        } else {
            logs.take(50).joinToString("\n") { e ->
                val time = DateFormat.format("HH:mm:ss", e.time)
                val name = manager.nameOf(e.scriptId)
                time.toString() + "  " + if (e.ok) getString(R.string.ext_log_row_ok, name, e.message)
                else getString(R.string.ext_log_row_err, name, e.message)
            }
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.ext_log)
            .setMessage(text)
            .setPositiveButton(R.string.action_close, null)
            .show()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
