package com.vayro.browser.ui

import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.vayro.browser.R
import com.vayro.browser.VayroApplication
import com.vayro.browser.databinding.SheetFamilyBinding
import com.vayro.browser.family.BlocklistParser

/** إدارة الحماية العائلية: تفعيل/إيقاف بالرمز، استيراد قائمة نطاقات، تغيير الرمز. الفتح نفسه يمر ببوابة الرمز. */
class FamilySheet : BottomSheetDialogFragment() {

    private var _binding: SheetFamilyBinding? = null
    private val binding get() = _binding!!
    private val app get() = requireActivity().application as VayroApplication
    private val family get() = app.family

    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) importFromUri(uri)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetFamilyBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.familyToggle.setOnClickListener { toggle() }
        binding.familyImportPaste.setOnClickListener { showPasteDialog() }
        binding.familyImportFile.setOnClickListener { picker.launch("text/*") }
        binding.familyClearList.setOnClickListener { confirmClear() }
        binding.familyChangePin.setOnClickListener { changePin() }
        render()
    }

    private fun render() {
        if (_binding == null) return
        val enabled = family.isEnabled
        binding.familyStatus.text = getString(
            if (enabled) R.string.family_status_on else R.string.family_status_off, family.hostCount
        )
        binding.familyToggle.setText(if (enabled) R.string.family_disable else R.string.family_enable)
        binding.familyChangePin.isEnabled = enabled
    }

    private fun toast(res: Int, vararg args: Any) =
        Toast.makeText(requireContext().applicationContext, getString(res, *args), Toast.LENGTH_SHORT).show()

    private fun toggle() {
        val ctx = requireContext()
        if (!family.isEnabled) {
            PinDialogs.setNew(ctx) { pin ->
                if (family.enable(pin)) {
                    app.protection.reapply() // أقصى حماية فوراً
                    toast(R.string.family_enabled_toast)
                    render()
                }
            }
        } else {
            PinDialogs.ask(ctx, R.string.family_enter_pin_off) { pin ->
                if (family.disable(pin)) {
                    app.protection.reapply()
                    toast(R.string.family_disabled_toast)
                    render()
                } else {
                    toast(R.string.family_wrong_pin)
                }
            }
        }
    }

    private fun changePin() {
        val ctx = requireContext()
        PinDialogs.ask(ctx, R.string.family_enter_pin) { old ->
            PinDialogs.setNew(ctx) { new ->
                if (family.changePin(old, new)) toast(R.string.family_pin_changed) else toast(R.string.family_wrong_pin)
            }
        }
    }

    private fun showPasteDialog() {
        val ctx = requireContext()
        val input = EditText(ctx).apply {
            setHint(R.string.family_paste_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 6
        }
        val pad = (24 * resources.displayMetrics.density).toInt()
        val holder = LinearLayout(ctx).apply { setPadding(pad, pad / 3, pad, 0); addView(input) }
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.family_import_paste)
            .setView(holder)
            .setPositiveButton(R.string.action_save) { _, _ -> applyImport(BlocklistParser.parse(input.text.toString())) }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    /** قراءة الملف خارج الخيط الرئيسي (قد يكون ميغابايتات)، ثم تحليله واستيراده. */
    private fun importFromUri(uri: Uri) {
        val appCtx = requireContext().applicationContext
        val fam = family
        val handler = Handler(Looper.getMainLooper())
        Thread {
            val text = try {
                appCtx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            } catch (e: Exception) {
                null
            }
            val hosts = text?.let { BlocklistParser.parse(it) }
            handler.post {
                if (hosts == null) {
                    Toast.makeText(appCtx, R.string.family_import_failed, Toast.LENGTH_SHORT).show()
                } else {
                    finishImport(fam, hosts, appCtx)
                }
            }
        }.start()
    }

    private fun applyImport(hosts: List<String>) {
        finishImport(family, hosts, requireContext().applicationContext)
    }

    private fun finishImport(fam: com.vayro.browser.family.FamilyManager, hosts: List<String>, appCtx: android.content.Context) {
        if (hosts.isEmpty()) {
            Toast.makeText(appCtx, R.string.family_import_empty, Toast.LENGTH_SHORT).show()
            return
        }
        fam.importHosts(hosts) { added ->
            Toast.makeText(appCtx, appCtx.getString(R.string.family_imported, added), Toast.LENGTH_LONG).show()
            render()
        }
    }

    private fun confirmClear() {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(R.string.family_clear)
            .setPositiveButton(R.string.action_clear) { _, _ ->
                family.clearHosts {
                    toast(R.string.family_cleared)
                    render()
                }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
