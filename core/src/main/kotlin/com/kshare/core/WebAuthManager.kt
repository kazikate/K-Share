package com.kshare.core

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

internal enum class PinAuthResult { Ok, Wrong, Locked }

internal sealed interface AccessRequestResult {
    data object Approved : AccessRequestResult
    data object RateLimited : AccessRequestResult
    data class Pending(val clientId: String, val updatedPending: List<WebAccessRequest>) : AccessRequestResult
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

internal class WebAuthManager {
    @Volatile var token: String = ""
        private set
    @Volatile var pinEnabled: Boolean = false
    @Volatile var pinCode: String = ""
        private set
    @Volatile var requireApproval: Boolean = true

    private val pinRates = ConcurrentHashMap<String, PinRateState>()
    private val pendingAccess = ConcurrentHashMap<String, WebAccessRequest>()
    private val approvedClients = ConcurrentHashMap<String, Long>()
    private val deniedClients = ConcurrentHashMap<String, Long>()
    private val accessRequestRates = ConcurrentHashMap<String, AccessRequestRateState>()

    fun resetSession() {
        token = generateToken()
        pinCode = generatePin()
        clearTransientState()
    }

    fun clearTransientState() {
        pinRates.clear()
        accessRequestRates.clear()
        pendingAccess.clear()
        approvedClients.clear()
        deniedClients.clear()
    }

    fun updatePinEnabled(enabled: Boolean): String? {
        pinEnabled = enabled
        if (enabled && pinCode.isEmpty()) {
            pinCode = generatePin()
        }
        pinRates.clear()
        return if (enabled) pinCode else null
    }

    fun updateRequireApproval(enabled: Boolean): List<WebAccessRequest> {
        requireApproval = enabled
        if (!enabled) {
            val now = System.currentTimeMillis()
            pendingAccess.keys.forEach { addBoundedRecord(approvedClients, it, now, MAX_APPROVED_CLIENTS) }
            pendingAccess.clear()
            deniedClients.clear()
        }
        return sortedPendingRequests()
    }

    fun approveRequest(requestId: String): List<WebAccessRequest> {
        val now = System.currentTimeMillis()
        cleanupAccessRecords(now)
        pendingAccess.remove(requestId)
        deniedClients.remove(requestId)
        addBoundedRecord(approvedClients, requestId, now, MAX_APPROVED_CLIENTS)
        return sortedPendingRequests()
    }

