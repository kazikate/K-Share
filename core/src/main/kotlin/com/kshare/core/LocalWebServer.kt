package com.kshare.core

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.X509ExtendedKeyManager
import javax.security.auth.x500.X500Principal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class WebSharedFile(
    val uri: Uri,
    val name: String,
    val size: Long,
    val mimeType: String = "application/octet-stream",
    val mediaType: String = "other",
    val textPreview: String? = null,
)

data class WebReceivedItem(
    val id: Long,
    val name: String,
    val size: Long,
    val uri: Uri? = null,
    val text: String? = null,
)

data class WebAccessRequest(
    val id: String,
    val ip: String,
    val clientLabel: String,
    val requestedAt: Long,
)

data class WebServerState(
    val running: Boolean = false,
    val url: String? = null,
    val qrUrl: String? = null,
    val allowUpload: Boolean = true,
    val pinEnabled: Boolean = false,
    val pinCode: String? = null,
    val oneTime: Boolean = false,
    val httpsEnabled: Boolean = false,
    val requireApproval: Boolean = true,
    val pendingRequests: List<WebAccessRequest> = emptyList(),
    val certFingerprint: String? = null,
    val sharedCount: Int = 0,
    val remainingSeconds: Int = 0,
    val activeDownload: String? = null,
    val downloadCount: Int = 0,
    val received: List<WebReceivedItem> = emptyList(),
    val error: String? = null,
)

private class HeaderLimitExceededException : IOException("HTTP headers exceed safety limit")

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
 * Telefon ve Wear OS için ortak yerel Web / Akıllı QR sunucusu.
 * HEAD / Range (206), medya önizleme, canlı indirme takibi, tek seferlik paylaşım,
 * IP bazlı PIN koruması, erişim onay kapısı, TTL + hız sınırı ve yerel HTTPS (TLS) destekler.
 */
class LocalWebServer(private val ctx: Context) {
    private val _state = MutableStateFlow(WebServerState())
    val state: StateFlow<WebServerState> = _state.asStateFlow()

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var sharedFiles: List<WebSharedFile> = emptyList()
    @Volatile private var lastUris: List<Uri> = emptyList()
    @Volatile private var allowUpload: Boolean = true
    @Volatile private var pinEnabled: Boolean = false
    @Volatile private var pinCode: String = ""
    @Volatile private var oneTime: Boolean = false
    @Volatile private var httpsEnabled: Boolean = false
    @Volatile private var requireApproval: Boolean = true
    @Volatile private var certFingerprint: String? = null
    @Volatile private var token: String = ""
    @Volatile private var expiresAtMs: Long = 0L

    private val activeDownloads = AtomicInteger(0)
    private val pinRates = ConcurrentHashMap<String, PinRateState>()
    private val pendingAccess = ConcurrentHashMap<String, WebAccessRequest>()
    private val approvedClients = ConcurrentHashMap<String, Long>()
    private val deniedClients = ConcurrentHashMap<String, Long>()
    private val accessRequestRates = ConcurrentHashMap<String, AccessRequestRateState>()

