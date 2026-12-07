package com.vayro.browser.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.IOException

enum class ImageFormat(val mime: String, val extension: String) {
    JPEG("image/jpeg", "jpg"), PNG("image/png", "png"), WEBP("image/webp", "webp")
}

/** تصغير الصور وتحويل صيغتها وضغطها محلياً، مع احترام اتجاه EXIF ودون إرسال شيء لأي خادم. */
object ImageConverter {

    data class Result(val uri: Uri, val inBytes: Long, val outBytes: Long, val width: Int, val height: Int)

    @Suppress("DEPRECATION")
    private fun legacyWebp() = Bitmap.CompressFormat.WEBP

    fun convert(context: Context, source: Uri, percent: Int, format: ImageFormat, quality: Int): Result {
        val resolver = context.contentResolver

        // نقرأ الأبعاد أولاً كي لا نفك صورة ضخمة كاملة في الذاكرة
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("not an image")

        val (targetW, targetH) = ImagePlan.targetSize(bounds.outWidth, bounds.outHeight, percent)
        val options = BitmapFactory.Options().apply {
            inSampleSize = ImagePlan.sampleSize(bounds.outWidth, bounds.outHeight, targetW, targetH)
        }
        var bitmap = resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("decode failed")
        if (bitmap.width != targetW || bitmap.height != targetH) {
            bitmap = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        }

        // الصور من الكاميرا تحمل اتجاهها في EXIF؛ بدون تدويرها تخرج جانبية بعد إعادة الترميز
        val degrees = try {
            resolver.openInputStream(source)?.use {
                ImagePlan.rotationDegrees(
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                )
            } ?: 0
        } catch (e: Exception) {
            0
        }
        if (degrees != 0) {
            val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
            bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }

        // JPEG لا يدعم الشفافية: نضع الصورة على خلفية بيضاء بدل خلفية سوداء
        if (format == ImageFormat.JPEG && bitmap.hasAlpha()) {
            val flat = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(flat)
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(bitmap, 0f, 0f, null)
            bitmap = flat
        }

        val compressFormat = when (format) {
            ImageFormat.JPEG -> Bitmap.CompressFormat.JPEG
            ImageFormat.PNG -> Bitmap.CompressFormat.PNG
            ImageFormat.WEBP -> if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else legacyWebp()
        }
        val name = ImagePlan.outputName(MediaImages.displayName(context, source), format.extension)
        val finalBitmap = bitmap
        val uri = MediaImages.save(context, name, format.mime) { out ->
            if (!finalBitmap.compress(compressFormat, quality.coerceIn(10, 100), out)) throw IOException("compress failed")
        }
        return Result(uri, MediaImages.sizeOf(context, source), MediaImages.sizeOf(context, uri), finalBitmap.width, finalBitmap.height)
    }
}
