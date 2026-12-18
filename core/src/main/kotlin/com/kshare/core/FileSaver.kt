package com.kshare.core

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.EOFException
import java.io.InputStream

/** Alınan dosyaları İndirilenler/K-Share klasörüne kaydeder (depolama izni gerekmez). */
internal class FileSaver(private val context: Context) {

    private fun newEntry(name: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/K-Share")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
        }
        return context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("MediaStore kaydı oluşturulamadı")
    }

    private fun publish(uri: Uri) {
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            context.contentResolver.update(uri, values, null, null)
        }
    }

    private fun discard(uri: Uri) {
        runCatching { context.contentResolver.delete(uri, null, null) }
    }

    fun save(name: String, input: InputStream): Uri {
        val uri = newEntry(name)
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                input.copyTo(out)
                out.flush()
            } ?: error("Dosya yazılamadı")
            publish(uri)
            return uri
        } catch (t: Throwable) {
            discard(uri)
            throw t
        }
    }

    /** Tam olarak [size] bayt okuyup yazar; iptal veya hata anında yarım kalan dosyayı siler. */
    fun saveFrom(name: String, size: Long, input: InputStream, onProgress: (Long) -> Unit): Uri {
        val uri = newEntry(name)
        try {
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
                out.flush()
            } ?: error("Dosya yazılamadı")
            publish(uri)
            return uri
        } catch (t: Throwable) {
            discard(uri)
            throw t
        }
    }
}
