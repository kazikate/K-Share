package com.kshare.core

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

internal class HeaderLimitExceededException : IOException("HTTP headers exceed safety limit")

internal sealed interface ParsedHttpRequest {
    data class Ok(
        val method: String,
        val fullPath: String,
        val headers: Map<String, String>,
    ) : ParsedHttpRequest

    data object Empty : ParsedHttpRequest
    data object Malformed : ParsedHttpRequest
    data object UriTooLong : ParsedHttpRequest
    data object HeadersTooLarge : ParsedHttpRequest
}

private class PinRateState(
    var attempts: Int = 0,
    var lockedUntilMs: Long = 0L,
    var lastSeenMs: Long = 0L,
)

private class AccessRequestRateState(
    var windowStartedMs: Long,
    var requests: Int = 0,
    var lastSeenMs: Long,
)

/**
 * Yerel web sunucusu için IP bazlı PIN kilitleme, erişim isteği hız sınırı (HTTP 429)
 * ve süreli (TTL) istemci onay/red kayıtlarını yönetir.
 */
internal class WebAccessGuard {

    private val pinRates = ConcurrentHashMap<String, PinRateState>()
    private val pendingAccess = ConcurrentHashMap<String, WebAccessRequest>()
    private val approvedClients = ConcurrentHashMap<String, Long>()
    private val deniedClients = ConcurrentHashMap<String, Long>()
    private val accessRequestRates = ConcurrentHashMap<String, AccessRequestRateState>()

    fun clearAll() {
        pinRates.clear()
        accessRequestRates.clear()
        pendingAccess.clear()
        approvedClients.clear()
        deniedClients.clear()
    }

    fun clearPinRates() {
        pinRates.clear()
    }

    fun sortedPendingRequests(): List<WebAccessRequest> =
        pendingAccess.values.sortedByDescending { it.requestedAt }

    fun cleanupAccessRecords(now: Long = System.currentTimeMillis()) {
        approvedClients.entries.removeIf { now - it.value >= APPROVED_CLIENT_TTL_MS }
        deniedClients.entries.removeIf { now - it.value >= DENIED_CLIENT_TTL_MS }
        synchronized(accessRequestRates) {
            accessRequestRates.entries.removeIf { now - it.value.lastSeenMs >= ACCESS_RATE_STATE_TTL_MS }
        }
    }

    fun isPinLocked(clientIp: String, now: Long = System.currentTimeMillis()): Boolean {
        val rate = getPinRate(clientIp, now)
        return synchronized(rate) { now < rate.lockedUntilMs }
    }

    fun recordPinSuccess(clientIp: String, now: Long = System.currentTimeMillis()) {
        val rate = getPinRate(clientIp, now)
        synchronized(rate) {
            rate.attempts = 0
            rate.lockedUntilMs = 0L
            rate.lastSeenMs = now
        }
    }

    /** Hatalı PIN denemesini kaydeder; eşiğe ulaşıldıysa IP'yi kilitler ve true döner. */
    fun recordPinFailure(clientIp: String, now: Long = System.currentTimeMillis()): Boolean {
        val rate = getPinRate(clientIp, now)
        return synchronized(rate) {
            rate.attempts += 1
            rate.lastSeenMs = now
            if (rate.attempts >= MAX_PIN_ATTEMPTS) {
                rate.lockedUntilMs = now + PIN_LOCKOUT_MS
                rate.attempts = 0
                true
            } else {
                false
            }
        }
    }

    /** IP bazlı sabit pencereli erişim isteği hız sınırı (dakikada en fazla 5 istek). */
    fun allowAccessRequest(clientIp: String, now: Long = System.currentTimeMillis()): Boolean {
        synchronized(accessRequestRates) {
            accessRequestRates.entries.removeIf {
                now - it.value.lastSeenMs >= ACCESS_RATE_STATE_TTL_MS
            }

            var state = accessRequestRates[clientIp]
            if (state == null) {
                if (accessRequestRates.size >= MAX_TRACKED_ACCESS_IPS) return false
                state = AccessRequestRateState(now, 0, now)
                accessRequestRates[clientIp] = state
            }

            if (now - state.windowStartedMs >= ACCESS_RATE_WINDOW_MS) {
                state.windowStartedMs = now
                state.requests = 0
            }
            state.lastSeenMs = now
            if (state.requests >= MAX_ACCESS_REQUESTS_PER_WINDOW) return false
            state.requests++
            return true
        }
    }

