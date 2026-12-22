package com.kshare.core

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.BufferedOutputStream
import java.io.EOFException
import java.io.InputStream

/** Alınan dosyaları İndirilenler/K-Share klasörüne güvenli adla kaydeder (depolama izni gerekmez). */
internal class FileSaver(private val context: Context) {

    private fun newEntry(safeName: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safeName)
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/K-Share")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
        }
        return context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("MediaStore kaydı oluşturulamadı")
    }

    private fun publish(uri: Uri, safeName: String) {
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            val updated = try {
                context.contentResolver.update(uri, values, null, null)
            } catch (_: IllegalStateException) {
                val fallbackValues = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, withUniqueSuffix(safeName))
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                context.contentResolver.update(uri, fallbackValues, null, null)
            }
            if (updated <= 0) error("Dosya MediaStore'da yayımlanamadı")
        }
    }

    private fun withUniqueSuffix(name: String): String {
        val suffix = "_${System.currentTimeMillis() % 1_000_000}"
        val dot = name.lastIndexOf('.')
        return if (dot in 1 until name.length - 1) {
            name.substring(0, dot) + suffix + name.substring(dot)
        } else {
            name + suffix
        }
    }

    private fun discard(uri: Uri) {
        runCatching { context.contentResolver.delete(uri, null, null) }
    }

    fun save(name: String, input: InputStream): Uri {
        val safeName = sanitizeFileName(name)
        val uri = newEntry(safeName)
        try {
            val rawOut = context.contentResolver.openOutputStream(uri) ?: error("Dosya yazılamadı")
            BufferedOutputStream(rawOut, WRITE_BUFFER_BYTES).use { out ->
                input.copyTo(out, WRITE_BUFFER_BYTES)
                out.flush()
            }
            publish(uri, safeName)
            return uri
        } catch (t: Throwable) {
            discard(uri)
            throw t
        }
    }

    /** Tam olarak [size] bayt okuyup yazar; iptal veya hata anında yarım kalan dosyayı siler. */
    fun saveFrom(name: String, size: Long, input: InputStream, onProgress: (Long) -> Unit): Uri {
        if (size < 0L) throw IllegalArgumentException("Geçersiz dosya boyutu: $size")
        val safeName = sanitizeFileName(name)
        val uri = newEntry(safeName)
        try {
            val rawOut = context.contentResolver.openOutputStream(uri) ?: error("Dosya yazılamadı")
            BufferedOutputStream(rawOut, WRITE_BUFFER_BYTES).use { out ->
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
            }
            publish(uri, safeName)
            return uri
        } catch (t: Throwable) {
            discard(uri)
            throw t
        }
    }

    companion object {
        private const val WRITE_BUFFER_BYTES = 512 * 1024
        private const val MAX_NAME_LEN = 180
        private val FORBIDDEN_CHARS = Regex("[<>:\"/\\\\|?*]")
        private val CONTROL_AND_BIDI = Regex("[\\u0000-\\u001F\\u007F\\u202A-\\u202E\\u2066-\\u2069]")

        /**
         * Karşı cihazdan gelen dosya adını dizin geçişi (../), kontrol/BiDi karakterleri
         * ve aşırı uzunluklara karşı güvenli hâle getirir.
         */
        fun sanitizeFileName(raw: String): String {
            val base = raw
                .replace('\\', '/')
                .substringAfterLast('/')
                .replace(CONTROL_AND_BIDI, "")
                .replace(FORBIDDEN_CHARS, "_")
                .trim()
                .trimStart('.')
                .trim()

            if (base.isEmpty() || base == "." || base == "..") {
                return "kshare_${System.currentTimeMillis()}"
            }
            if (base.length <= MAX_NAME_LEN) return base

            val dot = base.lastIndexOf('.')
            return if (dot in 1 until base.length - 1 && base.length - dot <= 16) {
                val ext = base.substring(dot)
                val stem = base.substring(0, (MAX_NAME_LEN - ext.length).coerceAtLeast(1))
                stem + ext
            } else {
                base.take(MAX_NAME_LEN)
            }
        }
    }
}
