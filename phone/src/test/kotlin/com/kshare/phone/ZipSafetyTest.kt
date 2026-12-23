package com.kshare.phone

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/**
 * ZIP ve APK Bundle (.apks/.xapk/.apkm) arşivlerini Zip Slip (dizin geçişi) ve
 * ZIP-bomb saldırılarına karşı boyut/girdi/sıkıştırma oranı/süre sınırlarıyla
 * güvenli şekilde çıkarır.
 */
internal object ZipSafety {

    const val MAX_ENTRIES = 2_048
    const val MAX_BUNDLE_APKS = 64
    const val MAX_TOTAL_BYTES = 1_500L * 1024L * 1024L
    const val MAX_SINGLE_FILE_BYTES = 1_024L * 1024L * 1024L
    const val MAX_COMPRESSION_RATIO = 100.0
    const val RATIO_CHECK_THRESHOLD = 10L * 1024L * 1024L
    private const val MAX_EXTRACT_DURATION_NS = 60L * 1_000_000_000L

    private class CountingInputStream(private val delegate: InputStream) : InputStream() {
        var bytesRead: Long = 0L
            private set

        override fun read(): Int {
            val b = delegate.read()
            if (b != -1) bytesRead++
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = delegate.read(b, off, len)
            if (n > 0) bytesRead += n
            return n
        }

        override fun skip(n: Long): Long {
            val skipped = delegate.skip(n)
            if (skipped > 0) bytesRead += skipped
            return skipped
        }

        override fun available(): Int = delegate.available()

        override fun close() = delegate.close()
    }

