package com.kshare.phone

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream

/**
 * ZIP arşivlerini Zip Slip (dizin geçişi) ve ZIP-bomb saldırılarına karşı
 * boyut/girdi/sıkıştırma oranı sınırlarıyla güvenli şekilde çıkarır.
 */
internal object ZipSafety {

    private const val MAX_ENTRIES = 2_048
    private const val MAX_TOTAL_BYTES = 1_500L * 1024L * 1024L
    private const val MAX_SINGLE_FILE_BYTES = 1_024L * 1024L * 1024L
    private const val MAX_COMPRESSION_RATIO = 100.0
    private const val RATIO_CHECK_THRESHOLD = 10L * 1024L * 1024L

    fun extractZipHere(zipFile: File): File? {
        if (!zipFile.exists() || !zipFile.isFile) return null
        val parent = zipFile.parentFile ?: return null
        val baseName = zipFile.nameWithoutExtension
            .replace(Regex("[<>:\"/\\\\|?*\\u0000-\\u001F]"), "_")
            .trim()
            .trimStart('.')
            .ifEmpty { "extracted" }

        val destDir = uniqueDirectory(parent, baseName)
        if (!destDir.mkdirs() && !destDir.isDirectory) return null

        val destCanonical = runCatching { destDir.canonicalPath }.getOrNull() ?: return null
        val destPrefix = if (destCanonical.endsWith(File.separator)) destCanonical else "$destCanonical${File.separator}"

        return try {
            var entryCount = 0
            var totalWritten = 0L
            val buf = ByteArray(64 * 1024)

            ZipInputStream(BufferedInputStream(FileInputStream(zipFile), 64 * 1024)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (++entryCount > MAX_ENTRIES) {
                        throw IOException("Arşiv izin verilen dosya sayısı sınırını aşıyor.")
                    }

                    val normalizedName = entry.name.replace('\\', '/')
                    if (normalizedName.contains('\u0000')) {
                        throw IOException("Geçersiz arşiv girdisi.")
                    }

                    val outFile = File(destDir, normalizedName).canonicalFile
                    if (outFile.path != destCanonical && !outFile.path.startsWith(destPrefix)) {
                        throw IOException("Güvenlik ihlali: arşiv hedef klasör dışına çıkmaya çalıştı.")
                    }

                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        var entryWritten = 0L
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                val n = zis.read(buf)
                                if (n <= 0) break
                                entryWritten += n
                                totalWritten += n
                                if (entryWritten > MAX_SINGLE_FILE_BYTES || totalWritten > MAX_TOTAL_BYTES) {
                                    throw IOException("Arşiv izin verilen toplam boyut sınırını aşıyor.")
                                }
                                if (entryWritten > RATIO_CHECK_THRESHOLD && entry.compressedSize > 0L) {
                                    val ratio = entryWritten.toDouble() / entry.compressedSize.toDouble()
                                    if (ratio > MAX_COMPRESSION_RATIO) {
                                        throw IOException("Şüpheli sıkıştırma oranı (ZIP-bomb koruması).")
                                    }
                                }
                                fos.write(buf, 0, n)
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }
            destDir
        } catch (_: Throwable) {
            runCatching { destDir.deleteRecursively() }
            null
        }
    }

    private fun uniqueDirectory(parent: File, baseName: String): File {
        var candidate = File(parent, baseName)
        var index = 2
        while (candidate.exists()) {
            candidate = File(parent, "$baseName ($index)")
            index++
        }
        return candidate
    }
}
