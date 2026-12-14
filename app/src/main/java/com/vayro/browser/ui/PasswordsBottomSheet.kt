package com.vayro.browser.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.os.PersistableBundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.vayro.browser.R
import com.vayro.browser.VayroApplication
import com.vayro.browser.databinding.SheetPasswordsBinding
import com.vayro.browser.passwords.LoginMatch
import com.vayro.browser.passwords.LoginSummary

/**
 * كلمات المرور المحفوظة: قائمة بالموقع واسم المستخدم، وكلمة المرور لا تظهر إلا بعد تأكيد قفل الشاشة.
 * كلمات المرور مشفّرة على الجهاز بمفتاح في مخزن أندرويد الآمن ولا تُرسل لأي مكان.
 */
class PasswordsBottomSheet : BottomSheetDialogFragment() {

    private var _binding: SheetPasswordsBinding? = null
    private val binding get() = _binding!!
    private val app get() = requireActivity().application as VayroApplication
    private var items: List<LoginSummary> = emptyList()
    private lateinit var adapter: RowAdapter

    private var pendingAuth: ((Boolean) -> Unit)? = null
    private val authLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        pendingAuth?.invoke(result.resultCode == Activity.RESULT_OK)
        pendingAuth = null
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetPasswordsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.passSaveSwitch.isChecked = app.loginSettings.enabled
        binding.passSaveSwitch.setOnCheckedChangeListener { _, on -> app.loginSettings.enabled = on }
        adapter = RowAdapter(
            actionIcon = R.drawable.ic_delete,
            actionDescription = R.string.dl_action_delete,
            onClick = { row -> items.firstOrNull { it.id == row.id }?.let { reveal(it) } },
            onAction = { row -> items.firstOrNull { it.id == row.id }?.let { confirmDelete(it) } }
        )
        binding.passList.layoutManager = LinearLayoutManager(requireContext())
        binding.passList.adapter = adapter
        refresh()
    }

    private fun refresh() {
        app.logins.summaries { list ->
            items = list
            _binding?.let {
                adapter.submit(
                    list.map { Row(it.id, LoginMatch.host(it.origin), it.username.ifBlank { getString(R.string.pw_no_username) }) }
                )
                it.passEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
            }
        }
    }

    private fun toast(res: Int) = Toast.makeText(requireContext().applicationContext, res, Toast.LENGTH_SHORT).show()

    /** يطلب تأكيد قفل الشاشة قبل إظهار كلمة المرور؛ وإن لم يكن للجهاز قفل فلا شيء يُحمى فيمرّ مباشرة. */
    private fun authenticate(then: () -> Unit) {
        val keyguard = requireContext().getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        @Suppress("DEPRECATION")
        val intent = if (keyguard.isDeviceSecure) {
            keyguard.createConfirmDeviceCredentialIntent(getString(R.string.pw_auth_title), getString(R.string.pw_auth_desc))
        } else {
            null
        }
        if (intent == null) {
            then()
            return
        }
        pendingAuth = { ok -> if (ok) then() }
        authLauncher.launch(intent)
    }

    private fun reveal(login: LoginSummary) {
        authenticate {
            app.logins.passwordOf(login.id) { password ->
                if (_binding == null) return@passwordOf
                if (password == null) toast(R.string.pw_decrypt_failed) else showDetails(login, password)
            }
        }
    }

    private fun showDetails(login: LoginSummary, password: String) {
        val user = login.username.ifBlank { getString(R.string.pw_no_username) }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(LoginMatch.host(login.origin))
            .setMessage(getString(R.string.pw_username, user) + "\n" + getString(R.string.pw_password, password))
            .setPositiveButton(R.string.pw_copy) { _, _ -> copy(password) }
            .setNegativeButton(R.string.dl_action_delete) { _, _ -> confirmDelete(login) }
            .setNeutralButton(R.string.action_close, null)
            .show()
    }

    private fun copy(password: String) {
        val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("password", password)
        // علامة "حساس": الأنظمة الحديثة لا تعرض المنسوخ في معاينة الحافظة
        clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        clipboard.setPrimaryClip(clip)
        toast(R.string.pw_copied)
    }

    private fun confirmDelete(login: LoginSummary) {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(getString(R.string.confirm_delete_named, LoginMatch.host(login.origin)))
            .setPositiveButton(R.string.dl_action_delete) { _, _ -> app.logins.delete(login.id) { if (_binding != null) refresh() } }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
