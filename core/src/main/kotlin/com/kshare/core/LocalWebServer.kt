package com.kshare.core

import android.content.Context
import android.net.Uri
import android.os.Build
import java.io.BufferedInputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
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
 * TLS, kimlik doğrulama, dosya/asset akışı ve SSE canlı olay kanalı ayrı yöneticilere bölünmüştür.
 */
class LocalWebServer(private val ctx: Context) {
    private val _state = MutableStateFlow(WebServerState())
    val state: StateFlow<WebServerState> = _state.asStateFlow()

    private val auth = WebAuthManager()
    private val sseHub = WebSseHub()

    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var sharedFiles: List<WebSharedFile> = emptyList()
    @Volatile private var lastUris: List<Uri> = emptyList()
    @Volatile private var allowUpload: Boolean = true
    @Volatile private var oneTime: Boolean = false
    @Volatile private var httpsEnabled: Boolean = false
    @Volatile private var certFingerprint: String? = null
    @Volatile private var expiresAtMs: Long = 0L

    private val activeDownloads = AtomicInteger(0)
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
        sharedFiles = uris.mapIndexed { idx, uri -> WebFileStreamer.resolveSharedFile(ctx, uri, idx) }
        auth.resetSession()
        startInternal(durationSeconds, preserveSession = false)
    }

    private fun startInternal(durationSeconds: Int, preserveSession: Boolean) {
        val prevState = _state.value
        val ip = WebTlsManager.findLocalIpv4()
        if (ip == null) {
            certFingerprint = null
            _state.value = WebServerState(
                running = false,
                allowUpload = allowUpload,
                pinEnabled = auth.pinEnabled,
                pinCode = if (auth.pinEnabled) auth.pinCode else null,
                oneTime = oneTime,
                httpsEnabled = httpsEnabled,
                requireApproval = auth.requireApproval,
                pendingRequests = if (preserveSession) auth.sortedPendingRequests() else emptyList(),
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

        val (ss, fingerprint) = WebTlsManager.createServerSocket(ip, httpsEnabled)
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
                pinEnabled = auth.pinEnabled,
                pinCode = if (auth.pinEnabled) auth.pinCode else null,
                oneTime = oneTime,
                httpsEnabled = httpsEnabled,
                requireApproval = auth.requireApproval,
                pendingRequests = if (preserveSession) auth.sortedPendingRequests() else emptyList(),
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
        val url = "$scheme://$ip:${ss.localPort}/${auth.token}"
        val compactFp = certFingerprint?.replace(":", "")?.lowercase(Locale.US)
        val qrUrl = if (httpsEnabled && !compactFp.isNullOrEmpty()) "$url#fp=$compactFp" else url

        _state.value = WebServerState(
            running = true,
            url = url,
            qrUrl = qrUrl,
            allowUpload = allowUpload,
            pinEnabled = auth.pinEnabled,
            pinCode = if (auth.pinEnabled) auth.pinCode else null,
            oneTime = oneTime,
            httpsEnabled = httpsEnabled,
            requireApproval = auth.requireApproval,
            pendingRequests = if (preserveSession) auth.sortedPendingRequests() else emptyList(),
            certFingerprint = certFingerprint,
            sharedCount = sharedFiles.size,
            remainingSeconds = durationSeconds,
            downloadCount = if (preserveSession) prevState.downloadCount else 0,
            received = if (preserveSession) prevState.received else emptyList(),
        )

        timerTask?.cancel(false)
        timerTask = scheduler.scheduleAtFixedRate(
            {
                auth.cleanupAccessRecords(System.currentTimeMillis())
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

    fun updateSharedUris(uris: List<Uri>) {
        lastUris = uris
        sharedFiles = uris.mapIndexed { idx, uri -> WebFileStreamer.resolveSharedFile(ctx, uri, idx) }
        _state.update { it.copy(sharedCount = sharedFiles.size) }
        sseHub.broadcast("files", buildFilesJson())
    }

    fun setAllowUpload(enabled: Boolean) {
        allowUpload = enabled
        _state.update { it.copy(allowUpload = enabled) }
        sseHub.broadcast("files", buildFilesJson())
    }

    fun setPinEnabled(enabled: Boolean) {
        val activePin = auth.updatePinEnabled(enabled)
        _state.update { it.copy(pinEnabled = enabled, pinCode = activePin) }
    }

    fun setOneTime(enabled: Boolean) {
        oneTime = enabled
        _state.update { it.copy(oneTime = enabled) }
    }

    fun setRequireApproval(enabled: Boolean) {
        val pending = auth.updateRequireApproval(enabled)
        _state.update { it.copy(requireApproval = enabled, pendingRequests = pending) }
    }

    fun approveRequest(requestId: String) {
        val pending = auth.approveRequest(requestId)
        _state.update { it.copy(pendingRequests = pending) }
    }

    fun denyRequest(requestId: String) {
        val pending = auth.denyRequest(requestId)
        _state.update { it.copy(pendingRequests = pending) }
    }

    fun setHttpsEnabled(enabled: Boolean) {
        if (httpsEnabled == enabled) return
        httpsEnabled = enabled
        val wasRunning = serverSocket != null && _state.value.running
        val hadTlsError = !wasRunning && _state.value.error != null && auth.token.isNotEmpty()
        if (!wasRunning && !hadTlsError) {
            _state.update { it.copy(httpsEnabled = enabled) }
            return
        }
        val remaining = ((expiresAtMs - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(60)
        timerTask?.cancel(false)
        timerTask = null
        val old = serverSocket
        serverSocket = null
        sseHub.closeAll()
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
        auth.clearTransientState()
        sseHub.closeAll()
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
                    WebFileStreamer.sendText(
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

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            runCatching {
                s.soTimeout = HEADER_TIMEOUT_MS
                val clientIp = s.inetAddress?.hostAddress ?: "unknown"
                val input = BufferedInputStream(s.getInputStream(), 65_536)
                val output = s.getOutputStream()

                val requestLine = try {
                    WebFileStreamer.readAsciiLine(input, MAX_HEADER_LINE_BYTES)
                } catch (_: HeaderLimitExceededException) {
                    WebFileStreamer.sendText(output, "414 URI Too Long", "text/plain; charset=utf-8", "Request line too long")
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
                        val line = WebFileStreamer.readAsciiLine(input, MAX_HEADER_LINE_BYTES) ?: break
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
                    WebFileStreamer.sendText(output, "431 Request Header Fields Too Large", "text/plain; charset=utf-8", "Headers too large")
                    return
                }

                s.soTimeout = TRANSFER_TIMEOUT_MS

                val pathOnly = fullPath.substringBefore('?')
                val queryStr = fullPath.substringAfter('?', "")
                val prefix = "/${auth.token}"
                val isHead = method == "HEAD"

                if (!auth.matchesTokenPrefix(pathOnly)) {
                    WebFileStreamer.sendText(output, "403 Forbidden", "text/plain; charset=utf-8", "Forbidden")
                    return
                }

                if ((method == "GET" || isHead) && pathOnly == prefix) {
                    val loc = if (queryStr.isNotEmpty()) "$prefix/?$queryStr" else "$prefix/"
                    WebFileStreamer.sendText(
                        output,
                        "302 Found",
                        "text/plain; charset=utf-8",
                        "Redirecting...",
                        headOnly = isHead,
                        extraHeaders = "Location: $loc\r\n",
                    )
                    output.flush()
                    runCatching { s.shutdownOutput() }
                    return
                }

                val subPath = pathOnly.removePrefix(prefix).ifEmpty { "/" }

                if (method == "GET" || isHead) {
                    if (subPath == "/") {
                        if (!WebFileStreamer.serveWebAsset(ctx, output, "index.html", isHead)) {
                            WebFileStreamer.sendText(
                                output,
                                "200 OK",
                                "text/html; charset=utf-8",
                                buildWebShareHtml(httpsEnabled),
                                headOnly = isHead,
                            )
                        }
                        output.flush()
                        runCatching { s.shutdownOutput() }
                        return
                    }
                    if (isStaticWebAsset(subPath)) {
                        if (!WebFileStreamer.serveWebAsset(ctx, output, subPath.removePrefix("/"), isHead)) {
                            WebFileStreamer.sendText(output, "404 Not Found", "text/plain; charset=utf-8", "Not found", headOnly = isHead)
                        }
                        output.flush()
                        runCatching { s.shutdownOutput() }
                        return
                    }
                }

                if (method == "POST" && subPath == "/api/auth") {
                    val len = (headers["content-length"]?.toIntOrNull() ?: 0).coerceIn(0, 128)
                    val buf = ByteArray(len)
                    var readTotal = 0
                    while (readTotal < len) {
                        val r = input.read(buf, readTotal, len - readTotal)
                        if (r <= 0) break
                        readTotal += r
                    }
                    val entered = String(buf, 0, readTotal, StandardCharsets.UTF_8).trim()
                    when (auth.verifyPin(clientIp, entered)) {
                        PinAuthResult.Locked -> WebFileStreamer.sendText(
                            output,
                            "429 Too Many Requests",
                            "application/json; charset=utf-8",
                            "{\"ok\":false,\"locked\":true}",
                        )
                        PinAuthResult.Ok -> {
                            val secureAttr = if (httpsEnabled) "; Secure" else ""
                            val extra = "Set-Cookie: kshare_pin=${auth.pinCode}; Path=$prefix; HttpOnly; SameSite=Lax$secureAttr\r\n"
                            WebFileStreamer.sendText(
                                output,
                                "200 OK",
                                "application/json; charset=utf-8",
                                "{\"ok\":true}",
                                extraHeaders = extra,
                            )
                        }
                        PinAuthResult.Wrong -> WebFileStreamer.sendText(
                            output,
                            "401 Unauthorized",
                            "application/json; charset=utf-8",
                            "{\"ok\":false}",
                        )
                    }
                    output.flush()
                    runCatching { s.shutdownOutput() }
                    return
                }

                if (!auth.isPinAuthorized(headers)) {
                    WebFileStreamer.sendText(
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
                    when (val result = auth.requestAccess(clientIp, headers)) {
                        AccessRequestResult.Approved -> WebFileStreamer.sendText(
                            output,
                            "200 OK",
                            "application/json; charset=utf-8",
                            "{\"status\":\"approved\"}",
                        )
                        AccessRequestResult.RateLimited -> WebFileStreamer.sendText(
                            output,
                            "429 Too Many Requests",
                            "application/json; charset=utf-8",
                            "{\"status\":\"rate_limited\"}",
                            extraHeaders = "Retry-After: 60\r\n",
                        )
                        is AccessRequestResult.Pending -> {
                            _state.update { it.copy(pendingRequests = result.updatedPending) }
                            val secureAttr = if (httpsEnabled) "; Secure" else ""
                            val extra = "Set-Cookie: kshare_client=${result.clientId}; Path=$prefix; HttpOnly; SameSite=Lax$secureAttr\r\n"
                            WebFileStreamer.sendText(
                                output,
                                "200 OK",
                                "application/json; charset=utf-8",
                                "{\"status\":\"pending\"}",
                                extraHeaders = extra,
                            )
                        }
                    }
                    output.flush()
                    runCatching { s.shutdownOutput() }
                    return
                }

                if ((method == "GET" || isHead) && subPath == "/api/approval-status") {
                    val status = auth.clientApprovalStatus(headers)
                    WebFileStreamer.sendText(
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

                val approvalStatus = auth.clientApprovalStatus(headers)
                if (approvalStatus != "approved") {
                    WebFileStreamer.sendText(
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

                if (method == "GET" && subPath == "/api/events") {
                    sseHub.attachAndBlock(s, output)
                    return
                }

                when {
                    (method == "GET" || isHead) && subPath == "/api/files" -> {
                        WebFileStreamer.sendText(output, "200 OK", "application/json; charset=utf-8", buildFilesJson(), headOnly = isHead)
                    }
                    (method == "GET" || isHead) && subPath.startsWith("/file/") -> {
                        val idx = subPath.removePrefix("/file/").substringBefore('/').toIntOrNull()
                        val item = idx?.let { sharedFiles.getOrNull(it) }
                        if (item == null) {
                            WebFileStreamer.sendText(output, "404 Not Found", "text/plain; charset=utf-8", "Not found", headOnly = isHead)
                        } else {
                            WebFileStreamer.streamFile(
                                ctx = ctx,
                                output = output,
                                item = item,
                                rangeHeader = headers["range"],
                                headOnly = isHead,
                                inline = false,
                                onDownloadStart = ::onDownloadStart,
                                onDownloadEnd = ::onDownloadEnd,
                            )
                        }
                    }
                    (method == "GET" || isHead) && subPath.startsWith("/raw/") -> {
                        val idx = subPath.removePrefix("/raw/").substringBefore('/').toIntOrNull()
                        val item = idx?.let { sharedFiles.getOrNull(it) }
                        if (item == null) {
                            WebFileStreamer.sendText(output, "404 Not Found", "text/plain; charset=utf-8", "Not found", headOnly = isHead)
                        } else {
                            WebFileStreamer.streamFile(
                                ctx = ctx,
                                output = output,
                                item = item,
                                rangeHeader = headers["range"],
                                headOnly = isHead,
                                inline = true,
                                onDownloadStart = {},
                                onDownloadEnd = {},
                            )
                        }
                    }
                    (method == "GET" || isHead) && subPath == "/all.zip" -> {
                        WebFileStreamer.streamZip(
                            ctx = ctx,
                            output = output,
                            sharedFiles = sharedFiles,
                            headOnly = isHead,
                            onDownloadStart = ::onDownloadStart,
                            onDownloadEnd = ::onDownloadEnd,
                        )
                    }
                    method == "POST" && subPath == "/upload" -> {
                        if (!allowUpload) {
                            WebFileStreamer.sendText(output, "403 Forbidden", "text/plain; charset=utf-8", "Uploads disabled")
                            return
                        }
                        val len = headers["content-length"]?.toLongOrNull()
                        if (len == null || len < 0L) {
                            WebFileStreamer.sendText(output, "411 Length Required", "application/json; charset=utf-8", "{\"ok\":false}")
                            return
                        }
                        if (len > WebFileStreamer.MAX_UPLOAD_BYTES) {
                            WebFileStreamer.sendText(output, "413 Payload Too Large", "application/json; charset=utf-8", "{\"ok\":false}")
                            return
                        }
                        val rawName = headers["x-file-name"]
                            ?: WebFileStreamer.queryParam(queryStr, "name")
                            ?: "file_${System.currentTimeMillis()}"
                        val decodedName = runCatching { URLDecoder.decode(rawName, "UTF-8") }.getOrDefault(rawName)
                        val saved = WebFileStreamer.saveUploadedStream(ctx, input, decodedName, len)
                        if (saved != null) {
                            _state.update { st -> st.copy(received = listOf(saved) + st.received) }
                            WebFileStreamer.sendText(output, "200 OK", "application/json; charset=utf-8", "{\"ok\":true}")
                        } else {
                            WebFileStreamer.sendText(output, "400 Bad Request", "application/json; charset=utf-8", "{\"ok\":false}")
                        }
                    }
                    method == "POST" && subPath == "/text" -> {
                        if (!allowUpload) {
                            WebFileStreamer.sendText(output, "403 Forbidden", "text/plain; charset=utf-8", "Uploads disabled")
                            return
                        }
                        val len = headers["content-length"]?.toIntOrNull()
                        if (len == null || len < 0 || len > MAX_TEXT_BYTES) {
                            WebFileStreamer.sendText(output, "413 Payload Too Large", "application/json; charset=utf-8", "{\"ok\":false}")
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
                            WebFileStreamer.sendText(output, "400 Bad Request", "application/json; charset=utf-8", "{\"ok\":false}")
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
                        WebFileStreamer.sendText(output, "200 OK", "application/json; charset=utf-8", "{\"ok\":true}")
                    }
                    else -> {
                        WebFileStreamer.sendText(output, "404 Not Found", "text/plain; charset=utf-8", "Not found", headOnly = isHead)
                    }
                }
                output.flush()
                runCatching { s.shutdownOutput() }
            }
        }
    }

    private fun isStaticWebAsset(subPath: String): Boolean =
        subPath.startsWith("/css/") ||
            subPath.startsWith("/js/") ||
            subPath == "/manifest.json" ||
            subPath == "/favicon.svg"

    private fun onDownloadStart(name: String) {
        activeDownloads.incrementAndGet()
        _state.update { it.copy(activeDownload = name) }
    }

    private fun onDownloadEnd(completed: Boolean) {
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

    private fun buildFilesJson(): String {
        val deviceName = WebFileStreamer.jsonEscape(Build.MODEL.ifBlank { "Android" })
        val items = sharedFiles.mapIndexed { idx, f ->
            val previewPart = f.textPreview?.let { ",\"preview\":\"${WebFileStreamer.jsonEscape(it)}\"" } ?: ""
            "{\"index\":$idx,\"name\":\"${WebFileStreamer.jsonEscape(f.name)}\",\"size\":\"${WebFileStreamer.jsonEscape(FileStore.sizeText(f.size))}\",\"rawSize\":${f.size},\"media\":\"${f.mediaType}\"$previewPart}"
        }.joinToString(",")
        return "{\"deviceName\":\"$deviceName\",\"allowUpload\":$allowUpload,\"https\":$httpsEnabled,\"files\":[$items]}"
    }

    private companion object {
        const val MAX_CONCURRENT_CLIENTS = 16
        const val HEADER_TIMEOUT_MS = 15_000
        const val TRANSFER_TIMEOUT_MS = 60_000
        const val MAX_HEADER_LINE_BYTES = 4_096
        const val MAX_HEADER_COUNT = 64
        const val MAX_TOTAL_HEADER_BYTES = 16_384
        const val MAX_TEXT_BYTES = 64 * 1024
    }
}
