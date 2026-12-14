package com.vayro.browser.ui

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.vayro.browser.R
import com.vayro.browser.core.DateTimeFormats
import com.vayro.browser.engine.DateTimeKind
import com.vayro.browser.engine.PromptHandler

/**
 * نوافذ الصفحة (تنبيه، تأكيد، إدخال، قوائم، ملفات، مصادقة، تاريخ ووقت...) لأي نشاط.
 * تُنشأ مع النشاط لأنها تسجّل منتقي الملفات قبل بدء النشاط.
 */
class PromptDialogs(private val activity: ComponentActivity) : PromptHandler {

    // ---- PromptHandler: نوافذ الصفحة ----

    private var pendingFilesResult: ((List<Uri>) -> Unit)? = null
    private val filePicker = activity.registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        pendingFilesResult?.invoke(uris)
        pendingFilesResult = null
    }

    override fun alert(message: String, onDone: () -> Unit) {
        MaterialAlertDialogBuilder(activity)
            .setMessage(message)
            .setPositiveButton(R.string.action_ok, null)
            .setOnDismissListener { onDone() }
            .show()
    }

    override fun confirm(message: String, onResult: (Boolean) -> Unit) {
        var answer = false
        MaterialAlertDialogBuilder(activity)
            .setMessage(message)
            .setPositiveButton(R.string.action_ok) { _, _ -> answer = true }
            .setNegativeButton(R.string.action_cancel, null)
            .setOnDismissListener { onResult(answer) }
            .show()
    }

    override fun text(message: String, default: String, onResult: (String?) -> Unit) {
        val input = EditText(activity).apply { setText(default); setSingleLine() }
        val pad = (24 * activity.resources.displayMetrics.density).toInt()
        val holder = android.widget.FrameLayout(activity).apply { setPadding(pad, pad / 3, pad, 0); addView(input) }
        var value: String? = null
        MaterialAlertDialogBuilder(activity)
            .setMessage(message)
            .setView(holder)
            .setPositiveButton(R.string.action_ok) { _, _ -> value = input.text.toString() }
            .setNegativeButton(R.string.action_cancel, null)
            .setOnDismissListener { onResult(value) }
            .show()
    }

    override fun choose(labels: List<String>, multiple: Boolean, preselected: List<Boolean>, onResult: (List<Int>?) -> Unit) {
        var picked: List<Int>? = null
        val builder = MaterialAlertDialogBuilder(activity)
        if (multiple) {
            val checked = BooleanArray(labels.size) { preselected.getOrElse(it) { false } }
            builder
                .setMultiChoiceItems(labels.toTypedArray(), checked) { _, index, isChecked -> checked[index] = isChecked }
                .setPositiveButton(R.string.action_ok) { _, _ -> picked = checked.indices.filter { checked[it] } }
                .setNegativeButton(R.string.action_cancel, null)
        } else {
            builder.setItems(labels.toTypedArray()) { _, which -> picked = listOf(which) }
        }
        builder.setOnDismissListener { onResult(picked) }.show()
    }

    override fun pickFiles(mimeTypes: List<String>, multiple: Boolean, onResult: (List<Uri>?) -> Unit) {
        pendingFilesResult = { uris ->
            onResult(if (uris.isEmpty()) null else if (multiple) uris else listOf(uris.first()))
        }
        filePicker.launch(mimeTypes.ifEmpty { listOf("*/*") }.toTypedArray())
    }

    override fun credentials(message: String, askUsername: Boolean, onResult: (String?, String?) -> Unit) {
        val user = EditText(activity).apply {
            setHint(R.string.prompt_username)
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val password = EditText(activity).apply {
            setHint(R.string.prompt_password)
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val pad = (24 * activity.resources.displayMetrics.density).toInt()
        val holder = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 3, pad, 0)
            if (askUsername) addView(user)
            addView(password)
        }
        var ok = false
        MaterialAlertDialogBuilder(activity)
            .setMessage(message)
            .setView(holder)
            .setPositiveButton(R.string.action_ok) { _, _ -> ok = true }
            .setNegativeButton(R.string.action_cancel, null)
            .setOnDismissListener {
                if (ok) onResult(user.text.toString(), password.text.toString()) else onResult(null, null)
            }
            .show()
    }

    override fun pickDateTime(kind: DateTimeKind, current: String, min: String, max: String, onResult: (String?) -> Unit) {
        val now = java.util.Calendar.getInstance()
        val (y, m, d) = DateTimeFormats.parseDate(current)
            ?: Triple(now.get(java.util.Calendar.YEAR), now.get(java.util.Calendar.MONTH) + 1, now.get(java.util.Calendar.DAY_OF_MONTH))
        val (h, mi) = DateTimeFormats.parseTime(current)
            ?: (now.get(java.util.Calendar.HOUR_OF_DAY) to now.get(java.util.Calendar.MINUTE))

        // الحوار يُغلق عند الاختيار وعند الإلغاء؛ chosen يفرّق بينهما
        fun showDate(then: (Int, Int, Int) -> Unit) {
            var chosen = false
            val dialog = DatePickerDialog(activity, { _, yy, mm, dd -> chosen = true; then(yy, mm + 1, dd) }, y, m - 1, d)
            DateTimeFormats.parseDate(min)?.let { (a, b, c) -> dialog.datePicker.minDate = DateTimeFormats.toMillis(a, b, c) }
            DateTimeFormats.parseDate(max)?.let { (a, b, c) -> dialog.datePicker.maxDate = DateTimeFormats.toMillis(a, b, c) }
            dialog.setOnDismissListener { if (!chosen) onResult(null) }
            dialog.show()
        }

        fun showTime(then: (Int, Int) -> Unit) {
            var chosen = false
            val dialog = TimePickerDialog(activity, { _, hh, mm -> chosen = true; then(hh, mm) }, h, mi, true)
            dialog.setOnDismissListener { if (!chosen) onResult(null) }
            dialog.show()
        }

        when (kind) {
            DateTimeKind.DATE -> showDate { yy, mm, dd -> onResult(DateTimeFormats.formatDate(yy, mm, dd)) }
            DateTimeKind.MONTH -> showDate { yy, mm, _ -> onResult(DateTimeFormats.formatMonth(yy, mm)) }
            DateTimeKind.WEEK -> showDate { yy, mm, dd -> onResult(DateTimeFormats.formatWeek(yy, mm, dd)) }
            DateTimeKind.TIME -> showTime { hh, mm -> onResult(DateTimeFormats.formatTime(hh, mm)) }
            DateTimeKind.DATETIME_LOCAL -> showDate { yy, mm, dd ->
                showTime { hh, mm -> onResult(DateTimeFormats.formatDateTime(yy, mm, dd, hh, mm)) }
            }
        }
    }

    override fun confirmStorageAccess(site: String, onResult: (Boolean) -> Unit) =
        confirm(activity.getString(R.string.prompt_storage_access, site), onResult)

    override fun confirmLeavePage(onResult: (Boolean) -> Unit) = confirm(activity.getString(R.string.prompt_leave_page), onResult)

    override fun confirmResend(onResult: (Boolean) -> Unit) = confirm(activity.getString(R.string.prompt_resend_form), onResult)

    override fun confirmSaveLogin(site: String, username: String, onResult: (Boolean) -> Unit) {
        var save = false
        val who = username.ifBlank { activity.getString(R.string.pw_no_username) }
        MaterialAlertDialogBuilder(activity)
            .setMessage(activity.getString(R.string.pw_save_ask, who, site))
            .setPositiveButton(R.string.pw_save_yes) { _, _ -> save = true }
            .setNegativeButton(R.string.pw_save_no, null)
            .setOnDismissListener { onResult(save) }
            .show()
    }

    override fun chooseLogin(site: String, usernames: List<String>, onResult: (Int?) -> Unit) {
        var picked: Int? = null
        val labels = usernames.map { it.ifBlank { activity.getString(R.string.pw_no_username) } }.toTypedArray()
        MaterialAlertDialogBuilder(activity)
            .setTitle(activity.getString(R.string.pw_choose_title, site))
            .setItems(labels) { _, which -> picked = which }
            .setOnDismissListener { onResult(picked) }
            .show()
    }

    // طلب إذن إشعارات أندرويد (من 13 فما فوق) عند أول موافقة على إشعارات موقع
    private val androidNotificationPermission =
        activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun confirmSiteNotifications(site: String, onResult: (Boolean) -> Unit) {
        var allowed = false
        MaterialAlertDialogBuilder(activity)
            .setMessage(activity.getString(R.string.site_notif_ask, site))
            .setPositiveButton(R.string.perm_allow) { _, _ ->
                allowed = true
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    androidNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            .setNegativeButton(R.string.perm_block, null)
            .setOnDismissListener { onResult(allowed) }
            .show()
    }
}
