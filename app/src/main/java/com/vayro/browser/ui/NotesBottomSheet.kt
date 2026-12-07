package com.vayro.browser.ui

import android.content.DialogInterface
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.vayro.browser.R
import com.vayro.browser.VayroApplication
import com.vayro.browser.data.Note
import com.vayro.browser.databinding.DialogNoteBinding
import com.vayro.browser.databinding.SheetNotesBinding

/** ملاحظات محلية: إنشاء وتعديل وحذف ومشاركة. لا تُرسل لأي مكان. */
class NotesBottomSheet : BottomSheetDialogFragment() {

    private var _binding: SheetNotesBinding? = null
    private val binding get() = _binding!!
    private val app get() = requireActivity().application as VayroApplication
    private var notes: List<Note> = emptyList()
    private lateinit var adapter: RowAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetNotesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = RowAdapter(
            actionIcon = R.drawable.ic_delete,
            actionDescription = R.string.dl_action_delete,
            onClick = { row -> notes.firstOrNull { it.id == row.id }?.let { edit(it) } },
            onAction = { row -> notes.firstOrNull { it.id == row.id }?.let { confirmDelete(it) } }
        )
        binding.notesList.layoutManager = LinearLayoutManager(requireContext())
        binding.notesList.adapter = adapter
        binding.noteNewButton.setOnClickListener { edit(null) }
        load()
    }

    private fun load() {
        app.notes.all { list ->
            notes = list
            if (_binding == null) return@all
            adapter.submit(list.map { Row(it.id, label(it), it.body.replace('\n', ' ').take(80)) })
            binding.notesEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    private fun label(note: Note): String =
        note.title.ifBlank { note.body.lineSequence().firstOrNull().orEmpty().take(40) }
            .ifBlank { getString(R.string.note_untitled) }

    private fun confirmDelete(note: Note) {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(getString(R.string.confirm_delete_named, label(note)))
            .setPositiveButton(R.string.dl_action_delete) { _, _ -> app.notes.delete(note.id) { load() } }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun edit(existing: Note?) {
        val b = DialogNoteBinding.inflate(layoutInflater)
        b.etNoteTitle.setText(existing?.title.orEmpty())
        b.etNoteBody.setText(existing?.body.orEmpty())
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (existing == null) R.string.note_new else R.string.entry_edit)
            .setView(b.root)
            .setPositiveButton(R.string.action_save, null)
            .setNeutralButton(R.string.ext_share, null)
            .setNegativeButton(R.string.action_cancel, null)
            .create()
        dialog.setOnShowListener {
            // الحفظ والمشاركة لا يُغلقان الحوار عند مدخل فارغ
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val title = b.etNoteTitle.text.toString().trim()
                val body = b.etNoteBody.text.toString().trim()
                if (title.isEmpty() && body.isEmpty()) {
                    Toast.makeText(requireContext(), R.string.note_empty, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val note = Note(existing?.id ?: 0L, title, body, System.currentTimeMillis())
                if (existing == null) app.notes.insert(note) { load() } else app.notes.update(note) { load() }
                dialog.dismiss()
            }
            dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener {
                val text = (b.etNoteTitle.text.toString().trim() + "\n\n" + b.etNoteBody.text.toString().trim()).trim()
                if (text.isEmpty()) return@setOnClickListener
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                startActivity(Intent.createChooser(send, getString(R.string.ext_share)))
            }
        }
        dialog.show()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
