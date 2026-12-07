package com.vayro.browser.ui

import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.Formatter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.vayro.browser.R
import com.vayro.browser.databinding.SheetImageToolBinding
import com.vayro.browser.tools.ImageConverter
import com.vayro.browser.tools.ImageFormat
import com.vayro.browser.tools.MediaImages

/** أدوات الصور: تصغير وضغط وتحويل بين JPEG وPNG وWebP، وتُحفظ النتيجة في Pictures/VAYRO. محلية بالكامل. */
class ImageToolSheet : BottomSheetDialogFragment() {

    private var _binding: SheetImageToolBinding? = null
    private val binding get() = _binding!!
    private var uri: Uri? = null

    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { picked ->
        if (picked != null && _binding != null) {
            uri = picked
            showInfo(picked)
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetImageToolBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.scaleGroup.check(R.id.scale50)
        binding.formatGroup.check(R.id.fmtJpeg)
        binding.qualityLabel.text = getString(R.string.image_quality, binding.qualitySlider.value.toInt())
        binding.qualitySlider.addOnChangeListener { _, value, _ ->
            binding.qualityLabel.text = getString(R.string.image_quality, value.toInt())
        }
        binding.imagePick.setOnClickListener { picker.launch("image/*") }
        binding.imageConvert.setOnClickListener { convert() }
    }

    private fun showInfo(source: Uri) {
        val ctx = requireContext()
        val name = MediaImages.displayName(ctx, source) ?: "?"
        val size = MediaImages.sizeOf(ctx, source)
        binding.imageInfo.text = getString(
            R.string.image_selected, name, if (size >= 0) Formatter.formatShortFileSize(ctx, size) else "?"
        )
    }

    private fun convert() {
        val source = uri
        if (source == null) {
            Toast.makeText(requireContext(), R.string.image_none, Toast.LENGTH_SHORT).show()
            return
        }
        val percent = when (binding.scaleGroup.checkedButtonId) {
            R.id.scale25 -> 25
            R.id.scale75 -> 75
            R.id.scale100 -> 100
            else -> 50
        }
        val format = when (binding.formatGroup.checkedButtonId) {
            R.id.fmtPng -> ImageFormat.PNG
            R.id.fmtWebp -> ImageFormat.WEBP
            else -> ImageFormat.JPEG
        }
        val quality = binding.qualitySlider.value.toInt()
        val appCtx = requireContext().applicationContext
        binding.imageConvert.isEnabled = false
        binding.imageResult.setText(R.string.image_working)
        val handler = Handler(Looper.getMainLooper())
        // الفك والترميز يستهلكان وقتاً فيجريان خارج الخيط الرئيسي
        Thread {
            val outcome = try {
                ImageConverter.convert(appCtx, source, percent, format, quality)
            } catch (e: Exception) {
                null
            }
            handler.post {
                val summary = outcome?.let {
                    appCtx.getString(
                        R.string.image_done,
                        if (it.inBytes >= 0) Formatter.formatShortFileSize(appCtx, it.inBytes) else "?",
                        if (it.outBytes >= 0) Formatter.formatShortFileSize(appCtx, it.outBytes) else "?",
                        it.width, it.height
                    )
                } ?: appCtx.getString(R.string.image_failed)
                Toast.makeText(appCtx, summary, Toast.LENGTH_LONG).show()
                _binding?.let {
                    it.imageConvert.isEnabled = true
                    it.imageResult.text = summary
                }
            }
        }.start()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