    fun isApproved(clientId: String, now: Long = System.currentTimeMillis()): Boolean {
        cleanupAccessRecords(now)
        return approvedClients.containsKey(clientId)
    }

    fun statusOf(clientId: String?, requireApproval: Boolean, now: Long = System.currentTimeMillis()): String {
        if (!requireApproval) return "approved"
        if (clientId == null) return "none"
        cleanupAccessRecords(now)
        return when {
            approvedClients.containsKey(clientId) -> "approved"
            pendingAccess.containsKey(clientId) -> "pending"
            deniedClients.containsKey(clientId) -> "denied"
            else -> "none"
        }
    }

    fun addPendingRequest(
        clientId: String,
        clientIp: String,
        label: String,
        now: Long = System.currentTimeMillis(),
    ): Boolean {
        deniedClients.remove(clientId)
        if (pendingAccess.containsKey(clientId)) return false
        pendingAccess.entries.removeIf { it.value.ip == clientIp }
        if (pendingAccess.size >= MAX_PENDING_REQUESTS) {
            val oldest = pendingAccess.values.minByOrNull { it.requestedAt }
            if (oldest != null) pendingAccess.remove(oldest.id)
        }
        pendingAccess[clientId] = WebAccessRequest(
            id = clientId,
            ip = clientIp,
            clientLabel = label,
            requestedAt = now,
        )
        return true
    }

    fun approveAllPending(now: Long = System.currentTimeMillis()) {
        pendingAccess.keys.forEach { addBoundedRecord(approvedClients, it, now, MAX_APPROVED_CLIENTS) }
        pendingAccess.clear()
        deniedClients.clear()
    }

    fun approve(requestId: String, now: Long = System.currentTimeMillis()) {
        cleanupAccessRecords(now)
        pendingAccess.remove(requestId)
        deniedClients.remove(requestId)
        addBoundedRecord(approvedClients, requestId, now, MAX_APPROVED_CLIENTS)
    }

    fun deny(requestId: String, now: Long = System.currentTimeMillis()) {
        cleanupAccessRecords(now)
        pendingAccess.remove(requestId)
        approvedClients.remove(requestId)
        addBoundedRecord(deniedClients, requestId, now, MAX_DENIED_CLIENTS)
    }

    private fun addBoundedRecord(
        records: ConcurrentHashMap<String, Long>,
        id: String,
        now: Long,
        maximum: Int,
    ) {
        synchronized(records) {
            records[id] = now
            while (records.size > maximum) {
                val oldest = records.entries.minByOrNull { it.value } ?: break
                records.remove(oldest.key, oldest.value)
            }
        }
    }

    private fun getPinRate(clientIp: String, now: Long): PinRateState {
        pinRates[clientIp]?.let { existing ->
            synchronized(existing) { existing.lastSeenMs = now }
            return existing
        }
        synchronized(pinRates) {
            pinRates[clientIp]?.let { existing ->
                synchronized(existing) { existing.lastSeenMs = now }
                return existing
            }
            if (pinRates.size >= MAX_TRACKED_PIN_IPS) {
                pinRates.entries.removeIf { (_, st) ->
                    synchronized(st) { st.lockedUntilMs <= now && st.attempts == 0 }
                }
            }
            if (pinRates.size >= MAX_TRACKED_PIN_IPS) {
                val victim = pinRates.entries
                    .filter { (_, st) -> synchronized(st) { st.lockedUntilMs <= now } }
                    .minByOrNull { (_, st) -> synchronized(st) { st.lastSeenMs } }
                    ?: pinRates.entries.minByOrNull { (_, st) -> synchronized(st) { st.lockedUntilMs } }
                if (victim != null) {
                    pinRates.remove(victim.key)
                }
            }
            val created = PinRateState(lastSeenMs = now)
            pinRates[clientIp] = created
            return created
        }
    }

    companion object {
        const val MAX_PIN_ATTEMPTS = 5
        const val PIN_LOCKOUT_MS = 30_000L
        const val MAX_TRACKED_PIN_IPS = 256
        const val MAX_PENDING_REQUESTS = 20
        const val MAX_APPROVED_CLIENTS = 100
        const val MAX_DENIED_CLIENTS = 100
        const val APPROVED_CLIENT_TTL_MS = 30 * 60 * 1000L
        const val DENIED_CLIENT_TTL_MS = 5 * 60 * 1000L
        const val ACCESS_RATE_WINDOW_MS = 60_000L
        const val MAX_ACCESS_REQUESTS_PER_WINDOW = 5
        const val MAX_TRACKED_ACCESS_IPS = 256
        const val ACCESS_RATE_STATE_TTL_MS = 10 * 60 * 1000L
    }
}

