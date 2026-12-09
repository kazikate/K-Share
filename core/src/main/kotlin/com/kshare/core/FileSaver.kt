package com.kshare.core

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.io.InputStream

/** Saves received files to Downloads/K-Share via MediaStore (no storage permission needed). */
internal class FileSaver(private val context: Context) {
    fun save(name: String, input: InputStream): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/K-Share")
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("MediaStore kaydı oluşturulamadı")
        resolver.openOutputStream(uri)?.use { input.copyTo(it) } ?: error("Dosya yazılamadı")
        return uri
    }
}
