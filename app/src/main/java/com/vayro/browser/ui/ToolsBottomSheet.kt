package com.vayro.browser.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.vayro.browser.R
import com.vayro.browser.VayroApplication
import com.vayro.browser.databinding.SheetToolsBinding
import com.vayro.browser.tools.Calc
import com.vayro.browser.tools.Tool
import com.vayro.browser.tools.ToolSource

/** مكتبة الأدوات: كل أداة موسومة بمصدرها (مدمجة أو إضافة أو خدمة خارجية). */
class ToolsBottomSheet : BottomSheetDialogFragment() {

    private var _binding: SheetToolsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetToolsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val adapter = RowAdapter(onClick = { row -> open(Tool.values()[row.id.toInt()]) })
        binding.toolsList.layoutManager = LinearLayoutManager(requireContext())
        binding.toolsList.adapter = adapter
        adapter.submit(
            Tool.values().mapIndexed { index, tool ->
                Row(index.toLong(), getString(tool.title), getString(tool.category) + " · " + getString(sourceLabel(tool.source)))
            }
        )
    }

    private fun sourceLabel(source: ToolSource) = when (source) {
        ToolSource.BUILT_IN -> R.string.tool_src_builtin
        ToolSource.EXTENSION -> R.string.tool_src_extension
        ToolSource.EXTERNAL -> R.string.tool_src_external
    }

    private fun open(tool: Tool) {
        // نلتقط ما نحتاجه قبل dismiss لأن الحوار يفقد ارتباطه بالنشاط بعده
        val activity = requireActivity() as AppCompatActivity
        val app = activity.application as VayroApplication
        val fm = activity.supportFragmentManager
        dismiss()
        when (tool) {
            Tool.NOTES -> NotesBottomSheet().show(fm, "notes")
            Tool.IMAGE -> ImageToolSheet().show(fm, "image")
            Tool.QR -> QrSheet().show(fm, "qr")
            Tool.CALC -> showCalculator(activity)
            // أدوات الصفحة هي قوالب الإضافات؛ وتمر ببوابة الرمز في الوضع العائلي
            Tool.PAGE -> FamilyGate.require(activity, app.family) { ExtensionsBottomSheet().show(fm, "extensions") }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}

/** حاسبة تعرض النتيجة أثناء الكتابة وتنسخها. */
private fun showCalculator(activity: AppCompatActivity) {
    val input = EditText(activity).apply {
        setHint(R.string.calc_hint)
        inputType = InputType.TYPE_CLASS_TEXT
        textDirection = View.TEXT_DIRECTION_LTR
    }
    val result = TextView(activity).apply { textSize = 24f }
    var last = ""
    input.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        override fun afterTextChanged(s: Editable?) {
            val value = Calc.evaluate(s?.toString().orEmpty())
            last = if (value == null) "" else Calc.format(value)
            result.text = if (last.isEmpty()) "—" else "= $last"
        }
    })
    val pad = (24 * activity.resources.displayMetrics.density).toInt()
    val holder = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(pad, pad / 3, pad, 0)
        addView(input)
        addView(result)
    }
    MaterialAlertDialogBuilder(activity)
        .setTitle(R.string.tool_calc)
        .setView(holder)
        .setPositiveButton(R.string.action_close, null)
        .setNeutralButton(R.string.calc_copy) { _, _ ->
            if (last.isNotEmpty()) {
                val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("result", last))
                Toast.makeText(activity, R.string.calc_copied, Toast.LENGTH_SHORT).show()
            }
        }
        .show()
}