    fun copyWithLimit(
        input: InputStream,
        output: OutputStream,
        maxBytes: Long,
    ): Long {
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) {
                throw IOException("Dosya izin verilen boyut sınırını aşıyor.")
            }
            output.write(buf, 0, n)
        }
        return total
    }

    /**
     * .apks / .xapk / .apkm arşivinden yalnızca .apk girdilerini güvenlik sınırlarıyla çıkarır.
     * Dizin girdileri ve APK olmayan girdiler de diske yazılmadan kontrollü biçimde tüketilir;
     * böylece closeEntry() üzerinden toplam boyut, sıkıştırma oranı ve süre sınırları baypas edilemez.
     */
    fun extractApkBundle(
        rawStream: InputStream,
        destDir: File,
        maxEntries: Int = MAX_ENTRIES,
        maxTotalBytes: Long = MAX_TOTAL_BYTES,
        maxSingleFileBytes: Long = MAX_SINGLE_FILE_BYTES,
        ratioCheckThreshold: Long = RATIO_CHECK_THRESHOLD,
        maxCompressionRatio: Double = MAX_COMPRESSION_RATIO,
        maxDurationNs: Long = MAX_EXTRACT_DURATION_NS,
    ): List<File> {
        if (!destDir.exists() && !destDir.mkdirs()) {
            throw IOException("Geçici kurulum klasörü oluşturulamadı.")
        }
        val destCanonical = destDir.canonicalPath
        val destPrefix = if (destCanonical.endsWith(File.separator)) destCanonical else "$destCanonical${File.separator}"
        val deadlineNs = System.nanoTime() + maxDurationNs

        val extracted = ArrayList<File>()
        val buf = ByteArray(64 * 1024)
        var scannedEntries = 0
        var totalDecompressed = 0L

        val counting = CountingInputStream(BufferedInputStream(rawStream, 64 * 1024))
        ZipInputStream(counting).use { zis ->
            while (true) {
                if (System.nanoTime() > deadlineNs) {
                    throw IOException("Paket çıkarma zaman aşımına uğradı.")
                }
                val entry = zis.nextEntry ?: break
                val entryStartCompressed = counting.bytesRead
                if (++scannedEntries > maxEntries) {
                    throw IOException("Arşiv izin verilen dosya sayısı sınırını aşıyor.")
                }

                val normalizedName = entry.name.replace('\\', '/')
                if (normalizedName.contains('\u0000') || normalizedName.contains("..")) {
                    throw IOException("Geçersiz arşiv girdisi.")
                }

                if (!entry.isDirectory &&
                    !normalizedName.startsWith("__MACOSX") &&
                    normalizedName.lowercase(Locale.ROOT).endsWith(".apk")
                ) {
                    if (extracted.size >= MAX_BUNDLE_APKS) {
                        throw IOException("Arşiv izin verilen APK sayısı sınırını aşıyor.")
                    }
                    val clean = normalizedName
                        .substringAfterLast('/')
                        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                        .ifBlank { "split.apk" }
                    val outFile = File(destDir, "${extracted.size}_$clean").canonicalFile
                    if (outFile.path != destCanonical && !outFile.path.startsWith(destPrefix)) {
                        throw IOException("Güvenlik ihlali: arşiv hedef klasör dışına çıkmaya çalıştı.")
                    }

                    FileOutputStream(outFile).use { fos ->
                        totalDecompressed = drainEntrySafely(
                            zis = zis,
                            entry = entry,
                            counting = counting,
                            entryStartCompressed = entryStartCompressed,
                            buf = buf,
                            output = fos,
                            totalDecompressed = totalDecompressed,
                            maxTotalBytes = maxTotalBytes,
                            maxSingleFileBytes = maxSingleFileBytes,
                            ratioCheckThreshold = ratioCheckThreshold,
                            maxCompressionRatio = maxCompressionRatio,
                            deadlineNs = deadlineNs,
                        )
                    }
                    extracted += outFile
                } else {
                    // Dizin girdileri dahil APK olmayan tüm girdileri kontrollü tüket.
                    totalDecompressed = drainEntrySafely(
                        zis = zis,
                        entry = entry,
                        counting = counting,
                        entryStartCompressed = entryStartCompressed,
                        buf = buf,
                        output = null,
                        totalDecompressed = totalDecompressed,
                        maxTotalBytes = maxTotalBytes,
                        maxSingleFileBytes = maxSingleFileBytes,
                        ratioCheckThreshold = ratioCheckThreshold,
                        maxCompressionRatio = maxCompressionRatio,
                        deadlineNs = deadlineNs,
                    )
                }
                zis.closeEntry()
            }
        }
        return extracted
    }

    fun extractZipHere(
        zipFile: File,
        maxEntries: Int = MAX_ENTRIES,
        maxTotalBytes: Long = MAX_TOTAL_BYTES,
        maxSingleFileBytes: Long = MAX_SINGLE_FILE_BYTES,
        ratioCheckThreshold: Long = RATIO_CHECK_THRESHOLD,
        maxCompressionRatio: Double = MAX_COMPRESSION_RATIO,
        maxDurationNs: Long = MAX_EXTRACT_DURATION_NS,
    ): File? {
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
        val deadlineNs = System.nanoTime() + maxDurationNs

        return try {
            var entryCount = 0
            var totalDecompressed = 0L
            val buf = ByteArray(64 * 1024)

            val counting = CountingInputStream(BufferedInputStream(FileInputStream(zipFile), 64 * 1024))
            ZipInputStream(counting).use { zis ->
                while (true) {
                    if (System.nanoTime() > deadlineNs) {
                        throw IOException("Arşiv çıkarma zaman aşımına uğradı.")
                    }
                    val entry = zis.nextEntry ?: break
                    val entryStartCompressed = counting.bytesRead
                    if (++entryCount > maxEntries) {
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
                        totalDecompressed = drainEntrySafely(
                            zis = zis,
                            entry = entry,
                            counting = counting,
                            entryStartCompressed = entryStartCompressed,
                            buf = buf,
                            output = null,
                            totalDecompressed = totalDecompressed,
                            maxTotalBytes = maxTotalBytes,
                            maxSingleFileBytes = maxSingleFileBytes,
                            ratioCheckThreshold = ratioCheckThreshold,
                            maxCompressionRatio = maxCompressionRatio,
                            deadlineNs = deadlineNs,
                        )
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            totalDecompressed = drainEntrySafely(
                                zis = zis,
                                entry = entry,
                                counting = counting,
                                entryStartCompressed = entryStartCompressed,
                                buf = buf,
                                output = fos,
                                totalDecompressed = totalDecompressed,
                                maxTotalBytes = maxTotalBytes,
                                maxSingleFileBytes = maxSingleFileBytes,
                                ratioCheckThreshold = ratioCheckThreshold,
                                maxCompressionRatio = maxCompressionRatio,
                                deadlineNs = deadlineNs,
                            )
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

    private fun drainEntrySafely(
        zis: ZipInputStream,
        entry: ZipEntry,
        counting: CountingInputStream,
        entryStartCompressed: Long,
        buf: ByteArray,
        output: OutputStream?,
        totalDecompressed: Long,
        maxTotalBytes: Long,
        maxSingleFileBytes: Long,
        ratioCheckThreshold: Long,
        maxCompressionRatio: Double,
        deadlineNs: Long,
    ): Long {
        var entryRead = 0L
        var runningTotal = totalDecompressed
        while (true) {
            if (System.nanoTime() > deadlineNs) {
                throw IOException("Arşiv çıkarma zaman aşımına uğradı.")
            }
            val n = zis.read(buf)
            if (n <= 0) break
            entryRead += n
            runningTotal += n
            if (entryRead > maxSingleFileBytes || runningTotal > maxTotalBytes) {
                throw IOException("Arşiv izin verilen boyut sınırını aşıyor.")
            }
            if (entryRead > ratioCheckThreshold) {
                val compressed = if (entry.compressedSize > 0L) {
                    entry.compressedSize
                } else {
                    (counting.bytesRead - entryStartCompressed).coerceAtLeast(1L)
                }
                val ratio = entryRead.toDouble() / compressed.toDouble()
                if (ratio > maxCompressionRatio) {
                    throw IOException("Şüpheli sıkıştırma oranı (ZIP-bomb koruması).")
                }
            }
            output?.write(buf, 0, n)
        }
        return runningTotal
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
