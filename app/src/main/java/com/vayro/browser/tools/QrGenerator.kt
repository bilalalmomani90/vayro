package com.vayro.browser.tools

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.QRCodeWriter

/** مولّد رمز QR محلي (مكتبة zxing بلا شبكة). */
object QrGenerator {
    const val MAX_CHARS = 1000

    /** يعيد null للنص الفارغ أو الأطول من الحد أو غير القابل للترميز. */
    fun bitmap(text: String, size: Int = 512): Bitmap? {
        if (text.isBlank() || text.length > MAX_CHARS) return null
        val matrix = try {
            QRCodeWriter().encode(
                text, BarcodeFormat.QR_CODE, size, size,
                mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.CHARACTER_SET to "UTF-8")
            )
        } catch (e: WriterException) {
            return null
        }
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            val row = y * size
            for (x in 0 until size) pixels[row + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }
}