/**
 * Yerel web sunucusu için HTTP istek ayrıştırma, başlık sınırları, sabit zamanlı
 * karşılaştırma ve dosya adı temizleme yardımcıları.
 */
internal object WebHttpUtils {
    const val MAX_HEADER_LINE_BYTES = 4_096
    const val MAX_HEADER_COUNT = 64
    const val MAX_TOTAL_HEADER_BYTES = 16_384

    fun parseRequest(input: InputStream): ParsedHttpRequest {
        val requestLine = try {
            readAsciiLine(input, MAX_HEADER_LINE_BYTES)
        } catch (_: HeaderLimitExceededException) {
            return ParsedHttpRequest.UriTooLong
        } ?: return ParsedHttpRequest.Empty

        val parts = requestLine.split(' ')
        if (parts.size < 2) return ParsedHttpRequest.Malformed
        val method = parts[0].uppercase(Locale.ROOT)
        val fullPath = parts[1]

        val headers = HashMap<String, String>()
        var headerCount = 0
        var totalHeaderBytes = requestLine.length
        try {
            while (true) {
                val line = readAsciiLine(input, MAX_HEADER_LINE_BYTES) ?: break
                if (line.isEmpty()) break
                headerCount++
                totalHeaderBytes += line.length
                if (headerCount > MAX_HEADER_COUNT || totalHeaderBytes > MAX_TOTAL_HEADER_BYTES) {
                    throw HeaderLimitExceededException()
                }
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase(Locale.ROOT)] =
                        line.substring(colon + 1).trim()
                }
            }
        } catch (_: HeaderLimitExceededException) {
            return ParsedHttpRequest.HeadersTooLarge
        }

        return ParsedHttpRequest.Ok(method, fullPath, headers)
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

    fun readCookie(headers: Map<String, String>, name: String): String? {
        val cookieHeader = headers["cookie"].orEmpty()
        val prefix = "$name="
        for (part in cookieHeader.split(';')) {
            val kv = part.trim()
            if (kv.startsWith(prefix)) {
                return kv.removePrefix(prefix).trim().ifEmpty { null }
            }
        }
        return null
    }

    fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(StandardCharsets.UTF_8), b.toByteArray(StandardCharsets.UTF_8))

    fun constantTimePrefixMatch(path: String, prefix: String): Boolean {
        if (path.length < prefix.length) return false
        if (path.length > prefix.length && path[prefix.length] != '/') return false
        return constantTimeEquals(path.substring(0, prefix.length), prefix)
    }

    fun sanitizeUploadName(rawName: String): String {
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

    fun parseUserAgentLabel(ua: String?): String {
        val s = ua.orEmpty().lowercase(Locale.ROOT)
        val os = when {
            "iphone" in s -> "iPhone"
            "ipad" in s -> "iPad"
            "android" in s -> "Android"
            "windows" in s -> "Windows"
            "mac os" in s || "macintosh" in s -> "macOS"
            "linux" in s -> "Linux"
            else -> webTr("Tarayıcı", "Browser")
        }
        val browser = when {
            "edg/" in s -> "Edge"
            "opr/" in s || "opera" in s -> "Opera"
            "samsungbrowser" in s -> "Samsung Internet"
            "firefox" in s -> "Firefox"
            "chrome" in s || "crios" in s -> "Chrome"
            "safari" in s -> "Safari"
            else -> ""
        }
        return if (browser.isNotEmpty()) "$os · $browser" else os
    }

    fun generateClientId(): String {
        val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        val rnd = SecureRandom()
        return (1..20).map { chars[rnd.nextInt(chars.length)] }.joinToString("")
    }

    fun generateToken(): String {
        val chars = "abcdefghjkmnpqrstuvwxyz23456789"
        val rnd = SecureRandom()
        return (1..10).map { chars[rnd.nextInt(chars.length)] }.joinToString("")
    }

    fun generatePin(): String {
        val rnd = SecureRandom()
        return String.format(Locale.US, "%06d", rnd.nextInt(1_000_000))
    }

    fun detectMimeAndMedia(name: String): Pair<String, String> =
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

    fun skipFully(ins: InputStream, bytesToSkip: Long) {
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

    fun webTr(trText: String, enText: String): String =
        if (Locale.getDefault().language == "tr") trText else enText
}
