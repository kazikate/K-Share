package com.kshare.core

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

internal data class ResumeSession(
    val key: String,
    val quickHash: String,
    val totalSize: Long,
    val chunkSize: Int,
    val partFile: File,
    val metaFile: File,
    val resumeOffset: Long,
)

private data class ResumeMeta(
    val hash: String,
    val size: Long,
    val verified: Long,
)

/**
 * Kesilen aktarımların geçici `.part` dosyalarını ve doğrulanan bayt kayıtlarını (`.meta`)
 * yönetir. Eski/terk edilmiş yarım dosyaları 24 saat sonra otomatik temizler.
 */
internal class ResumeStore internal constructor(
    private val baseDir: File,
    private val context: Context? = null,
) {
    constructor(context: Context) : this(File(context.cacheDir, "kshare_partial"), context)

    private val dir: File
        get() = baseDir.apply { mkdirs() }

    private val activeKeys = ConcurrentHashMap.newKeySet<String>()

    fun cleanupExpired(nowMs: Long = System.currentTimeMillis()) {
        dir.listFiles()?.forEach { f ->
            if (nowMs - f.lastModified() > EXPIRE_MS) {
                val baseKey = f.name.substringBeforeLast('.')
                if (baseKey !in activeKeys) {
                    runCatching { f.delete() }
                }
            }
        }
    }

    /**
     * Dosya boyutu + baş/orta/son 64 KB bloklarından hızlı parmak izi üretir (< 5 ms).
     * Aynı dosyanın kaldığı yerden devam ettirilmesi için eşleştirme anahtarıdır.
     */
    fun computeQuickFingerprint(uri: Uri, size: Long): String {
        val ctx = requireNotNull(context) { "Uri işlemi için Context gerekli" }
        val md = MessageDigest.getInstance("SHA-256")
        md.update("KSHARE_FP_V1|$size|".toByteArray(StandardCharsets.UTF_8))

        if (size > 0L) {
            val sampleLen = minOf(SAMPLE_BYTES.toLong(), size).toInt()
            val buf = ByteArray(sampleLen)
            var hashed = false

            runCatching {
                ctx.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    FileInputStream(pfd.fileDescriptor).use { fis ->
                        val ch = fis.channel
                        val offsets = linkedSetOf(
                            0L,
                            ((size / 2L) - (sampleLen / 2L)).coerceAtLeast(0L),
                            (size - sampleLen).coerceAtLeast(0L),
                        )
                        for (off in offsets) {
                            ch.position(off)
                            val n = readUpTo(fis, buf, sampleLen)
                            if (n > 0) md.update(buf, 0, n)
                        }
                        hashed = true
                    }
                }
            }

            if (!hashed) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use { ins ->
                        val n = readUpTo(ins, buf, sampleLen)
                        if (n > 0) md.update(buf, 0, n)
                    }
                }
            }
        }

        return md.digest().joinToString("") { b -> String.format(Locale.US, "%02x", b) }
    }

    fun computeUriSha256(uri: Uri, expectedSize: Long): ByteArray {
        val ctx = requireNotNull(context) { "Uri işlemi için Context gerekli" }
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(256 * 1024)
        var total = 0L
        (ctx.contentResolver.openInputStream(uri) ?: throw IOException("Dosya okunamadı")).use { ins ->
            while (total < expectedSize) {
                val n = ins.read(buf, 0, minOf(buf.size.toLong(), expectedSize - total).toInt())
                if (n <= 0) break
                md.update(buf, 0, n)
                total += n
            }
        }
        if (total != expectedSize) throw IOException("Dosya boyutu hash sırasında değişti")
        return md.digest()
    }

    fun computeFileSha256(file: File): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(256 * 1024)
        FileInputStream(file).use { ins ->
            while (true) {
                val n = ins.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest()
    }

    fun prepareReceive(quickHash: String, totalSize: Long, chunkSize: Int): ResumeSession {
        val cleanHash = quickHash.filter { it in '0'..'9' || it in 'a'..'f' }.take(40)
            .ifEmpty { "tmp_${System.nanoTime()}" }
        var key = cleanHash
        if (!activeKeys.add(key)) {
            key = "${cleanHash}_${System.nanoTime()}"
            activeKeys.add(key)
        }

        val partFile = File(dir, "$key.part")
        val metaFile = File(dir, "$key.meta")

        var resumeOffset = 0L
        if (key == cleanHash && partFile.exists() && metaFile.exists() && totalSize > 0L) {
            val saved = runCatching { parseMeta(metaFile.readText(StandardCharsets.UTF_8)) }.getOrNull()
            val actualLen = partFile.length()

            if (saved != null && saved.hash == quickHash && saved.size == totalSize && saved.verified > 0L) {
                val usable = minOf(saved.verified, actualLen, totalSize)
                val aligned = if (usable >= totalSize) {
                    (totalSize / chunkSize) * chunkSize
                } else {
                    (usable / chunkSize) * chunkSize
                }
                if (aligned in 1L until totalSize) {
                    resumeOffset = aligned
                }
            }
        }

        if (resumeOffset == 0L) {
            runCatching { partFile.delete() }
            runCatching { metaFile.delete() }
        }

        return ResumeSession(
            key = key,
            quickHash = quickHash,
            totalSize = totalSize,
            chunkSize = chunkSize,
            partFile = partFile,
            metaFile = metaFile,
            resumeOffset = resumeOffset,
        )
    }

    fun recordCheckpoint(session: ResumeSession, verifiedBytes: Long, nowMs: Long = System.currentTimeMillis()) {
        val safeHash = session.quickHash.replace("\\", "").replace("\"", "")
        val json = "{\"hash\":\"$safeHash\",\"size\":${session.totalSize},\"verified\":$verifiedBytes,\"updated\":$nowMs}"
        runCatching {
            session.metaFile.writeText(json, StandardCharsets.UTF_8)
        }
    }

    /** Aktarım tamamlandığında veya kullanıcı iptal ettiğinde yarım dosyayı tamamen siler. */
    fun discard(session: ResumeSession) {
        runCatching { session.partFile.delete() }
        runCatching { session.metaFile.delete() }
        activeKeys.remove(session.key)
    }

    /** Bağlantı kopmasında yarım dosyayı koruyarak kilidi bırakır (sonraki aktarımda devam eder). */
    fun releaseKeepPartial(session: ResumeSession) {
        activeKeys.remove(session.key)
    }

    private fun parseMeta(raw: String): ResumeMeta? {
        val hash = HASH_RE.find(raw)?.groupValues?.getOrNull(1) ?: return null
        val size = SIZE_RE.find(raw)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: return null
        val verified = VERIFIED_RE.find(raw)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: return null
        return ResumeMeta(hash = hash, size = size, verified = verified)
    }

    private fun readUpTo(ins: InputStream, buf: ByteArray, maxLen: Int): Int {
        var total = 0
        while (total < maxLen) {
            val n = ins.read(buf, total, maxLen - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    internal companion object {
        const val SAMPLE_BYTES = 64 * 1024
        const val EXPIRE_MS = 24L * 60L * 60L * 1000L
        private val HASH_RE = Regex("\"hash\"\\s*:\\s*\"([^\"]*)\"")
        private val SIZE_RE = Regex("\"size\"\\s*:\\s*(-?\\d+)")
        private val VERIFIED_RE = Regex("\"verified\"\\s*:\\s*(-?\\d+)")
    }
}
