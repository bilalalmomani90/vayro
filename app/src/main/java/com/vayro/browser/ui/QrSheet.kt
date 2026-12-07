package com.vayro.browser.ui

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.vayro.browser.R
import com.vayro.browser.VayroApplication
import com.vayro.browser.core.UrlResolver
import com.vayro.browser.databinding.SheetQrBinding
import com.vayro.browser.tools.MediaImages
import com.vayro.browser.tools.QrGenerator

/** مولّد رمز QR: يبدأ برابط الصفحة المفتوحة، ويحفظ الصورة في المعرض أو يشاركها. محلي بالكامل. */
class QrSheet : BottomSheetDialogFragment() {

    private var _binding: SheetQrBinding? = null
    private val binding get() = _binding!!
    private var current: Bitmap? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetQrBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val page = (requireActivity().application as VayroApplication).tabManager.selected.url
        binding.qrInput.doAfterTextChanged { render() }
        if (page != null && UrlResolver.isWebUrl(page)) binding.qrInput.setText(page) else render()
        binding.qrSave.setOnClickListener { saveImage(share = false) }
        binding.qrShare.setOnClickListener { saveImage(share = true) }
    }

    private fun render() {
        if (_binding == null) return
        val text = binding.qrInput.text.toString()
        val bitmap = QrGenerator.bitmap(text)
        current = bitmap
        binding.qrImage.setImageBitmap(bitmap)
        binding.qrImage.visibility = if (bitmap == null) View.GONE else View.VISIBLE
        binding.qrSave.isEnabled = bitmap != null
        binding.qrShare.isEnabled = bitmap != null
        binding.qrHint.text = if (text.length > QrGenerator.MAX_CHARS) getString(R.string.qr_too_long) else ""
    }

    /** نحفظ الصورة في المعرض ثم نشاركها (المشاركة تحتاج Uri تقرؤه التطبيقات الأخرى). */
    private fun saveImage(share: Boolean) {
        val bitmap = current ?: return
        val appCtx = requireContext().applicationContext
        val handler = Handler(Looper.getMainLooper())
        Thread {
            val uri = try {
                MediaImages.save(appCtx, "qr_" + System.currentTimeMillis() + ".png", "image/png") { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            } catch (e: Exception) {
                null
            }
            handler.post {
                if (uri == null) {
                    Toast.makeText(appCtx, R.string.image_failed, Toast.LENGTH_SHORT).show()
                } else if (share && isAdded) {
                    shareImage(uri)
                } else {
                    Toast.makeText(appCtx, R.string.qr_saved, Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    private fun shareImage(uri: Uri) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, getString(R.string.ext_share)))
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
