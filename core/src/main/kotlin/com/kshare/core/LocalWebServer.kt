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
    private val guard = WebAccessGuard()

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
        token = WebHttpUtils.generateToken()
        pinCode = WebHttpUtils.generatePin()
        guard.clearAll()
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
                pendingRequests = if (preserveSession) guard.sortedPendingRequests() else emptyList(),
                sharedCount = sharedFiles.size,
                downloadCount = if (preserveSession) prevState.downloadCount else 0,
                received = if (preserveSession) prevState.received else emptyList(),
                error = WebHttpUtils.webTr(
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
                WebHttpUtils.webTr(
                    "HTTPS (TLS) sunucusu başlatılamadı. Güvenlik için şifresiz HTTP'ye geçilmedi.",
                    "Failed to start HTTPS (TLS) server. Did not fall back to unencrypted HTTP.",
                )
            } else {
                WebHttpUtils.webTr("Yerel sunucu başlatılamadı.", "Failed to start local server.")
            }
            _state.value = WebServerState(
                running = false,
                allowUpload = allowUpload,
                pinEnabled = pinEnabled,
                pinCode = if (pinEnabled) pinCode else null,
                oneTime = oneTime,
                httpsEnabled = httpsEnabled,
                requireApproval = requireApproval,
                pendingRequests = if (preserveSession) guard.sortedPendingRequests() else emptyList(),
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
            pendingRequests = if (preserveSession) guard.sortedPendingRequests() else emptyList(),
            certFingerprint = certFingerprint,
            sharedCount = sharedFiles.size,
            remainingSeconds = durationSeconds,
            downloadCount = if (preserveSession) prevState.downloadCount else 0,
            received = if (preserveSession) prevState.received else emptyList(),
        )

        timerTask?.cancel(false)
        timerTask = scheduler.scheduleAtFixedRate(
            {
                guard.cleanupAccessRecords(System.currentTimeMillis())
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

            override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?): String? =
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
            pinCode = WebHttpUtils.generatePin()
        }
        guard.clearPinRates()
        _state.update { it.copy(pinEnabled = enabled, pinCode = if (enabled) pinCode else null) }
    }

    fun setOneTime(enabled: Boolean) {
        oneTime = enabled
        _state.update { it.copy(oneTime = enabled) }
    }

    fun setRequireApproval(enabled: Boolean) {
        requireApproval = enabled
        if (!enabled) {
            guard.approveAllPending()
        }
        _state.update {
            it.copy(
                requireApproval = enabled,
                pendingRequests = guard.sortedPendingRequests(),
            )
        }
    }

    fun approveRequest(requestId: String) {
        guard.approve(requestId)
        _state.update { it.copy(pendingRequests = guard.sortedPendingRequests()) }
    }

    fun denyRequest(requestId: String) {
        guard.deny(requestId)
        _state.update { it.copy(pendingRequests = guard.sortedPendingRequests()) }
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
        guard.clearAll()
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

    private fun acceptLoop(ss: ServerSocket) {
        while (!ss.isClosed && serverSocket === ss) {
            val client = runCatching { ss.accept() }.getOrNull() ?: break
            if (!clientSlots.tryAcquire()) {
                runCatching {
                    client.soTimeout = 2_000
                    WebHttpUtils.sendText(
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

    private fun isPinAuthorized(headers: Map<String, String>): Boolean {
        if (!pinEnabled) return true
        val expected = pinCode
        val fromHeader = headers["x-kshare-pin"]?.trim()
        if (fromHeader != null && WebHttpUtils.constantTimeEquals(fromHeader, expected)) return true
        val fromCookie = WebHttpUtils.readCookie(headers, "kshare_pin")
        if (fromCookie != null && WebHttpUtils.constantTimeEquals(fromCookie, expected)) return true
        return false
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            runCatching {
                s.soTimeout = HEADER_TIMEOUT_MS
                val clientIp = s.inetAddress?.hostAddress ?: "unknown"
                val input = BufferedInputStream(s.getInputStream(), 65_536)
                val output = s.getOutputStream()

                val parsed = WebHttpUtils.parseRequest(input)
                val req = when (parsed) {
                    is ParsedHttpRequest.Ok -> parsed
                    ParsedHttpRequest.UriTooLong -> {
                        WebHttpUtils.sendText(output, "414 URI Too Long", "text/plain; charset=utf-8", "Request line too long")
                        return
                    }
                    ParsedHttpRequest.HeadersTooLarge -> {
                        WebHttpUtils.sendText(output, "431 Request Header Fields Too Large", "text/plain; charset=utf-8", "Headers too large")
                        return
                    }
                    ParsedHttpRequest.Empty, ParsedHttpRequest.Malformed -> return
                }

                val method = req.method
                val fullPath = req.fullPath
                val headers = req.headers
                s.soTimeout = TRANSFER_TIMEOUT_MS

                val pathOnly = fullPath.substringBefore('?')
                val queryStr = fullPath.substringAfter('?', "")
                val prefix = "/$token"

                if (!WebHttpUtils.constantTimePrefixMatch(pathOnly, prefix)) {
                    WebHttpUtils.sendText(output, "403 Forbidden", "text/plain; charset=utf-8", "Forbidden")
                    return
                }

                val subPath = pathOnly.removePrefix(prefix).ifEmpty { "/" }
                val isHead = method == "HEAD"

                if ((method == "GET" || isHead) && subPath == "/") {
                    WebHttpUtils.sendText(output, "200 OK", "text/html; charset=utf-8", buildWebShareHtml(httpsEnabled), headOnly = isHead)
                    output.flush()
                    runCatching { s.shutdownOutput() }
                    return
                }

                if (method == "POST" && subPath == "/api/auth") {
                    handlePinAuth(clientIp, headers, input, output, prefix)
                    output.flush()
                    runCatching { s.shutdownOutput() }
                    return
                }

                if (!isPinAuthorized(headers)) {
                    WebHttpUtils.sendText(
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
                    handleRequestAccess(clientIp, headers, output, prefix)
                    output.flush()
                    runCatching { s.shutdownOutput() }
                    return
                }

                val clientId = WebHttpUtils.readCookie(headers, "kshare_client")
                if ((method == "GET" || isHead) && subPath == "/api/approval-status") {
                    val status = guard.statusOf(clientId, requireApproval)
                    WebHttpUtils.sendText(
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

                val approvalStatus = guard.statusOf(clientId, requireApproval)
                if (approvalStatus != "approved") {
                    WebHttpUtils.sendText(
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
                        WebHttpUtils.sendText(output, "200 OK", "application/json; charset=utf-8", buildFilesJson(), headOnly = isHead)
                    }
                    (method == "GET" || isHead) && subPath.startsWith("/file/") -> {
                        val idx = subPath.removePrefix("/file/").substringBefore('/').toIntOrNull()
                        val item = idx?.let { sharedFiles.getOrNull(it) }
                        if (item == null) {
                            WebHttpUtils.sendText(output, "404 Not Found", "text/plain; charset=utf-8", "Not found", headOnly = isHead)
                        } else {
                            streamFile(output, item, headers["range"], headOnly = isHead, inline = false)
                        }
                    }
                    (method == "GET" || isHead) && subPath.startsWith("/raw/") -> {
                        val idx = subPath.removePrefix("/raw/").substringBefore('/').toIntOrNull()
                        val item = idx?.let { sharedFiles.getOrNull(it) }
                        if (item == null) {
                            WebHttpUtils.sendText(output, "404 Not Found", "text/plain; charset=utf-8", "Not found", headOnly = isHead)
                        } else {
                            streamFile(output, item, headers["range"], headOnly = isHead, inline = true)
                        }
                    }
                    (method == "GET" || isHead) && subPath == "/all.zip" -> {
                        streamZip(output, headOnly = isHead)
                    }
                    method == "POST" && subPath == "/upload" -> {
                        handleUpload(headers, queryStr, input, output)
                    }
                    method == "POST" && subPath == "/text" -> {
                        handleTextUpload(headers, input, output)
                    }
                    else -> {
                        WebHttpUtils.sendText(output, "404 Not Found", "text/plain; charset=utf-8", "Not found", headOnly = isHead)
                    }
                }
                output.flush()
                runCatching { s.shutdownOutput() }
            }
        }
    }

    private fun handlePinAuth(
        clientIp: String,
        headers: Map<String, String>,
        input: InputStream,
        output: OutputStream,
        prefix: String,
    ) {
        val now = System.currentTimeMillis()
        if (guard.isPinLocked(clientIp, now)) {
            WebHttpUtils.sendText(output, "429 Too Many Requests", "application/json; charset=utf-8", "{\"ok\":false,\"locked\":true}")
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
        if (!pinEnabled || WebHttpUtils.constantTimeEquals(entered, pinCode)) {
            guard.recordPinSuccess(clientIp, now)
            val secureAttr = if (httpsEnabled) "; Secure" else ""
            val extra = "Set-Cookie: kshare_pin=$pinCode; Path=$prefix; HttpOnly; SameSite=Lax$secureAttr\r\n"
            WebHttpUtils.sendText(output, "200 OK", "application/json; charset=utf-8", "{\"ok\":true}", extraHeaders = extra)
        } else {
            guard.recordPinFailure(clientIp, now)
            WebHttpUtils.sendText(output, "401 Unauthorized", "application/json; charset=utf-8", "{\"ok\":false}")
        }
    }

    private fun handleRequestAccess(
        clientIp: String,
        headers: Map<String, String>,
        output: OutputStream,
        prefix: String,
    ) {
        if (!requireApproval) {
            WebHttpUtils.sendText(output, "200 OK", "application/json; charset=utf-8", "{\"status\":\"approved\"}")
            return
        }
        val now = System.currentTimeMillis()
        val existingCid = WebHttpUtils.readCookie(headers, "kshare_client")
        if (existingCid != null && guard.isApproved(existingCid, now)) {
            WebHttpUtils.sendText(output, "200 OK", "application/json; charset=utf-8", "{\"status\":\"approved\"}")
            return
        }
        val cid = if (existingCid != null && existingCid.length in 8..32 && existingCid.all { it.isLetterOrDigit() }) {
            existingCid
        } else {
            WebHttpUtils.generateClientId()
        }
        if (!guard.allowAccessRequest(clientIp, now)) {
            WebHttpUtils.sendText(
                output,
                "429 Too Many Requests",
                "application/json; charset=utf-8",
                "{\"status\":\"rate_limited\"}",
                extraHeaders = "Retry-After: 60\r\n",
            )
            return
        }
        val customClient = headers["x-kshare-client"]
            ?.replace(Regex("[\\u0000-\\u001F\\u007F]"), "")
            ?.trim()
            ?.take(40)
            ?.ifEmpty { null }
        val label = customClient ?: WebHttpUtils.parseUserAgentLabel(headers["user-agent"])
        if (guard.addPendingRequest(cid, clientIp, label, now)) {
            _state.update { it.copy(pendingRequests = guard.sortedPendingRequests()) }
        }
        val secureAttr = if (httpsEnabled) "; Secure" else ""
        val extra = "Set-Cookie: kshare_client=$cid; Path=$prefix; HttpOnly; SameSite=Lax$secureAttr\r\n"
        WebHttpUtils.sendText(output, "200 OK", "application/json; charset=utf-8", "{\"status\":\"pending\"}", extraHeaders = extra)
    }

    private fun handleUpload(
        headers: Map<String, String>,
        queryStr: String,
        input: InputStream,
        output: OutputStream,
    ) {
        if (!allowUpload) {
            WebHttpUtils.sendText(output, "403 Forbidden", "text/plain; charset=utf-8", "Uploads disabled")
            return
        }
        val len = headers["content-length"]?.toLongOrNull()
        if (len == null || len < 0L) {
            WebHttpUtils.sendText(output, "411 Length Required", "application/json; charset=utf-8", "{\"ok\":false}")
            return
        }
        if (len > MAX_UPLOAD_BYTES) {
            WebHttpUtils.sendText(output, "413 Payload Too Large", "application/json; charset=utf-8", "{\"ok\":false}")
            return
        }
        val rawName = headers["x-file-name"]
            ?: WebHttpUtils.queryParam(queryStr, "name")
            ?: "file_${System.currentTimeMillis()}"
        val decodedName = runCatching { URLDecoder.decode(rawName, "UTF-8") }.getOrDefault(rawName)
        val saved = saveUploadedStream(input, decodedName, len)
        if (saved != null) {
            _state.update { st -> st.copy(received = listOf(saved) + st.received) }
            WebHttpUtils.sendText(output, "200 OK", "application/json; charset=utf-8", "{\"ok\":true}")
        } else {
            WebHttpUtils.sendText(output, "400 Bad Request", "application/json; charset=utf-8", "{\"ok\":false}")
        }
    }

    private fun handleTextUpload(
        headers: Map<String, String>,
        input: InputStream,
        output: OutputStream,
    ) {
        if (!allowUpload) {
            WebHttpUtils.sendText(output, "403 Forbidden", "text/plain; charset=utf-8", "Uploads disabled")
            return
        }
        val len = headers["content-length"]?.toIntOrNull()
        if (len == null || len < 0 || len > MAX_TEXT_BYTES) {
            WebHttpUtils.sendText(output, "413 Payload Too Large", "application/json; charset=utf-8", "{\"ok\":false}")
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
            WebHttpUtils.sendText(output, "400 Bad Request", "application/json; charset=utf-8", "{\"ok\":false}")
            return
        }
        val text = String(buf, 0, readTotal, StandardCharsets.UTF_8).trim()
        if (text.isNotEmpty()) {
            val item = WebReceivedItem(
                id = System.nanoTime(),
                name = WebHttpUtils.webTr("Metin / Bağlantı", "Text / Link"),
                size = text.length.toLong(),
                text = text,
            )
            _state.update { st -> st.copy(received = listOf(item) + st.received) }
        }
        WebHttpUtils.sendText(output, "200 OK", "application/json; charset=utf-8", "{\"ok\":true}")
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
            WebHttpUtils.sendText(output, "404 Not Found", "text/plain; charset=utf-8", "File unavailable")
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
                    WebHttpUtils.skipFully(ins, start)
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
        val cleanName = WebHttpUtils.sanitizeUploadName(rawName)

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
            val previewPart = f.textPreview?.let { ",\"preview\":\"${WebHttpUtils.jsonEscape(it)}\"" } ?: ""
            "{\"index\":$idx,\"name\":\"${WebHttpUtils.jsonEscape(f.name)}\",\"size\":\"${WebHttpUtils.jsonEscape(FileStore.sizeText(f.size))}\",\"rawSize\":${f.size},\"media\":\"${f.mediaType}\"$previewPart}"
        }.joinToString(",")
        return "{\"allowUpload\":$allowUpload,\"https\":$httpsEnabled,\"files\":[$items]}"
    }

    private companion object {
        const val TLS_KEY_ALIAS = "kshare_local_https"
        const val SOCKET_BACKLOG = 32
        const val MAX_CONCURRENT_CLIENTS = 16
        const val HEADER_TIMEOUT_MS = 15_000
        const val TRANSFER_TIMEOUT_MS = 60_000
        const val MAX_UPLOAD_BYTES = 4L * 1024L * 1024L * 1024L
        const val MAX_TEXT_BYTES = 64 * 1024
    }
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
    val (mime, media) = WebHttpUtils.detectMimeAndMedia(name)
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