    fun denyRequest(requestId: String): List<WebAccessRequest> {
        val now = System.currentTimeMillis()
        cleanupAccessRecords(now)
        pendingAccess.remove(requestId)
        approvedClients.remove(requestId)
        addBoundedRecord(deniedClients, requestId, now, MAX_DENIED_CLIENTS)
        return sortedPendingRequests()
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

    fun verifyPin(clientIp: String, entered: String): PinAuthResult {
        val now = System.currentTimeMillis()
        val rate = getPinRate(clientIp, now)
        val locked = synchronized(rate) { now < rate.lockedUntilMs }
        if (locked) return PinAuthResult.Locked

        if (!pinEnabled || constantTimeEquals(entered, pinCode)) {
            synchronized(rate) {
                rate.attempts = 0
                rate.lockedUntilMs = 0L
                rate.lastSeenMs = now
            }
            return PinAuthResult.Ok
        }

        synchronized(rate) {
            rate.attempts += 1
            rate.lastSeenMs = now
            if (rate.attempts >= MAX_PIN_ATTEMPTS) {
                rate.lockedUntilMs = now + PIN_LOCKOUT_MS
                rate.attempts = 0
            }
        }
        return PinAuthResult.Wrong
    }

    fun isPinAuthorized(headers: Map<String, String>): Boolean {
        if (!pinEnabled) return true
        val expected = pinCode
        val fromHeader = headers["x-kshare-pin"]?.trim()
        if (fromHeader != null && constantTimeEquals(fromHeader, expected)) return true
        val fromCookie = readCookie(headers, "kshare_pin")
        if (fromCookie != null && constantTimeEquals(fromCookie, expected)) return true
        return false
    }

    fun clientApprovalStatus(headers: Map<String, String>): String {
        if (!requireApproval) return "approved"
        val cid = readCookie(headers, "kshare_client") ?: return "none"
        cleanupAccessRecords()
        return when {
            approvedClients.containsKey(cid) -> "approved"
            pendingAccess.containsKey(cid) -> "pending"
            deniedClients.containsKey(cid) -> "denied"
            else -> "none"
        }
    }

    fun requestAccess(clientIp: String, headers: Map<String, String>): AccessRequestResult {
        if (!requireApproval) return AccessRequestResult.Approved
        val now = System.currentTimeMillis()
        cleanupAccessRecords(now)
        val existingCid = readCookie(headers, "kshare_client")
        if (existingCid != null && approvedClients.containsKey(existingCid)) {
            return AccessRequestResult.Approved
        }
        val cid = if (existingCid != null && existingCid.length in 8..32 && existingCid.all { it.isLetterOrDigit() }) {
            existingCid
        } else {
            generateClientId()
        }
        if (!allowAccessRequest(clientIp, now)) {
            return AccessRequestResult.RateLimited
        }
        deniedClients.remove(cid)
        if (!pendingAccess.containsKey(cid)) {
            pendingAccess.entries.removeIf { it.value.ip == clientIp }
            if (pendingAccess.size >= MAX_PENDING_REQUESTS) {
                val oldest = pendingAccess.values.minByOrNull { it.requestedAt }
                if (oldest != null) pendingAccess.remove(oldest.id)
            }
            val customClient = headers["x-kshare-client"]
                ?.replace(Regex("[\\u0000-\\u001F\\u007F]"), "")
                ?.trim()
                ?.take(40)
                ?.ifEmpty { null }
            val label = customClient ?: parseUserAgentLabel(headers["user-agent"])
            pendingAccess[cid] = WebAccessRequest(
                id = cid,
                ip = clientIp,
                clientLabel = label,
                requestedAt = now,
            )
        }
        return AccessRequestResult.Pending(cid, sortedPendingRequests())
    }

    fun matchesTokenPrefix(path: String): Boolean {
        val prefix = "/$token"
        if (path.length < prefix.length) return false
        if (path.length > prefix.length && path[prefix.length] != '/') return false
        return constantTimeEquals(path.substring(0, prefix.length), prefix)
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

    private fun allowAccessRequest(clientIp: String, now: Long): Boolean {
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
        private const val MAX_PIN_ATTEMPTS = 5
        private const val PIN_LOCKOUT_MS = 30_000L
        private const val MAX_TRACKED_PIN_IPS = 256
        private const val MAX_PENDING_REQUESTS = 20
        private const val MAX_APPROVED_CLIENTS = 100
        private const val MAX_DENIED_CLIENTS = 100
        private const val APPROVED_CLIENT_TTL_MS = 30 * 60 * 1000L
        private const val DENIED_CLIENT_TTL_MS = 5 * 60 * 1000L
        private const val ACCESS_RATE_WINDOW_MS = 60_000L
        private const val MAX_ACCESS_REQUESTS_PER_WINDOW = 5
        private const val MAX_TRACKED_ACCESS_IPS = 256
        private const val ACCESS_RATE_STATE_TTL_MS = 10 * 60 * 1000L

        fun constantTimeEquals(a: String, b: String): Boolean =
            MessageDigest.isEqual(a.toByteArray(StandardCharsets.UTF_8), b.toByteArray(StandardCharsets.UTF_8))

        fun generateToken(): String {
            val chars = "abcdefghjkmnpqrstuvwxyz23456789"
            val rnd = SecureRandom()
            return (1..10).map { chars[rnd.nextInt(chars.length)] }.joinToString("")
        }

        fun generatePin(): String {
            val rnd = SecureRandom()
            return String.format(Locale.US, "%04d", rnd.nextInt(10_000))
        }

        fun generateClientId(): String {
            val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
            val rnd = SecureRandom()
            return (1..20).map { chars[rnd.nextInt(chars.length)] }.joinToString("")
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
    }
}
