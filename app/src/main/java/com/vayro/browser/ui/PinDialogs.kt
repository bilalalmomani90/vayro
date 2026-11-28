package com.vayro.browser.ui

import android.content.Context
import android.content.DialogInterface
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.annotation.StringRes
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.vayro.browser.R
import com.vayro.browser.family.FamilyManager
import com.vayro.browser.family.Pin
import com.vayro.browser.family.PinResult

/** حوارات رمز PIN للحماية العائلية. */
object PinDialogs {

    private fun field(ctx: Context, @StringRes hint: Int) = EditText(ctx).apply {
        setHint(hint)
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        filters = arrayOf(InputFilter.LengthFilter(8))
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
    }

    private fun holder(ctx: Context, vararg views: View) = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        val pad = (24 * resources.displayMetrics.density).toInt()
        setPadding(pad, pad / 3, pad, 0)
        views.forEach { addView(it) }
    }

    /** يطلب الرمز الحالي. */
    fun ask(ctx: Context, @StringRes title: Int, onPin: (String) -> Unit) {
        val pin = field(ctx, R.string.family_pin_hint)
        MaterialAlertDialogBuilder(ctx)
            .setTitle(title)
            .setView(holder(ctx, pin))
            .setPositiveButton(R.string.action_ok) { _, _ -> onPin(pin.text.toString()) }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    /** رمز جديد مع تأكيده؛ لا يُغلق الحوار إلا بعد صحة المدخل. */
    fun setNew(ctx: Context, onSet: (String) -> Unit) {
        val pin = field(ctx, R.string.family_pin_hint)
        val confirm = field(ctx, R.string.family_pin_confirm_hint)
        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.family_set_pin)
            .setMessage(R.string.family_pin_rules)
            .setView(holder(ctx, pin, confirm))
            .setPositiveButton(R.string.action_ok, null)
            .setNegativeButton(R.string.action_cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val value = pin.text.toString()
                when {
                    !Pin.isValidFormat(value) -> Toast.makeText(ctx, R.string.family_pin_invalid, Toast.LENGTH_SHORT).show()
                    value != confirm.text.toString() -> Toast.makeText(ctx, R.string.family_pin_mismatch, Toast.LENGTH_SHORT).show()
                    else -> {
                        onSet(value)
                        dialog.dismiss()
                    }
                }
            }
        }
        dialog.show()
    }
}

/** بوابة: الإجراء يمر مباشرة إن لم يكن الوضع العائلي مفعّلاً أو كانت الإعدادات مفتوحة، وإلا يُطلب الرمز. */
object FamilyGate {
    fun require(ctx: Context, family: FamilyManager, onOk: () -> Unit) {
        if (!family.isEnabled || family.isUnlocked()) {
            onOk()
            return
        }
        PinDialogs.ask(ctx, R.string.family_enter_pin) { pin ->
            when (family.attempt(pin)) {
                PinResult.OK -> onOk()
                PinResult.WRONG -> Toast.makeText(ctx, R.string.family_wrong_pin, Toast.LENGTH_SHORT).show()
                PinResult.LOCKED -> Toast.makeText(ctx, R.string.family_locked, Toast.LENGTH_LONG).show()
            }
        }
    }
}
