package com.kshare.desktop.net

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

internal data class DesktopResumeSession(
    val key: String,
    val quickHash: String,
    val totalSize: Long,
    val chunkSize: Int,
    val partFile: File,
    val metaFile: File,
    val resumeOffset: Long,
)

private data class DesktopResumeMeta(
    val hash: String,
    val size: Long,
    val verified: Long,
)

internal class DesktopResumeStore(
    private val baseDir: File = File(DesktopStorage.configDir, "partial"),
) {
    private val dir: File get() = baseDir.apply { mkdirs() }
    private val activeKeys = ConcurrentHashMap.newKeySet<String>()
    private val saveLock = Any()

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

    fun computeQuickFingerprint(file: File, size: Long): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update("KSHARE_FP_V1|$size|".toByteArray(StandardCharsets.UTF_8))

        if (size > 0L) {
            val sampleLen = minOf(SAMPLE_BYTES.toLong(), size).toInt()
            val buf = ByteArray(sampleLen)
            RandomAccessFile(file, "r").use { raf ->
                val offsets = linkedSetOf(
                    0L,
                    ((size / 2L) - (sampleLen / 2L)).coerceAtLeast(0L),
                    (size - sampleLen).coerceAtLeast(0L),
                )
                for (off in offsets) {
                    raf.seek(off)
                    val n = readUpTo(raf, buf, sampleLen)
                    if (n > 0) md.update(buf, 0, n)
                }
            }
        }
        return md.digest().joinToString("") { b -> String.format(Locale.US, "%02x", b) }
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

    fun prepareReceive(quickHash: String, totalSize: Long, chunkSize: Int): DesktopResumeSession {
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

        return DesktopResumeSession(key, quickHash, totalSize, chunkSize, partFile, metaFile, resumeOffset)
    }

    fun recordCheckpoint(session: DesktopResumeSession, verifiedBytes: Long, nowMs: Long = System.currentTimeMillis()) {
        val safeHash = session.quickHash.replace("\\", "").replace("\"", "")
        val json = "{\"hash\":\"$safeHash\",\"size\":${session.totalSize},\"verified\":$verifiedBytes,\"updated\":$nowMs}"
        runCatching { session.metaFile.writeText(json, StandardCharsets.UTF_8) }
    }

    fun finalizeToDownloadDir(partFile: File, targetDir: File, fileName: String): File {
        val target = allocateUniqueTarget(targetDir, fileName)
        runCatching {
            Files.move(partFile.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }.onFailure {
            Files.copy(partFile.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            runCatching { partFile.delete() }
        }
        return target
    }

    fun saveStreamToDownloadDir(
        targetDir: File,
        fileName: String,
        size: Long,
        input: InputStream,
        onProgress: (Long) -> Unit,
    ): File {
        val temp = File(dir, "v2_${System.nanoTime()}.part")
        try {
            val buf = ByteArray(256 * 1024)
            var written = 0L
            FileOutputStream(temp).use { out ->
                while (written < size) {
                    val n = input.read(buf, 0, minOf(buf.size.toLong(), size - written).toInt())
                    if (n <= 0) throw IOException("Unexpected end of stream ($fileName)")
                    out.write(buf, 0, n)
                    written += n
                    onProgress(written)
                }
                out.flush()
            }
            return finalizeToDownloadDir(temp, targetDir, fileName)
        } catch (e: Exception) {
            runCatching { temp.delete() }
            throw e
        }
    }

    fun discard(session: DesktopResumeSession) {
        runCatching { session.partFile.delete() }
        runCatching { session.metaFile.delete() }
        activeKeys.remove(session.key)
    }

    fun releaseKeepPartial(session: DesktopResumeSession) {
        activeKeys.remove(session.key)
    }

    private fun allocateUniqueTarget(targetDir: File, rawName: String): File = synchronized(saveLock) {
        targetDir.mkdirs()
        val safe = DesktopProtocol.sanitizeFileName(rawName)
        val dot = safe.lastIndexOf('.')
        val base = if (dot > 0) safe.substring(0, dot) else safe
        val ext = if (dot > 0) safe.substring(dot) else ""

        var candidate = File(targetDir, safe)
        var counter = 1
        while (candidate.exists()) {
            candidate = File(targetDir, "$base ($counter)$ext")
            counter++
        }
        candidate.createNewFile()
        candidate
    }

    private fun parseMeta(raw: String): DesktopResumeMeta? {
        val hash = HASH_RE.find(raw)?.groupValues?.getOrNull(1) ?: return null
        val size = SIZE_RE.find(raw)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: return null
        val verified = VERIFIED_RE.find(raw)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: return null
        return DesktopResumeMeta(hash, size, verified)
    }

    private fun readUpTo(raf: RandomAccessFile, buf: ByteArray, maxLen: Int): Int {
        var total = 0
        while (total < maxLen) {
            val n = raf.read(buf, total, maxLen - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    private companion object {
        const val SAMPLE_BYTES = 64 * 1024
        const val EXPIRE_MS = 24L * 60L * 60L * 1000L
        val HASH_RE = Regex("\"hash\"\\s*:\\s*\"([^\"]*)\"")
        val SIZE_RE = Regex("\"size\"\\s*:\\s*(-?\\d+)")
        val VERIFIED_RE = Regex("\"verified\"\\s*:\\s*(-?\\d+)")
    }
}
