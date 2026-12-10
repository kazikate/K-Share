package com.kshare.core

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.io.EOFException
import java.io.InputStream

/** Alınan dosyaları İndirilenler/K-Share klasörüne kaydeder (depolama izni gerekmez). */
internal class FileSaver(private val context: Context) {

    private fun newEntry(name: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/K-Share")
        }
        return context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("MediaStore kaydı oluşturulamadı")
    }

    fun save(name: String, input: InputStream): Uri {
        val uri = newEntry(name)
        context.contentResolver.openOutputStream(uri)?.use { input.copyTo(it) } ?: error("Dosya yazılamadı")
        return uri
    }

    /** Tam olarak [size] bayt okuyup yazar; ilerlemeyi bildirir. */
    fun saveFrom(name: String, size: Long, input: InputStream, onProgress: (Long) -> Unit): Uri {
        val uri = newEntry(name)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            val buf = ByteArray(256 * 1024)
            var done = 0L
            while (done < size) {
                val n = input.read(buf, 0, minOf(buf.size.toLong(), size - done).toInt())
                if (n < 0) throw EOFException()
                out.write(buf, 0, n)
                done += n
                onProgress(done)
            }
        } ?: error("Dosya yazılamadı")
        return uri
    }
}