    private val clientSlots = Semaphore(MAX_CONCURRENT_CLIENTS)
    private val acceptExecutor by lazy {
        Executors.newSingleThreadExecutor { r -> Thread(r, "kshare-web-accept").apply { isDaemon = true } }
    }
    private val clientPool by lazy {
        Executors.newFixedThreadPool(MAX_CONCURRENT_CLIENTS) { r ->
            Thread(r, "kshare-web-client").apply { isDaemon = true }
        }
    }
    private val scheduler by lazy {
        Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "kshare-web-timer").apply { isDaemon = true } }
    }
    @Volatile private var timerTask: ScheduledFuture<*>? = null

    fun start(uris: List<Uri>, allowUploads: Boolean = true, durationSeconds: Int = 600) {
        stop()
        allowUpload = allowUploads
        lastUris = uris
        sharedFiles = uris.mapIndexed { idx, uri -> resolveSharedFile(ctx, uri, idx) }
        token = generateToken()
        pinCode = generatePin()
        pinRates.clear()
        accessRequestRates.clear()
        pendingAccess.clear()
        approvedClients.clear()
        deniedClients.clear()
        startInternal(durationSeconds, preserveSession = false)
    }

    private fun startInternal(durationSeconds: Int, preserveSession: Boolean) {
        val prevState = _state.value
        val ip = findLocalIpv4()
        if (ip == null) {
            certFingerprint = null
            _state.value = WebServerState(
                running = false,
                allowUpload = allowUpload,
                pinEnabled = pinEnabled,
                pinCode = if (pinEnabled) pinCode else null,
                oneTime = oneTime,
                httpsEnabled = httpsEnabled,
                requireApproval = requireApproval,
                pendingRequests = if (preserveSession) sortedPendingRequests() else emptyList(),
                sharedCount = sharedFiles.size,
                downloadCount = if (preserveSession) prevState.downloadCount else 0,
                received = if (preserveSession) prevState.received else emptyList(),
                error = webTr(
                    "Wi-Fi veya Hotspot bağlantısı bulunamadı.",
                    "No Wi-Fi or Hotspot connection found.",
                ),
            )
            return
        }

        val (ss, fingerprint) = createServerSocket(ip, httpsEnabled)
        if (ss == null) {
            certFingerprint = null
            val errMsg = if (httpsEnabled) {
                webTr(
                    "HTTPS (TLS) sunucusu başlatılamadı. Güvenlik için şifresiz HTTP'ye geçilmedi.",
                    "Failed to start HTTPS (TLS) server. Did not fall back to unencrypted HTTP.",
                )
            } else {
                webTr("Yerel sunucu başlatılamadı.", "Failed to start local server.")
            }
            _state.value = WebServerState(
                running = false,
                allowUpload = allowUpload,
                pinEnabled = pinEnabled,
                pinCode = if (pinEnabled) pinCode else null,
                oneTime = oneTime,
                httpsEnabled = httpsEnabled,
                requireApproval = requireApproval,
                pendingRequests = if (preserveSession) sortedPendingRequests() else emptyList(),
                certFingerprint = null,
                sharedCount = sharedFiles.size,
                downloadCount = if (preserveSession) prevState.downloadCount else 0,
                received = if (preserveSession) prevState.received else emptyList(),
                error = errMsg,
            )
            return
        }

        certFingerprint = fingerprint
        bindAndRun(ss, ip, durationSeconds, preserveSession, prevState)
    }

    private fun bindAndRun(
        ss: ServerSocket,
        ip: String,
        durationSeconds: Int,
        preserveSession: Boolean,
        prevState: WebServerState,
    ) {
        serverSocket = ss
        expiresAtMs = System.currentTimeMillis() + durationSeconds * 1000L
        val scheme = if (httpsEnabled) "https" else "http"
        val url = "$scheme://$ip:${ss.localPort}/$token"
        val compactFp = certFingerprint?.replace(":", "")?.lowercase(Locale.US)
        val qrUrl = if (httpsEnabled && !compactFp.isNullOrEmpty()) "$url#fp=$compactFp" else url

        _state.value = WebServerState(
            running = true,
            url = url,
            qrUrl = qrUrl,
            allowUpload = allowUpload,
            pinEnabled = pinEnabled,
            pinCode = if (pinEnabled) pinCode else null,
            oneTime = oneTime,
            httpsEnabled = httpsEnabled,
            requireApproval = requireApproval,
            pendingRequests = if (preserveSession) sortedPendingRequests() else emptyList(),
            certFingerprint = certFingerprint,
            sharedCount = sharedFiles.size,
            remainingSeconds = durationSeconds,
            downloadCount = if (preserveSession) prevState.downloadCount else 0,
            received = if (preserveSession) prevState.received else emptyList(),
        )

        timerTask?.cancel(false)
        timerTask = scheduler.scheduleAtFixedRate(
            {
                cleanupAccessRecords(System.currentTimeMillis())
                val rem = ((expiresAtMs - System.currentTimeMillis()) / 1000L).toInt()
                if (rem <= 0) {
                    stop()
                } else {
                    _state.update { it.copy(remainingSeconds = rem) }
                }
            },
            1L,
            1L,
            TimeUnit.SECONDS,
        )

        acceptExecutor.execute { acceptLoop(ss) }
    }

    private fun createServerSocket(ip: String, useTls: Boolean): Pair<ServerSocket?, String?> {
        val bindAddr = runCatching { InetAddress.getByName(ip) }.getOrNull() ?: return null to null
        if (!useTls) {
            val sock = runCatching {
                ServerSocket(8765, SOCKET_BACKLOG, bindAddr).apply { reuseAddress = true }
            }.getOrElse {
                runCatching { ServerSocket(0, SOCKET_BACKLOG, bindAddr) }.getOrNull()
            }
            return sock to null
        }

        val (sslCtx, fingerprint) = buildLocalTlsContext() ?: return null to null
        val factory = sslCtx.serverSocketFactory
        val sock = runCatching {
            (factory.createServerSocket(8765, SOCKET_BACKLOG, bindAddr) as SSLServerSocket).apply {
                reuseAddress = true
            }
        }.getOrElse {
            runCatching { factory.createServerSocket(0, SOCKET_BACKLOG, bindAddr) as SSLServerSocket }.getOrNull()
        } ?: return null to null

        val preferredProtocols = sock.supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }
        if (preferredProtocols.isNotEmpty()) {
            sock.enabledProtocols = preferredProtocols.toTypedArray()
        }
        return sock to fingerprint
    }

    private fun buildLocalTlsContext(): Pair<SSLContext, String>? = runCatching {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        var entry = ks.getEntry(TLS_KEY_ALIAS, null) as? KeyStore.PrivateKeyEntry
        val existingCert = entry?.certificate as? X509Certificate
        val validExisting = existingCert != null && runCatching { existingCert.checkValidity() }.isSuccess

        if (!validExisting) {
            runCatching { ks.deleteEntry(TLS_KEY_ALIAS) }
            val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
            val now = Date()
            val expiry = Date(now.time + 365L * 24L * 60L * 60L * 1000L)
            val spec = KeyGenParameterSpec.Builder(TLS_KEY_ALIAS, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(
                    KeyProperties.DIGEST_SHA256,
                    KeyProperties.DIGEST_SHA384,
                    KeyProperties.DIGEST_SHA512,
                    KeyProperties.DIGEST_NONE,
                )
                .setCertificateSubject(X500Principal("CN=K-Share Local"))
                .setCertificateSerialNumber(BigInteger.valueOf(System.currentTimeMillis()))
                .setCertificateNotBefore(now)
                .setCertificateNotAfter(expiry)
                .build()
            kpg.initialize(spec)
            kpg.generateKeyPair()
            entry = ks.getEntry(TLS_KEY_ALIAS, null) as? KeyStore.PrivateKeyEntry
        }

        val keyEntry = entry ?: return null
        val chain = keyEntry.certificateChain.filterIsInstance<X509Certificate>().toTypedArray()
        if (chain.isEmpty()) return null
        val privKey = keyEntry.privateKey

        val digest = MessageDigest.getInstance("SHA-256").digest(chain[0].encoded)
        val fingerprint = digest.joinToString(":") { b -> String.format(Locale.US, "%02X", b) }

        val keyManager = object : X509ExtendedKeyManager() {
            override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? = null
            override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String? = null
            override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? =
                if (keyType == null || keyType.startsWith("EC", ignoreCase = true)) arrayOf(TLS_KEY_ALIAS) else null

            override fun chooseServerAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String? =
                if (keyType == null || keyType.startsWith("EC", ignoreCase = true)) TLS_KEY_ALIAS else null

            override fun getCertificateChain(alias: String?): Array<X509Certificate>? =
                if (alias == TLS_KEY_ALIAS) chain else null

            override fun getPrivateKey(alias: String?): PrivateKey? =
                if (alias == TLS_KEY_ALIAS) privKey else null
        }

        val ctx = SSLContext.getInstance("TLS").apply {
            init(arrayOf(keyManager), null, SecureRandom())
        }
        ctx to fingerprint
    }.getOrNull()

    fun updateSharedUris(uris: List<Uri>) {
        lastUris = uris
        sharedFiles = uris.mapIndexed { idx, uri -> resolveSharedFile(ctx, uri, idx) }
        _state.update { it.copy(sharedCount = sharedFiles.size) }
    }

    fun setAllowUpload(enabled: Boolean) {
        allowUpload = enabled
        _state.update { it.copy(allowUpload = enabled) }
    }

    fun setPinEnabled(enabled: Boolean) {
        pinEnabled = enabled
        if (enabled && pinCode.isEmpty()) {
            pinCode = generatePin()
        }
        pinRates.clear()
        _state.update { it.copy(pinEnabled = enabled, pinCode = if (enabled) pinCode else null) }
    }

    fun setOneTime(enabled: Boolean) {
        oneTime = enabled
        _state.update { it.copy(oneTime = enabled) }
    }

    fun setRequireApproval(enabled: Boolean) {
        requireApproval = enabled
        if (!enabled) {
            val now = System.currentTimeMillis()
            pendingAccess.keys.forEach { addBoundedRecord(approvedClients, it, now, MAX_APPROVED_CLIENTS) }
            pendingAccess.clear()
            deniedClients.clear()
        }
        _state.update {
            it.copy(
                requireApproval = enabled,
                pendingRequests = sortedPendingRequests(),
            )
        }
    }

    fun approveRequest(requestId: String) {
        val now = System.currentTimeMillis()
        cleanupAccessRecords(now)
        pendingAccess.remove(requestId)
        deniedClients.remove(requestId)
        addBoundedRecord(approvedClients, requestId, now, MAX_APPROVED_CLIENTS)
        _state.update { it.copy(pendingRequests = sortedPendingRequests()) }
    }

    fun denyRequest(requestId: String) {
        val now = System.currentTimeMillis()
        cleanupAccessRecords(now)
        pendingAccess.remove(requestId)
        approvedClients.remove(requestId)
        addBoundedRecord(deniedClients, requestId, now, MAX_DENIED_CLIENTS)
        _state.update { it.copy(pendingRequests = sortedPendingRequests()) }
    }

    fun setHttpsEnabled(enabled: Boolean) {
        if (httpsEnabled == enabled) return
        httpsEnabled = enabled
        val wasRunning = serverSocket != null && _state.value.running
        val hadTlsError = !wasRunning && _state.value.error != null && token.isNotEmpty()
        if (!wasRunning && !hadTlsError) {
            _state.update { it.copy(httpsEnabled = enabled) }
            return
        }
        val remaining = ((expiresAtMs - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(60)
        timerTask?.cancel(false)
        timerTask = null
        val old = serverSocket
        serverSocket = null
        runCatching { old?.close() }
        startInternal(durationSeconds = remaining, preserveSession = true)
    }

    fun stop() {
        timerTask?.cancel(false)
        timerTask = null
        val ss = serverSocket
        serverSocket = null
        certFingerprint = null
        activeDownloads.set(0)
        pinRates.clear()
        accessRequestRates.clear()
        pendingAccess.clear()
        approvedClients.clear()
        deniedClients.clear()
        runCatching { ss?.close() }
        _state.update {
            it.copy(
                running = false,
                url = null,
                qrUrl = null,
                certFingerprint = null,
                pendingRequests = emptyList(),
                remainingSeconds = 0,
                activeDownload = null,
            )
        }
    }

    private fun sortedPendingRequests(): List<WebAccessRequest> =
        pendingAccess.values.sortedByDescending { it.requestedAt }

    private fun cleanupAccessRecords(now: Long = System.currentTimeMillis()) {
        approvedClients.entries.removeIf { now - it.value >= APPROVED_CLIENT_TTL_MS }
        deniedClients.entries.removeIf { now - it.value >= DENIED_CLIENT_TTL_MS }
        synchronized(accessRequestRates) {
            accessRequestRates.entries.removeIf { now - it.value.lastSeenMs >= ACCESS_RATE_STATE_TTL_MS }
        }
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

    /** IP bazlı sabit pencereli erişim isteği hız sınırı. */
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

    private fun acceptLoop(ss: ServerSocket) {
        while (!ss.isClosed && serverSocket === ss) {
            val client = runCatching { ss.accept() }.getOrNull() ?: break
            if (!clientSlots.tryAcquire()) {
                runCatching {
                    client.soTimeout = 2_000
                    sendText(
                        client.getOutputStream(),
                        "503 Service Unavailable",
                        "text/plain; charset=utf-8",
                        "Server busy",
                    )
                    client.close()
                }
                continue
            }
            try {
                clientPool.execute {
                    try {
                        handleClient(client)
                    } finally {
                        clientSlots.release()
                    }
                }
            } catch (_: Throwable) {
                clientSlots.release()
                runCatching { client.close() }
            }
        }
    }

    private fun readCookie(headers: Map<String, String>, name: String): String? {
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

    private fun isPinAuthorized(headers: Map<String, String>): Boolean {
        if (!pinEnabled) return true
        val expected = pinCode
        val fromHeader = headers["x-kshare-pin"]?.trim()
        if (fromHeader != null && constantTimeEquals(fromHeader, expected)) return true
        val fromCookie = readCookie(headers, "kshare_pin")
        if (fromCookie != null && constantTimeEquals(fromCookie, expected)) return true
        return false
    }

    private fun clientApprovalStatus(headers: Map<String, String>): String {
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

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            runCatching {
                s.soTimeout = HEADER_TIMEOUT_MS
                val clientIp = s.inetAddress?.hostAddress ?: "unknown"
                val input = BufferedInputStream(s.getInputStream(), 65_536)
                val output = s.getOutputStream()

                val requestLine = try {
                    readAsciiLine(input, MAX_HEADER_LINE_BYTES)
                } catch (_: HeaderLimitExceededException) {
                    sendText(output, "414 URI Too Long", "text/plain; charset=utf-8", "Request line too long")
                    return
                } ?: return

                val parts = requestLine.split(' ')
                if (parts.size < 2) return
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
                    sendText(output, "431 Request Header Fields Too Large", "text/plain; charset=utf-8", "Headers too large")
                    return
                }

                s.soTimeout = TRANSFER_TIMEOUT_MS

                val pathOnly = fullPath.substringBefore('?')
                val queryStr = fullPath.substringAfter('?', "")
                val prefix = "/$token"

                if (!constantTimePrefixMatch(pathOnly, prefix)) {
                    sendText(output, "403 Forbidden", "text/plain; charset=utf-8", "Forbidden")
                    return
                }

                val subPath = pathOnly.removePrefix(prefix).ifEmpty { "/" }
                val isHead = method == "HEAD"

                if ((method == "GET" || isHead) && subPath == "/") {
                    sendText(output, "200 OK", "text/html; charset=utf-8", buildHtmlPage(), headOnly = isHead)
                    output.flush()
                    runCatching { s.shutdownOutput() }
                    return
                }

                if (method == "POST" && subPath == "/api/auth") {
                    val now = System.currentTimeMillis()
                    val rate = getPinRate(clientIp, now)
                    val locked = synchronized(rate) { now < rate.lockedUntilMs }
                    if (locked) {
                        sendText(output, "429 Too Many Requests", "application/json; charset=utf-8", "{\"ok\":false,\"locked\":true}")
                        output.flush()
                        runCatching { s.shutdownOutput() }
                        return
                    }
                    val len = (headers["content-length"]?.toIntOrNull() ?: 0).coerceIn(0, 128)
                    val buf = ByteArray(len)
                    var readTotal = 0
                    while (readTotal < len) {
                        val r = input.read(buf, readTotal, len - readTotal)
                        if (r <= 0) break
                        readTotal += r
                    }
                    val entered = String(buf, 0, readTotal, StandardCharsets.UTF_8).trim()
                    if (!pinEnabled || constantTimeEquals(entered, pinCode)) {
                        synchronized(rate) {
                            rate.attempts = 0
                            rate.lockedUntilMs = 0L
                            rate.lastSeenMs = now
                        }
                        val secureAttr = if (httpsEnabled) "; Secure" else ""
                        val extra = "Set-Cookie: kshare_pin=$pinCode; Path=$prefix; HttpOnly; SameSite=Lax$secureAttr\r\n"
                        sendText(output, "200 OK", "application/json; charset=utf-8", "{\"ok\":true}", extraHeaders = extra)
                    } else {
                        synchronized(rate) {
                            rate.attempts += 1
                            rate.lastSeenMs = now
                            if (rate.attempts >= MAX_PIN_ATTEMPTS) {
                                rate.lockedUntilMs = now + PIN_LOCKOUT_MS
                                rate.attempts = 0
                            }
                        }
                        sendText(output, "401 Unauthorized", "application/json; charset=utf-8", "{\"ok\":false}")
                    }
                    output.flush()
                    runCatching { s.shutdownOutput() }
                    return
                }

                if (!isPinAuthorized(headers)) {
                    sendText(
                        output,
                        "401 Unauthorized",
                        "application/json; charset=utf-8",
                        "{\"pinRequired\":true}",
                        headOnly = isHead,
                    )
                    output.flush()
                    runCatching { s.shutdownOutput() }
                    return
                }

                if (method == "POST" && subPath == "/api/request-access") {
                    if (!requireApproval) {
                        sendText(output, "200 OK", "application/json; charset=utf-8", "{\"status\":\"approved\"}")
                        output.flush()
                        runCatching { s.shutdownOutput() }
                        return
                    }
                    val now = System.currentTimeMillis()
                    cleanupAccessRecords(now)
                    val existingCid = readCookie(headers, "kshare_client")
                    if (existingCid != null && approvedClients.containsKey(existingCid)) {
                        sendText(output, "200 OK", "application/json; charset=utf-8", "{\"status\":\"approved\"}")
                        output.flush()
                        runCatching { s.shutdownOutput() }
                        return
                    }
                    val cid = if (existingCid != null && existingCid.length in 8..32 && existingCid.all { it.isLetterOrDigit() }) {
                        existingCid
                    } else {
                        generateClientId()
                    }
                    if (!allowAccessRequest(clientIp, now)) {
                        sendText(output, "429 Too Many Requests", "application/json; charset=utf-8", "{\"status\":\"rate_limited\"}", extraHeaders = "Retry-After: 60\r\n")
                        output.flush()
                        runCatching { s.shutdownOutput() }
                        return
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
                            requestedAt = System.currentTimeMillis(),
                        )
                        _state.update { it.copy(pendingRequests = sortedPendingRequests()) }
                    }
                    val secureAttr = if (httpsEnabled) "; Secure" else ""
                    val extra = "Set-Cookie: kshare_client=$cid; Path=$prefix; HttpOnly; SameSite=Lax$secureAttr\r\n"
                    sendText(output, "200 OK", "application/json; charset=utf-8", "{\"status\":\"pending\"}", extraHeaders = extra)
                    output.flush()
                    runCatching { s.shutdownOutput() }
                    return
                }

                if ((method == "GET" || isHead) && subPath == "/api/approval-status") {
                    val status = clientApprovalStatus(headers)
                    sendText(
                        output,
                        "200 OK",
                        "application/json; charset=utf-8",
                        "{\"status\":\"$status\"}",
                        headOnly = isHead,
                    )
                    output.flush()
                    runCatching { s.shutdownOutput() }
                    return
                }

                val approvalStatus = clientApprovalStatus(headers)
                if (approvalStatus != "approved") {
                    sendText(
                        output,
                        "403 Forbidden",
                        "application/json; charset=utf-8",
                        "{\"approvalRequired\":true,\"status\":\"$approvalStatus\"}",
                        headOnly = isHead,
                    )
                    output.flush()
                    runCatching { s.shutdownOutput() }
                    return
                }

                when {
                    (method == "GET" || isHead) && subPath == "/api/files" -> {
                        sendText(output, "200 OK", "application/json; charset=utf-8", buildFilesJson(), headOnly = isHead)
                    }
                    (method == "GET" || isHead) && subPath.startsWith("/file/") -> {
                        val idx = subPath.removePrefix("/file/").substringBefore('/').toIntOrNull()
                        val item = idx?.let { sharedFiles.getOrNull(it) }
                        if (item == null) {
                            sendText(output, "404 Not Found", "text/plain; charset=utf-8", "Not found", headOnly = isHead)
                        } else {
                            streamFile(output, item, headers["range"], headOnly = isHead, inline = false)
                        }
                    }
                    (method == "GET" || isHead) && subPath.startsWith("/raw/") -> {
                        val idx = subPath.removePrefix("/raw/").substringBefore('/').toIntOrNull()
                        val item = idx?.let { sharedFiles.getOrNull(it) }
                        if (item == null) {
                            sendText(output, "404 Not Found", "text/plain; charset=utf-8", "Not found", headOnly = isHead)
                        } else {
                            streamFile(output, item, headers["range"], headOnly = isHead, inline = true)
                        }
                    }
                    (method == "GET" || isHead) && subPath == "/all.zip" -> {
                        streamZip(output, headOnly = isHead)
                    }
                    method == "POST" && subPath == "/upload" -> {
                        if (!allowUpload) {
                            sendText(output, "403 Forbidden", "text/plain; charset=utf-8", "Uploads disabled")
                            return
                        }
                        val len = headers["content-length"]?.toLongOrNull()
                        if (len == null || len < 0L) {
                            sendText(output, "411 Length Required", "application/json; charset=utf-8", "{\"ok\":false}")
                            return
                        }
                        if (len > MAX_UPLOAD_BYTES) {
                            sendText(output, "413 Payload Too Large", "application/json; charset=utf-8", "{\"ok\":false}")
                            return
                        }
                        val rawName = headers["x-file-name"]
                            ?: queryParam(queryStr, "name")
                            ?: "file_${System.currentTimeMillis()}"
                        val decodedName = runCatching {
                            URLDecoder.decode(rawName, "UTF-8")
                        }.getOrDefault(rawName)
                        val saved = saveUploadedStream(input, decodedName, len)
                        if (saved != null) {
                            _state.update { st -> st.copy(received = listOf(saved) + st.received) }
                            sendText(output, "200 OK", "application/json; charset=utf-8", "{\"ok\":true}")
                        } else {
                            sendText(output, "400 Bad Request", "application/json; charset=utf-8", "{\"ok\":false}")
                        }
                    }
                    method == "POST" && subPath == "/text" -> {
                        if (!allowUpload) {
                            sendText(output, "403 Forbidden", "text/plain; charset=utf-8", "Uploads disabled")
                            return
                        }
                        val len = headers["content-length"]?.toIntOrNull()
                        if (len == null || len < 0 || len > MAX_TEXT_BYTES) {
                            sendText(output, "413 Payload Too Large", "application/json; charset=utf-8", "{\"ok\":false}")
                            return
                        }
                        val buf = ByteArray(len)
                        var readTotal = 0
                        while (readTotal < len) {
                            val r = input.read(buf, readTotal, len - readTotal)
                            if (r <= 0) break
                            readTotal += r
                        }
                        if (readTotal != len) {
                            sendText(output, "400 Bad Request", "application/json; charset=utf-8", "{\"ok\":false}")
                            return
                        }
                        val text = String(buf, 0, readTotal, StandardCharsets.UTF_8).trim()
                        if (text.isNotEmpty()) {
                            val item = WebReceivedItem(
                                id = System.nanoTime(),
                                name = webTr("Metin / Bağlantı", "Text / Link"),
                                size = text.length.toLong(),
                                text = text,
                            )
                            _state.update { st -> st.copy(received = listOf(item) + st.received) }
                        }
                        sendText(output, "200 OK", "application/json; charset=utf-8", "{\"ok\":true}")
                    }
                    else -> {
                        sendText(output, "404 Not Found", "text/plain; charset=utf-8", "Not found", headOnly = isHead)
                    }
                }
                output.flush()
                runCatching { s.shutdownOutput() }
            }
        }
    }

    private fun streamFile(
        output: OutputStream,
        item: WebSharedFile,
        rangeHeader: String?,
        headOnly: Boolean,
        inline: Boolean,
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

        if (!inline) {
            activeDownloads.incrementAndGet()
            _state.update { it.copy(activeDownload = item.name) }
        }
        var completed = false
        try {
            stream.use { ins ->
                output.write(sb.toString().toByteArray(StandardCharsets.UTF_8))
                if (start > 0L) {
                    skipFully(ins, start)
                }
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
            if (!inline) {
                val left = activeDownloads.decrementAndGet().coerceAtLeast(0)
                _state.update { st ->
                    st.copy(
                        activeDownload = if (left == 0) null else st.activeDownload,
                        downloadCount = if (completed) st.downloadCount + 1 else st.downloadCount,
                    )
                }
                if (completed && oneTime && left == 0) {
                    scheduler.schedule({ stop() }, 800L, TimeUnit.MILLISECONDS)
                }
            }
        }
    }

    private fun streamZip(output: OutputStream, headOnly: Boolean) {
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

        activeDownloads.incrementAndGet()
        _state.update { it.copy(activeDownload = "K-Share_Files.zip") }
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
            val left = activeDownloads.decrementAndGet().coerceAtLeast(0)
            _state.update { st ->
                st.copy(
                    activeDownload = if (left == 0) null else st.activeDownload,
                    downloadCount = if (completed) st.downloadCount + 1 else st.downloadCount,
                )
            }
            if (completed && oneTime && left == 0) {
                scheduler.schedule({ stop() }, 800L, TimeUnit.MILLISECONDS)
            }
        }
    }

    private fun saveUploadedStream(input: InputStream, rawName: String, expectedLength: Long): WebReceivedItem? {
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

    private fun buildFilesJson(): String {
        val items = sharedFiles.mapIndexed { idx, f ->
            val previewPart = f.textPreview?.let { ",\"preview\":\"${jsonEscape(it)}\"" } ?: ""
            "{\"index\":$idx,\"name\":\"${jsonEscape(f.name)}\",\"size\":\"${jsonEscape(FileStore.sizeText(f.size))}\",\"rawSize\":${f.size},\"media\":\"${f.mediaType}\"$previewPart}"
        }.joinToString(",")
        return "{\"allowUpload\":$allowUpload,\"https\":$httpsEnabled,\"files\":[$items]}"
    }

    private fun buildHtmlPage(): String {
        val isTr = Locale.getDefault().language == "tr"
        val titleFiles = if (isTr) "Paylaşılan Dosyalar" else "Shared Files"
        val btnZip = if (isTr) "Tümünü ZIP İndir" else "Download All (ZIP)"
        val btnDownload = if (isTr) "İndir" else "Download"
        val btnCopy = if (isTr) "Kopyala" else "Copy"
        val btnCopied = if (isTr) "Kopyalandı ✓" else "Copied ✓"
        val btnOpenLink = if (isTr) "Linki Aç" else "Open Link"
        val titleUpload = if (isTr) "Cihaza Gönder" else "Send to Device"
        val dropHint = if (isTr) "Dosyaları buraya sürükle veya aşağıdaki butondan seç" else "Drop files here or choose below"
        val btnChooseFiles = if (isTr) "Dosya Seç ve Gönder" else "Choose Files to Send"
        val textPlaceholder = if (isTr) "Metin veya bağlantı yapıştır…" else "Paste text or link…"
        val btnSendText = if (isTr) "Metin Gönder" else "Send Text"
        val emptyMsg = if (isTr) "Henüz dosya paylaşılmadı. Aşağıdan cihaza dosya gönderebilirsin." else "No files shared yet. You can upload files to the device below."
        val doneMsg = if (isTr) "Cihaza gönderildi (Download/K-Share)" else "Sent to device (Download/K-Share)"
        val uploadErrMsg = if (isTr) "Yükleme tamamlanamadı, tekrar dene." else "Upload failed, please try again."
        val textDoneMsg = if (isTr) "Metin cihaza gönderildi!" else "Text sent to device!"
        val pinTitle = if (isTr) "PIN Gerekli" else "PIN Required"
        val pinHint = if (isTr) "Cihaz ekranındaki 4 haneli PIN kodunu gir" else "Enter the 4-digit PIN shown on the device"
        val pinBtn = if (isTr) "Giriş" else "Unlock"
        val pinWrong = if (isTr) "PIN hatalı, tekrar dene." else "Incorrect PIN, try again."
        val pinLocked = if (isTr) "Çok fazla hatalı deneme. 30 saniye bekle." else "Too many attempts. Wait 30 seconds."
        val waitTitle = if (isTr) "Onay Bekleniyor" else "Waiting for Approval"
        val waitHint = if (isTr) "Karşı cihazdaki K-Share isteğini kabul ettiğinde dosyalar burada açılacak." else "Files will appear here once you accept the request on the device."
        val deniedTitle = if (isTr) "Erişim Reddedildi" else "Access Denied"
        val deniedHint = if (isTr) "Karşı cihaz erişim isteğini reddetti." else "The device declined your access request."
        val btnRetryReq = if (isTr) "Tekrar İstek Gönder" else "Request Again"
        val appBannerText = if (isTr) "K-Share uygulaması yüklü mü?" else "Have K-Share installed?"
        val appBannerBtn = if (isTr) "Uygulamada Aç" else "Open in App"

        return """
<!doctype html>
<html lang="${if (isTr) "tr" else "en"}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>K-Share Web</title>
<style>
  :root { color-scheme: dark; --bg:#09090b; --card:#16161c; --card2:#1f1f29; --accent:#a78bfa; --accent-fg:#120d1f; --txt:#f4f4f5; --muted:#a1a1aa; --border:#272733; --err:#f87171; }
  * { box-sizing:border-box; font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif; }
  body { margin:0; background:var(--bg); color:var(--txt); min-height:100vh; display:flex; justify-content:center; padding:24px 16px 48px; }
  .wrap { width:100%; max-width:560px; display:flex; flex-direction:column; gap:18px; }
  .hdr { display:flex; align-items:center; justify-content:space-between; }
  .brand { font-size:26px; font-weight:700; letter-spacing:-0.4px; }
  .pill { background:var(--card2); border:1px solid var(--border); padding:6px 12px; border-radius:999px; font-size:12px; color:var(--muted); }
  .app-banner { background:rgba(167,139,250,.14); border:1px solid rgba(167,139,250,.35); border-radius:20px; padding:12px 14px; display:none; align-items:center; justify-content:space-between; gap:10px; }
  .app-banner span { font-size:13px; font-weight:500; color:var(--txt); }
  .card { background:var(--card); border:1px solid var(--border); border-radius:24px; padding:18px; display:flex; flex-direction:column; gap:12px; }
  .card-title { font-size:15px; font-weight:600; color:var(--accent); display:flex; justify-content:space-between; align-items:center; }
  .file-item { background:var(--card2); border-radius:18px; padding:12px 14px; display:flex; flex-direction:column; gap:10px; }
  .file-row { display:flex; align-items:center; gap:12px; }
  .file-meta { flex:1; min-width:0; }
  .file-name { font-size:14px; font-weight:600; white-space:nowrap; overflow:hidden; text-overflow:ellipsis; }
  .file-size { font-size:12px; color:var(--muted); margin-top:2px; }
  .media-img { width:100%; max-height:320px; object-fit:contain; border-radius:14px; background:#0b0b0f; cursor:zoom-in; display:block; }
  .media-vid { width:100%; max-height:320px; border-radius:14px; background:#000; display:block; }
  .media-aud { width:100%; height:40px; }
  .lightbox { position:fixed; inset:0; background:rgba(0,0,0,.92); display:none; align-items:center; justify-content:center; padding:20px; z-index:999; cursor:zoom-out; }
  .lightbox.open { display:flex; }
  .lightbox img { max-width:100%; max-height:100%; border-radius:12px; object-fit:contain; }
  .preview-box { background:var(--card); border:1px solid var(--border); border-radius:14px; padding:10px 12px; display:flex; flex-direction:column; gap:8px; }
  .preview-text { font-size:13px; line-height:1.45; white-space:pre-wrap; word-break:break-word; max-height:160px; overflow-y:auto; color:var(--txt); }
  .preview-actions { display:flex; flex-wrap:wrap; gap:8px; }
  .btn { background:var(--accent); color:var(--accent-fg); border:none; border-radius:999px; padding:8px 15px; font-size:13px; font-weight:600; cursor:pointer; text-decoration:none; display:inline-flex; align-items:center; justify-content:center; white-space:nowrap; }
  .btn.tonal { background:var(--card2); color:var(--txt); border:1px solid var(--border); }
  .btn:active { transform:scale(0.96); }
  .drop { border:2px dashed var(--border); border-radius:20px; padding:24px 16px; text-align:center; color:var(--muted); cursor:pointer; transition:.15s; display:flex; flex-direction:column; align-items:center; gap:12px; }
  .drop.over { border-color:var(--accent); background:rgba(167,139,250,.08); color:var(--txt); }
  .prog-wrap { height:6px; background:var(--card2); border-radius:999px; overflow:hidden; display:none; }
  .prog { height:100%; width:0%; background:var(--accent); transition:width .1s; }
  .txt-row { display:flex; gap:8px; }
  input[type=text], input[type=tel] { flex:1; background:var(--card2); border:1px solid var(--border); border-radius:999px; padding:10px 16px; color:var(--txt); font-size:14px; outline:none; }
  input:focus { border-color:var(--accent); }
  .pin-in { text-align:center; font-size:20px !important; letter-spacing:6px; font-weight:700; }
  .status { font-size:13px; color:var(--accent); min-height:18px; }
  .err { font-size:13px; color:var(--err); min-height:18px; }
  .spinner { width:34px; height:34px; border:3px solid var(--border); border-top-color:var(--accent); border-radius:50%; animation:spin .9s linear infinite; margin:6px auto; }
  @keyframes spin { to { transform:rotate(360deg); } }
</style>
</head>
<body>
<div class="wrap">
  <div class="hdr">
    <div class="brand">K-Share</div>
    <div class="pill">${if (httpsEnabled) "Local Wi-Fi · TLS" else "Local Wi-Fi"}</div>
  </div>

  <div class="app-banner" id="appBanner">
    <span>$appBannerText</span>
    <a class="btn" id="openAppBtn" href="#">$appBannerBtn</a>
  </div>

  <div class="card" id="pinCard" style="display:none">
    <div class="card-title"><span>$pinTitle</span></div>
    <div style="color:var(--muted);font-size:13px">$pinHint</div>
    <div class="txt-row">
      <input type="tel" maxlength="4" id="pinInput" class="pin-in" placeholder="••••">
      <button class="btn" id="pinBtn">$pinBtn</button>
    </div>
    <div class="err" id="pinErr"></div>
  </div>

  <div class="card" id="waitCard" style="display:none;text-align:center">
    <div class="spinner" id="waitSpinner"></div>
    <div style="font-size:16px;font-weight:600" id="waitTitle">$waitTitle</div>
    <div style="color:var(--muted);font-size:13px" id="waitHint">$waitHint</div>
    <div><button class="btn" id="retryReqBtn" style="display:none;margin-top:6px">$btnRetryReq</button></div>
  </div>

  <div class="card" id="filesCard" style="display:none">
    <div class="card-title">
      <span>$titleFiles</span>
      <a class="btn" id="zipBtn" style="display:none" download="K-Share_Files.zip" href="all.zip">$btnZip</a>
    </div>
    <div id="filesList" style="display:flex;flex-direction:column;gap:10px;"></div>
  </div>

  <div class="card" id="uploadCard" style="display:none">
    <div class="card-title"><span>$titleUpload</span></div>
    <div class="drop" id="dropZone">
      <div>$dropHint</div>
      <span class="btn">$btnChooseFiles</span>
    </div>
    <input type="file" id="fileInput" multiple style="display:none">
    <div class="prog-wrap" id="progWrap"><div class="prog" id="progBar"></div></div>
    <div class="txt-row">
      <input type="text" id="textInput" placeholder="$textPlaceholder">
      <button class="btn" id="sendTextBtn">$btnSendText</button>
    </div>
    <div class="status" id="statusMsg"></div>
  </div>
</div>

<div class="lightbox" id="lightbox"><img id="lightboxImg" alt=""></div>

<script>
const BASE = location.pathname.endsWith('/') ? location.pathname : (location.pathname + '/');
document.getElementById('zipBtn').href = BASE + 'all.zip';

// Android cihazlarda K-Share yüklüyse uygulamaya otomatik geçiş + değilse web fallback
if (/Android/i.test(navigator.userAgent)) {
  const params = new URLSearchParams(location.search);
  const cleanUrl = location.origin + location.pathname + location.hash;
  const fallbackUrl = location.origin + location.pathname + '?web=1' + location.hash;
  const intentUrl = 'intent://join?url=' + encodeURIComponent(cleanUrl) +
    '#Intent;scheme=kshare;package=com.kshare.app;S.browser_fallback_url=' + encodeURIComponent(fallbackUrl) + ';end';
  document.getElementById('openAppBtn').href = intentUrl;
  document.getElementById('appBanner').style.display = 'flex';
  if (!params.has('web')) {
    location.replace(intentUrl);
  }
}

const lightbox = document.getElementById('lightbox');
const lightboxImg = document.getElementById('lightboxImg');
lightbox.onclick = function() { lightbox.classList.remove('open'); lightboxImg.src = ''; };

let pollTimer = null;
function stopPolling() {
  if (pollTimer) { clearInterval(pollTimer); pollTimer = null; }
}

function showWaiting(isDenied) {
  document.getElementById('pinCard').style.display = 'none';
  document.getElementById('filesCard').style.display = 'none';
  document.getElementById('uploadCard').style.display = 'none';
  document.getElementById('waitCard').style.display = 'flex';
  document.getElementById('waitSpinner').style.display = isDenied ? 'none' : 'block';
  document.getElementById('waitTitle').textContent = isDenied ? '$deniedTitle' : '$waitTitle';
  document.getElementById('waitHint').textContent = isDenied ? '$deniedHint' : '$waitHint';
  document.getElementById('retryReqBtn').style.display = isDenied ? 'inline-flex' : 'none';
}

async function requestAccessAndPoll() {
  stopPolling();
  showWaiting(false);
  const res = await fetch(BASE + 'api/request-access', { method: 'POST' });
  if (res.status === 401) {
    document.getElementById('waitCard').style.display = 'none';
    document.getElementById('pinCard').style.display = 'flex';
    return;
  }
  const data = await res.json();
  if (data.status === 'approved') {
    loadState();
    return;
  }
  pollTimer = setInterval(async function() {
    try {
      const r = await fetch(BASE + 'api/approval-status');
      if (r.status === 401) { stopPolling(); loadState(); return; }
      const st = await r.json();
      if (st.status === 'approved') {
        stopPolling();
        loadState();
      } else if (st.status === 'denied') {
        stopPolling();
        showWaiting(true);
      }
    } catch (e) {}
  }, 1500);
}

document.getElementById('retryReqBtn').onclick = function() {
  requestAccessAndPoll();
};

function copyToClipboard(text, btn) {
  function markDone() {
    const old = btn.textContent;
    btn.textContent = '$btnCopied';
    setTimeout(function() { btn.textContent = old; }, 1600);
  }
  if (navigator.clipboard && window.isSecureContext) {
    navigator.clipboard.writeText(text).then(markDone).catch(function() { fallbackCopy(text, markDone); });
  } else {
    fallbackCopy(text, markDone);
  }
}

function fallbackCopy(text, cb) {
  const ta = document.createElement('textarea');
  ta.value = text;
  ta.style.position = 'fixed';
  ta.style.opacity = '0';
  document.body.appendChild(ta);
  ta.focus();
  ta.select();
  try { document.execCommand('copy'); } catch (e) {}
  document.body.removeChild(ta);
  cb();
}

async function loadState() {
  const res = await fetch(BASE + 'api/files');
  if (res.status === 401) {
    stopPolling();
    document.getElementById('pinCard').style.display = 'flex';
    document.getElementById('waitCard').style.display = 'none';
    document.getElementById('filesCard').style.display = 'none';
    document.getElementById('uploadCard').style.display = 'none';
    return;
  }
  if (res.status === 403) {
    const info = await res.json().catch(function() { return {}; });
    if (info.approvalRequired) {
      if (info.status === 'denied') {
        stopPolling();
        showWaiting(true);
      } else {
        requestAccessAndPoll();
      }
      return;
    }
  }
  stopPolling();
  const data = await res.json();
  document.getElementById('pinCard').style.display = 'none';
  document.getElementById('waitCard').style.display = 'none';
  document.getElementById('filesCard').style.display = 'flex';
  const list = document.getElementById('filesList');
  list.innerHTML = '';
  if (data.files.length === 0) {
    list.innerHTML = '<div style="color:var(--muted);font-size:13px">$emptyMsg</div>';
    document.getElementById('zipBtn').style.display = 'none';
  } else {
    document.getElementById('zipBtn').style.display = data.files.length > 1 ? 'inline-flex' : 'none';
    data.files.forEach(function(f) {
      const card = document.createElement('div');
      card.className = 'file-item';
      const row = document.createElement('div');
      row.className = 'file-row';
      row.innerHTML = '<div class="file-meta"><div class="file-name"></div><div class="file-size"></div></div><a class="btn">$btnDownload</a>';
      row.querySelector('.file-name').textContent = f.name;
      row.querySelector('.file-size').textContent = f.size;
      const dlUrl = BASE + 'file/' + f.index + '/' + encodeURIComponent(f.name);
      const rawUrl = BASE + 'raw/' + f.index + '/' + encodeURIComponent(f.name);
      const a = row.querySelector('a');
      a.href = dlUrl;
      a.setAttribute('download', f.name);
      card.appendChild(row);

      if (f.media === 'image') {
        const img = document.createElement('img');
        img.className = 'media-img';
        img.loading = 'lazy';
        img.src = rawUrl;
        img.alt = f.name;
        img.onclick = function() {
          lightboxImg.src = rawUrl;
          lightbox.classList.add('open');
        };
        card.appendChild(img);
      } else if (f.media === 'video') {
        const vid = document.createElement('video');
        vid.className = 'media-vid';
        vid.controls = true;
        vid.playsInline = true;
        vid.preload = 'metadata';
        vid.src = rawUrl;
        card.appendChild(vid);
      } else if (f.media === 'audio') {
        const aud = document.createElement('audio');
        aud.className = 'media-aud';
        aud.controls = true;
        aud.preload = 'metadata';
        aud.src = rawUrl;
        card.appendChild(aud);
      }

      if (f.preview) {
        const box = document.createElement('div');
        box.className = 'preview-box';
        const txt = document.createElement('div');
        txt.className = 'preview-text';
        txt.textContent = f.preview;
        box.appendChild(txt);

        const acts = document.createElement('div');
        acts.className = 'preview-actions';
        const copyBtn = document.createElement('button');
        copyBtn.className = 'btn tonal';
        copyBtn.textContent = '$btnCopy';
        copyBtn.onclick = function() { copyToClipboard(f.preview, copyBtn); };
        acts.appendChild(copyBtn);

        const m = f.preview.match(/https?:\/\/[^\s]+/i);
        if (m) {
          const linkBtn = document.createElement('a');
          linkBtn.className = 'btn tonal';
          linkBtn.textContent = '$btnOpenLink';
          linkBtn.href = m[0];
          linkBtn.target = '_blank';
          linkBtn.rel = 'noopener noreferrer';
          acts.appendChild(linkBtn);
        }
        box.appendChild(acts);
        card.appendChild(box);
      }

      list.appendChild(card);
    });
  }
  document.getElementById('uploadCard').style.display = data.allowUpload ? 'flex' : 'none';
}

document.getElementById('pinBtn').onclick = async function() {
  const pin = document.getElementById('pinInput').value.trim();
  const res = await fetch(BASE + 'api/auth', { method: 'POST', body: pin });
  if (res.ok) {
    document.getElementById('pinErr').textContent = '';
    loadState();
  } else if (res.status === 429) {
    document.getElementById('pinErr').textContent = '$pinLocked';
  } else {
    document.getElementById('pinErr').textContent = '$pinWrong';
  }
};
document.getElementById('pinInput').onkeydown = function(e) {
  if (e.key === 'Enter') document.getElementById('pinBtn').click();
};

const dropZone = document.getElementById('dropZone');
const fileInput = document.getElementById('fileInput');
const progWrap = document.getElementById('progWrap');
const progBar = document.getElementById('progBar');
const statusMsg = document.getElementById('statusMsg');

dropZone.onclick = function() { fileInput.click(); };
dropZone.ondragover = function(e) { e.preventDefault(); dropZone.classList.add('over'); };
dropZone.ondragleave = function() { dropZone.classList.remove('over'); };
dropZone.ondrop = function(e) {
  e.preventDefault();
  dropZone.classList.remove('over');
  if (e.dataTransfer.files.length) uploadFiles(e.dataTransfer.files);
};
fileInput.onchange = function() {
  if (fileInput.files.length) uploadFiles(fileInput.files);
  fileInput.value = '';
};

async function uploadFiles(files) {
  progWrap.style.display = 'block';
  let allOk = true;
  for (let i = 0; i < files.length; i++) {
    const file = files[i];
    statusMsg.textContent = file.name + ' (' + (i + 1) + '/' + files.length + ')';
    const ok = await uploadSingle(file);
    if (!ok) allOk = false;
  }
  progWrap.style.display = 'none';
  progBar.style.width = '0%';
  statusMsg.textContent = allOk ? '$doneMsg' : '$uploadErrMsg';
}

function uploadSingle(file) {
  return new Promise(function(resolve) {
    const xhr = new XMLHttpRequest();
    xhr.open('POST', BASE + 'upload?name=' + encodeURIComponent(file.name));
    xhr.setRequestHeader('X-File-Name', encodeURIComponent(file.name));
    xhr.upload.onprogress = function(e) {
      if (e.lengthComputable) progBar.style.width = Math.round((e.loaded / e.total) * 100) + '%';
    };
    xhr.onload = function() { resolve(xhr.status >= 200 && xhr.status < 300); };
    xhr.onerror = function() { resolve(false); };
    xhr.send(file);
  });
}

document.getElementById('sendTextBtn').onclick = async function() {
  const input = document.getElementById('textInput');
  const val = input.value.trim();
  if (!val) return;
  const res = await fetch(BASE + 'text', { method: 'POST', body: val });
  if (res.ok) {
    input.value = '';
    statusMsg.textContent = '$textDoneMsg';
  } else {
    statusMsg.textContent = '$uploadErrMsg';
  }
};

loadState();
</script>
</body>
</html>
        """.trimIndent()
    }

    private companion object {
        const val TLS_KEY_ALIAS = "kshare_local_https"
        const val SOCKET_BACKLOG = 32
        const val MAX_CONCURRENT_CLIENTS = 16
        const val HEADER_TIMEOUT_MS = 15_000
        const val TRANSFER_TIMEOUT_MS = 60_000
        const val MAX_HEADER_LINE_BYTES = 4_096
        const val MAX_HEADER_COUNT = 64
        const val MAX_TOTAL_HEADER_BYTES = 16_384
        const val MAX_UPLOAD_BYTES = 4L * 1024L * 1024L * 1024L
        const val MAX_TEXT_BYTES = 64 * 1024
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

private fun parseUserAgentLabel(ua: String?): String {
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

private fun generateClientId(): String {
    val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    val rnd = SecureRandom()
    return (1..20).map { chars[rnd.nextInt(chars.length)] }.joinToString("")
}

private fun constantTimeEquals(a: String, b: String): Boolean =
    MessageDigest.isEqual(a.toByteArray(StandardCharsets.UTF_8), b.toByteArray(StandardCharsets.UTF_8))

private fun constantTimePrefixMatch(path: String, prefix: String): Boolean {
    if (path.length < prefix.length) return false
    if (path.length > prefix.length && path[prefix.length] != '/') return false
    return constantTimeEquals(path.substring(0, prefix.length), prefix)
}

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

private fun webTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

private fun generateToken(): String {
    val chars = "abcdefghjkmnpqrstuvwxyz23456789"
    val rnd = SecureRandom()
    return (1..10).map { chars[rnd.nextInt(chars.length)] }.joinToString("")
}

private fun generatePin(): String {
    val rnd = SecureRandom()
    return String.format(Locale.US, "%04d", rnd.nextInt(10_000))
}

private fun findLocalIpv4(): String? {
    val ifaces = runCatching { NetworkInterface.getNetworkInterfaces().toList() }.getOrDefault(emptyList())
    var fallback: String? = null
    for (ni in ifaces) {
        if (!ni.isUp || ni.isLoopback) continue
        val name = ni.name.lowercase(Locale.ROOT)
        for (addr in ni.inetAddresses.toList()) {
            if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                val ip = addr.hostAddress ?: continue
                if (name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan")) {
                    return ip
                }
                if (fallback == null) fallback = ip
            }
        }
    }
    return fallback
}

private fun resolveSharedFile(ctx: Context, uri: Uri, index: Int): WebSharedFile {
    val (name, size) = if (uri.scheme == "file") {
        val f = File(uri.path ?: "")
        (f.name.ifBlank { "file_$index" }) to f.length()
    } else {
        var n: String? = null
        var s = -1L
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { c ->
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

private fun readAsciiLine(input: InputStream, maxBytes: Int): String? {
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

private fun sendText(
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

private fun queryParam(query: String, key: String): String? {
    if (query.isEmpty()) return null
    for (pair in query.split('&')) {
        val eq = pair.indexOf('=')
        if (eq > 0 && pair.substring(0, eq) == key) {
            return pair.substring(eq + 1)
        }
    }
    return null
}

private fun jsonEscape(s: String): String =
    s.replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "")
        .replace("\t", "\\t")
