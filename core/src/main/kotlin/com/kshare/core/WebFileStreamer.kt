package com.kshare.core

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal class HeaderLimitExceededException : IOException("HTTP headers exceed safety limit")

internal fun webTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

internal object WebFileStreamer {
    const val MAX_UPLOAD_BYTES = 4L * 1024L * 1024L * 1024L

    fun resolveSharedFile(ctx: Context, uri: Uri, index: Int): WebSharedFile {
        val (name, size) = if (uri.scheme == "file") {
            val f = File(uri.path ?: "")
            (f.name.ifBlank { "file_$index" }) to f.length()
        } else {
            var n: String? = null
            var s = -1L
            runCatching {
                ctx.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null,
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val si = c.getColumnIndex(OpenableColumns.SIZE)
                        if (ni >= 0) n = c.getString(ni)
                        if (si >= 0) s = c.getLong(si)
                    }
                }
            }
            (n?.ifBlank { null } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file_$index") to s
        }
        val (mime, media) = detectMimeAndMedia(name)
        val preview = readTextPreview(ctx, uri, name, size)
        return WebSharedFile(
            uri = uri,
            name = name,
            size = size,
            mimeType = mime,
            mediaType = media,
            textPreview = preview,
        )
    }

    fun serveWebAsset(
        ctx: Context,
        output: OutputStream,
        relativePath: String,
        headOnly: Boolean,
    ): Boolean {
        val normalized = relativePath.trimStart('/')
        if (normalized.isEmpty() || normalized.contains("..") || normalized.contains('\\')) {
            return false
        }
        val bytes = runCatching {
            ctx.assets.open(normalized).use { it.readBytes() }
        }.getOrNull() ?: return false

        val mime = detectAssetMime(normalized)
        val cache = if (normalized.endsWith(".html")) "no-store" else "private, max-age=300"
        val header = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: $mime\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "X-Content-Type-Options: nosniff\r\n" +
            "Cache-Control: $cache\r\n" +
            "Connection: close\r\n\r\n"
        output.write(header.toByteArray(StandardCharsets.UTF_8))
        if (!headOnly) output.write(bytes)
        output.flush()
        return true
    }

    fun streamFile(
        ctx: Context,
        output: OutputStream,
        item: WebSharedFile,
        rangeHeader: String?,
        headOnly: Boolean,
        inline: Boolean,
        onDownloadStart: (String) -> Unit,
        onDownloadEnd: (Boolean) -> Unit,
    ) {
        val total = item.size
        val encoded = URLEncoder.encode(item.name, "UTF-8").replace("+", "%20")
        val safeAscii = item.name.replace(Regex("[^\\x20-\\x7E]"), "_").replace("\"", "")

        var start = 0L
        var end = if (total > 0L) total - 1L else -1L
        var isPartial = false

        if (rangeHeader != null && total > 0L && rangeHeader.startsWith("bytes=")) {
            val spec = rangeHeader.removePrefix("bytes=").substringBefore(',').trim()
            val dash = spec.indexOf('-')
            if (dash >= 0) {
                val sPart = spec.substring(0, dash).trim()
                val ePart = spec.substring(dash + 1).trim()
                val parsedStart = sPart.toLongOrNull()
                val parsedEnd = ePart.toLongOrNull()
                if (parsedStart != null) {
                    start = parsedStart.coerceIn(0L, total - 1L)
                    end = (parsedEnd ?: (total - 1L)).coerceIn(start, total - 1L)
                    isPartial = true
                } else if (parsedEnd != null && parsedEnd > 0L) {
                    start = (total - parsedEnd).coerceAtLeast(0L)
                    end = total - 1L
                    isPartial = true
                }
            }
        }

        val contentLen = if (total > 0L) (end - start + 1L) else -1L
        val contentType = if (inline) item.mimeType else "application/octet-stream"
        val dispType = if (inline) "inline" else "attachment"

        val sb = StringBuilder()
            .append(if (isPartial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
            .append("Content-Type: ").append(contentType).append("\r\n")
            .append("Content-Disposition: ").append(dispType).append("; filename=\"").append(safeAscii)
            .append("\"; filename*=UTF-8''").append(encoded).append("\r\n")
            .append("Accept-Ranges: bytes\r\n")
            .append("X-Content-Type-Options: nosniff\r\n")
            .append(if (inline) "Cache-Control: private, max-age=60\r\n" else "Cache-Control: no-store\r\n")
        if (isPartial && total > 0L) {
            sb.append("Content-Range: bytes ").append(start).append('-').append(end).append('/').append(total).append("\r\n")
        }
        if (contentLen >= 0L) {
            sb.append("Content-Length: ").append(contentLen).append("\r\n")
        }
        sb.append("Connection: close\r\n\r\n")

        if (headOnly) {
            output.write(sb.toString().toByteArray(StandardCharsets.UTF_8))
            output.flush()
            return
        }

        val stream = openUriStream(ctx, item.uri) ?: run {
            sendText(output, "404 Not Found", "text/plain; charset=utf-8", "File unavailable")
            return
        }

        if (!inline) onDownloadStart(item.name)
        var completed = false
        try {
            stream.use { ins ->
                output.write(sb.toString().toByteArray(StandardCharsets.UTF_8))
                if (start > 0L) skipFully(ins, start)
                val buffer = ByteArray(65_536)
                var remaining = contentLen
                while (remaining < 0L || remaining > 0L) {
                    val toRead = if (remaining < 0L) buffer.size else minOf(buffer.size.toLong(), remaining).toInt()
                    val n = ins.read(buffer, 0, toRead)
                    if (n <= 0) break
                    output.write(buffer, 0, n)
                    if (remaining > 0L) remaining -= n
                }
                output.flush()
                completed = !isPartial || (total > 0L && end >= total - 1L)
            }
        } finally {
            if (!inline) onDownloadEnd(completed)
        }
    }

    fun streamZip(
        ctx: Context,
        output: OutputStream,
        sharedFiles: List<WebSharedFile>,
        headOnly: Boolean,
        onDownloadStart: (String) -> Unit,
        onDownloadEnd: (Boolean) -> Unit,
    ) {
        val header = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: application/zip\r\n" +
            "Content-Disposition: attachment; filename=\"K-Share_Files.zip\"\r\n" +
            "X-Content-Type-Options: nosniff\r\n" +
            "Cache-Control: no-store\r\n" +
            "Connection: close\r\n\r\n"
        output.write(header.toByteArray(StandardCharsets.UTF_8))
        if (headOnly) {
            output.flush()
            return
        }

        onDownloadStart("K-Share_Files.zip")
        var completed = false
        try {
            ZipOutputStream(output).use { zos ->
                val used = HashSet<String>()
                val buffer = ByteArray(65_536)
                for (item in sharedFiles) {
                    val ins = openUriStream(ctx, item.uri) ?: continue
                    var entryName = item.name
                    if (!used.add(entryName)) {
                        entryName = "${used.size}_$entryName"
                    }
                    zos.putNextEntry(ZipEntry(entryName))
                    ins.use {
                        while (true) {
                            val n = it.read(buffer)
                            if (n <= 0) break
                            zos.write(buffer, 0, n)
                        }
                    }
                    zos.closeEntry()
                }
                zos.finish()
            }
            output.flush()
            completed = true
        } finally {
            onDownloadEnd(completed)
        }
    }

    fun saveUploadedStream(
        ctx: Context,
        input: InputStream,
        rawName: String,
        expectedLength: Long,
    ): WebReceivedItem? {
        if (expectedLength < 0L || expectedLength > MAX_UPLOAD_BYTES) return null
        val cleanName = sanitizeUploadName(rawName)

        val resolver = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, cleanName)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/K-Share")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        var written = 0L
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                val buffer = ByteArray(65_536)
                var remaining = expectedLength
                while (remaining > 0L) {
                    val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                    val n = input.read(buffer, 0, toRead)
                    if (n <= 0) break
                    out.write(buffer, 0, n)
                    written += n
                    remaining -= n
                }
                out.flush()
            } ?: throw IOException("Output stream unavailable")

            if (written != expectedLength) {
                throw IOException("Incomplete upload: expected $expectedLength, received $written")
            }

            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            WebReceivedItem(
                id = System.nanoTime(),
                name = cleanName,
                size = written,
                uri = uri,
            )
        } catch (_: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    fun sendText(
        output: OutputStream,
        status: String,
        contentType: String,
        body: String,
        headOnly: Boolean = false,
        extraHeaders: String = "",
    ) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val header = "HTTP/1.1 $status\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "X-Content-Type-Options: nosniff\r\n" +
            "Cache-Control: no-store\r\n" +
            extraHeaders +
            "Connection: close\r\n\r\n"
        output.write(header.toByteArray(StandardCharsets.UTF_8))
        if (!headOnly) output.write(bytes)
        output.flush()
    }

    fun readAsciiLine(input: InputStream, maxBytes: Int): String? {
        val out = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (out.size() == 0) null else out.toString("UTF-8")
            }
            if (b == '\n'.code) {
                val bytes = out.toByteArray()
                val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, StandardCharsets.UTF_8)
            }
            if (out.size() >= maxBytes) {
                throw HeaderLimitExceededException()
            }
            out.write(b)
            prev = b
        }
    }

    fun queryParam(query: String, key: String): String? {
        if (query.isEmpty()) return null
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq > 0 && pair.substring(0, eq) == key) {
                return pair.substring(eq + 1)
            }
        }
        return null
    }

    fun jsonEscape(s: String): String =
        s.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "")
            .replace("\t", "\\t")

    private fun sanitizeUploadName(rawName: String): String {
        val clean = rawName
            .replace('\\', '/')
            .substringAfterLast('/')
            .replace(Regex("[\\u0000-\\u001F\\u007F\\u202A-\\u202E\\u2066-\\u2069]"), "")
            .replace(Regex("[<>:\"/\\\\|?*]"), "_")
            .trim()
            .trimStart('.')
            .trim()
        return if (clean.isEmpty() || clean == "." || clean == "..") {
            "file_${System.currentTimeMillis()}"
        } else {
            clean.take(180)
        }
    }

    private fun detectAssetMime(path: String): String =
        when (path.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
            "html" -> "text/html; charset=utf-8"
            "css" -> "text/css; charset=utf-8"
            "js", "mjs" -> "application/javascript; charset=utf-8"
            "json", "webmanifest" -> "application/json; charset=utf-8"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "ico" -> "image/x-icon"
            else -> "application/octet-stream"
        }

    private fun detectMimeAndMedia(name: String): Pair<String, String> =
        when (name.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
            "jpg", "jpeg" -> "image/jpeg" to "image"
            "png" -> "image/png" to "image"
            "webp" -> "image/webp" to "image"
            "gif" -> "image/gif" to "image"
            "bmp" -> "image/bmp" to "image"
            "svg" -> "image/svg+xml" to "image"
            "mp4", "m4v" -> "video/mp4" to "video"
            "webm" -> "video/webm" to "video"
            "mov" -> "video/quicktime" to "video"
            "mkv" -> "video/x-matroska" to "video"
            "3gp" -> "video/3gpp" to "video"
            "mp3" -> "audio/mpeg" to "audio"
            "m4a" -> "audio/mp4" to "audio"
            "wav" -> "audio/wav" to "audio"
            "ogg", "opus" -> "audio/ogg" to "audio"
            "flac" -> "audio/flac" to "audio"
            "txt", "md", "log", "json", "csv" -> "text/plain; charset=utf-8" to "text"
            else -> "application/octet-stream" to "other"
        }

    private fun readTextPreview(ctx: Context, uri: Uri, name: String, size: Long): String? {
        if (!name.endsWith(".txt", ignoreCase = true)) return null
        if (size > 65_536L) return null
        return runCatching {
            openUriStream(ctx, uri)?.use { ins ->
                val buf = ByteArray(16_384)
                val out = ByteArrayOutputStream()
                var total = 0
                while (total < 16_384) {
                    val n = ins.read(buf, 0, minOf(buf.size, 16_384 - total))
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    total += n
                }
                out.toString("UTF-8").trim().ifEmpty { null }
            }
        }.getOrNull()
    }

    private fun openUriStream(ctx: Context, uri: Uri): InputStream? {
        if (uri.scheme == "file") {
            val f = File(uri.path ?: return null)
            return runCatching { FileInputStream(f) }.getOrNull()
        }
        return runCatching { ctx.contentResolver.openInputStream(uri) }.getOrNull()
    }

    private fun skipFully(ins: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val buf = ByteArray(16_384)
        while (remaining > 0L) {
            val skipped = ins.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val n = ins.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                if (n <= 0) break
                remaining -= n
            }
        }
    }
}
