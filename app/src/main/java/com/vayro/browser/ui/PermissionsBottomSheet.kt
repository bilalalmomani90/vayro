package com.vayro.browser.ui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.vayro.browser.R
import com.vayro.browser.VayroApplication
import com.vayro.browser.databinding.SheetPermissionsBinding
import com.vayro.browser.engine.PermissionState
import com.vayro.browser.engine.SavedSitePermission
import com.vayro.browser.engine.SitePermissionKind

/** أذونات المواقع المحفوظة: عرض بالموقع، وتغيير كل إذن (اسألني / سماح / حظر)، وإعادة الكل إلى «اسألني». */
class PermissionsBottomSheet : BottomSheetDialogFragment() {

    private var _binding: SheetPermissionsBinding? = null
    private val binding get() = _binding!!
    private val app get() = requireActivity().application as VayroApplication
    private var items: List<SavedSitePermission> = emptyList()
    private lateinit var adapter: RowAdapter
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetPermissionsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = RowAdapter(onClick = { row -> items.getOrNull(row.id.toInt())?.let { choose(it) } })
        binding.permList.layoutManager = LinearLayoutManager(requireContext())
        binding.permList.adapter = adapter
        binding.permResetAll.setOnClickListener { confirmResetAll() }
        refresh()
    }

    private fun refresh() {
        app.sitePermissions.list(
            { list ->
                items = list
                _binding?.let {
                    adapter.submit(
                        list.mapIndexed { index, p ->
                            Row(index.toLong(), p.host, getString(kindLabel(p.kind)) + " · " + getString(stateLabel(p.state)))
                        }
                    )
                    it.permEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                    it.permResetAll.isEnabled = list.isNotEmpty()
                }
            },
            {
                if (_binding != null) {
                    Toast.makeText(requireContext().applicationContext, R.string.perm_list_failed, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    private fun kindLabel(kind: SitePermissionKind) = when (kind) {
        SitePermissionKind.LOCATION -> R.string.perm_loc
        SitePermissionKind.NOTIFICATIONS -> R.string.perm_notif
        SitePermissionKind.PERSISTENT_STORAGE -> R.string.perm_storage
        SitePermissionKind.XR -> R.string.perm_xr
        SitePermissionKind.AUTOPLAY_AUDIBLE -> R.string.perm_autoplay_sound
        SitePermissionKind.AUTOPLAY_INAUDIBLE -> R.string.perm_autoplay_silent
        SitePermissionKind.DRM -> R.string.perm_drm
        SitePermissionKind.STORAGE_ACCESS -> R.string.perm_storage_access
    }

    private fun stateLabel(state: PermissionState) = when (state) {
        PermissionState.ASK -> R.string.perm_state_ask
        PermissionState.ALLOW -> R.string.perm_state_allow
        PermissionState.DENY -> R.string.perm_state_block
    }

    private fun choose(p: SavedSitePermission) {
        val states = listOf(PermissionState.ASK, PermissionState.ALLOW, PermissionState.DENY)
        val labels = states.map { getString(stateLabel(it)) }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(p.host + " · " + getString(kindLabel(p.kind)))
            .setItems(labels) { _, which ->
                app.sitePermissions.set(p, states[which])
                handler.postDelayed({ if (_binding != null) refresh() }, 400) // التعديل غير متزامن فننتظر لحظة
            }
            .show()
    }

    private fun confirmResetAll() {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(R.string.perm_reset_confirm)
            .setPositiveButton(R.string.perm_reset_all) { _, _ ->
                items.forEach { app.sitePermissions.set(it, PermissionState.ASK) }
                handler.postDelayed({ if (_binding != null) refresh() }, 600)
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    override fun onDestroyView() {
        handler.removeCallbacksAndMessages(null)
        _binding = null
        super.onDestroyView()
    }
}
