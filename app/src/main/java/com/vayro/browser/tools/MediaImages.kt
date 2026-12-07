package com.vayro.browser.tools

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.IOException
import java.io.OutputStream

/** حفظ الصور في المعرض (Pictures/VAYRO) دون أذونات تخزين، وقراءة اسم الصورة وحجمها. */
object MediaImages {

    fun save(context: Context, displayName: String, mime: String, write: (OutputStream) -> Unit): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/VAYRO")
            put(MediaStore.Images.Media.IS_PENDING, 1) // مخفية حتى يكتمل الكتابة
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("could not create image")
        try {
            val out = resolver.openOutputStream(uri) ?: throw IOException("could not open output")
            out.use { write(it) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            return uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null) // لا نترك ملفاً ناقصاً
            throw if (e is IOException) e else IOException(e.message)
        }
    }

    fun sizeOf(context: Context, uri: Uri): Long =
        try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        } catch (e: Exception) {
            -1L
        }

    fun displayName(context: Context, uri: Uri): String? =
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (e: Exception) {
            null
        }
}
