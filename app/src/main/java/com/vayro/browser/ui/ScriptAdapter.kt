package com.vayro.browser.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.vayro.browser.R
import com.vayro.browser.databinding.ItemExtensionBinding
import com.vayro.browser.extensions.MatchPattern
import com.vayro.browser.extensions.UserScript

/** قائمة إضافات المستخدم: تفعيل، مشاركة، تعديل، حذف. */
class ScriptAdapter(
    private val onToggle: (UserScript, Boolean) -> Unit,
    private val onEdit: (UserScript) -> Unit,
    private val onShare: (UserScript) -> Unit,
    private val onDelete: (UserScript) -> Unit
) : ListAdapter<UserScript, ScriptAdapter.VH>(Diff) {

    class VH(val binding: ItemExtensionBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(ItemExtensionBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val s = getItem(position)
        val ctx = holder.binding.root.context
        with(holder.binding) {
            extName.text = s.name
            val kind = ctx.getString(if (s.template != null) R.string.ext_kind_template else R.string.ext_kind_code)
            val scope = if (s.matches.isEmpty() || s.matches.any { MatchPattern.isAllSites(it) }) {
                ctx.getString(R.string.ext_scope_all)
            } else {
                s.matches.joinToString(", ") { it.removePrefix("*://*.").removeSuffix("/*") }
            }
            extSummary.text = "$kind · $scope"
            // نفصل المستمع قبل ضبط الحالة كي لا يُعدّ التغيير البرمجي ضغطة مستخدم
            extSwitch.setOnCheckedChangeListener(null)
            extSwitch.isChecked = s.enabled
            extSwitch.setOnCheckedChangeListener { _, on -> onToggle(s, on) }
            extShare.setOnClickListener { onShare(s) }
            extEdit.setOnClickListener { onEdit(s) }
            extDelete.setOnClickListener { onDelete(s) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<UserScript>() {
        override fun areItemsTheSame(a: UserScript, b: UserScript) = a.id == b.id
        override fun areContentsTheSame(a: UserScript, b: UserScript) = a == b
    }
}
