package com.kshare.desktop.net

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class WebAccessStatus { Pending, Approved, Denied }

data class WebAccessClient(
    val id: String,
    val label: String,
    val ip: String,
    val status: WebAccessStatus,
    val firstSeenMs: Long,
)

data class WebReceivedItem(
    val id: String,
    val name: String,
    val file: File?,
    val noteText: String?,
    val size: Long,
    val timestampMs: Long,
    val fromLabel: String,
)

data class WebQrConfig(
    val requireApproval: Boolean = true,
    val allowUploads: Boolean = true,
    val pinEnabled: Boolean = false,
    val oneTimeShare: Boolean = false,
    val httpsEnabled: Boolean = false,
)

data class WebQrState(
    val running: Boolean = false,
    val url: String = "",
    val port: Int = 0,
    val token: String = "",
    val pinCode: String = "",
    val sha256Fingerprint: String? = null,
    val remainingSeconds: Int = 0,
    val config: WebQrConfig = WebQrConfig(),
    val sharedFiles: List<File> = emptyList(),
    val receivedItems: List<WebReceivedItem> = emptyList(),
    val accessClients: List<WebAccessClient> = emptyList(),
    val error: String? = null,
)

class DesktopWebServer(
    private val deviceNameProvider: () -> String,
    private val downloadDirProvider: () -> File,
    private val onFileReceived: () -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val random = SecureRandom()
    private val saveLock = Any()
    private val oneTimeTriggered = AtomicBoolean(false)

    private val _state = MutableStateFlow(WebQrState())
    val state: StateFlow<WebQrState> = _state.asStateFlow()

    @Volatile private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var timerJob: Job? = null
    private val clients = ConcurrentHashMap<String, WebAccessClient>()
    private val pinVerifiedIps = ConcurrentHashMap.newKeySet<String>()

    fun start(initialFiles: List<File> = emptyList()) {
        val current = _state.value
        val mergedFiles = (current.sharedFiles + initialFiles)
            .filter { it.isFile && it.canRead() }
            .distinctBy { it.absolutePath }

        if (current.running) {
            if (initialFiles.isNotEmpty()) {
                _state.update { it.copy(sharedFiles = mergedFiles) }
            }
            return
        }

        val token = randomToken(10)
        val pin = current.pinCode.ifBlank { randomPin() }
        clients.clear()
        pinVerifiedIps.clear()
        oneTimeTriggered.set(false)
        startSocketInternal(
            config = current.config,
            token = token,
            pin = pin,
            sharedFiles = mergedFiles,
            receivedItems = current.receivedItems,
            remainingSeconds = SESSION_TTL_SEC,
        )
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        timerJob?.cancel()
        timerJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        clients.clear()
        pinVerifiedIps.clear()
        _state.update {
            it.copy(
                running = false,
                url = "",
                port = 0,
                remainingSeconds = 0,
                accessClients = emptyList(),
                error = null,
            )
        }
    }

    fun dispose() {
        stop()
        scope.cancel()
    }

    fun updateConfig(transform: (WebQrConfig) -> WebQrConfig) {
        val prev = _state.value
        val nextCfg = transform(prev.config)
        val nextPin = if (nextCfg.pinEnabled && prev.pinCode.isBlank()) randomPin() else prev.pinCode
        if (!nextCfg.pinEnabled || nextPin != prev.pinCode) {
            pinVerifiedIps.clear()
        }
        val httpsChanged = prev.config.httpsEnabled != nextCfg.httpsEnabled

        if (!prev.running) {
            _state.update { it.copy(config = nextCfg, pinCode = nextPin) }
            return
        }

        if (httpsChanged) {
            val keepClients = HashMap(clients)
            acceptJob?.cancel()
            timerJob?.cancel()
            runCatching { serverSocket?.close() }
            serverSocket = null
            clients.clear()
            clients.putAll(keepClients)
            startSocketInternal(
                config = nextCfg,
                token = prev.token.ifBlank { randomToken(10) },
                pin = nextPin,
                sharedFiles = prev.sharedFiles,
                receivedItems = prev.receivedItems,
                remainingSeconds = prev.remainingSeconds.coerceAtLeast(60),
            )
        } else {
            _state.update { it.copy(config = nextCfg, pinCode = nextPin) }
        }
    }

    fun addSharedFiles(files: List<File>) {
        val valid = files.filter { it.isFile && it.canRead() }
        if (valid.isEmpty()) return
        _state.update { s ->
            s.copy(sharedFiles = (s.sharedFiles + valid).distinctBy { it.absolutePath })
        }
    }

    fun removeSharedFile(file: File) {
        _state.update { s ->
            s.copy(sharedFiles = s.sharedFiles.filterNot { it.absolutePath == file.absolutePath })
        }
    }

    fun clearSharedFiles() {
        _state.update { it.copy(sharedFiles = emptyList()) }
    }

    fun approveClient(clientId: String) {
        clients.computeIfPresent(clientId) { _, c -> c.copy(status = WebAccessStatus.Approved) }
        publishClients()
    }

    fun denyClient(clientId: String) {
        clients.computeIfPresent(clientId) { _, c -> c.copy(status = WebAccessStatus.Denied) }
        publishClients()
    }

    private fun startSocketInternal(
        config: WebQrConfig,
        token: String,
        pin: String,
        sharedFiles: List<File>,
        receivedItems: List<WebReceivedItem>,
        remainingSeconds: Int,
    ) {
        scope.launch {
            try {
                val ip = DesktopLanDiscovery.findLocalLanIp() ?: "127.0.0.1"
                val tls = if (config.httpsEnabled) {
                    DesktopSelfSignedTls.create(ip, deviceNameProvider())
                } else {
                    null
                }

                val bindAddr = runCatching { InetAddress.getByName("0.0.0.0") }.getOrNull()
                val srv = if (tls != null) {
                    tls.sslContext.serverSocketFactory.createServerSocket(0, 32, bindAddr)
                } else {
                    ServerSocket(0, 32, bindAddr)
                }

                serverSocket = srv
                val scheme = if (tls != null) "https" else "http"
                val url = "$scheme://$ip:${srv.localPort}/$token"

                _state.update {
                    it.copy(
                        running = true,
                        url = url,
                        port = srv.localPort,
                        token = token,
                        pinCode = pin,
                        sha256Fingerprint = tls?.sha256Fingerprint,
                        remainingSeconds = remainingSeconds,
                        config = config,
                        sharedFiles = sharedFiles,
                        receivedItems = receivedItems,
                        accessClients = clients.values.sortedByDescending { c -> c.firstSeenMs },
                        error = null,
                    )
                }

                acceptJob = scope.launch {
                    while (!srv.isClosed) {
                        val sock = try {
                            srv.accept()
                        } catch (_: Exception) {
                            break
                        }
                        launch { handleConnection(sock) }
                    }
                }

                timerJob = scope.launch {
                    var left = remainingSeconds
                    while (left > 0 && serverSocket === srv && !srv.isClosed) {
                        delay(1_000L)
                        left--
                        _state.update { it.copy(remainingSeconds = left) }
                    }
                    if (serverSocket === srv && left <= 0) {
                        stop()
                    }
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        running = false,
                        error = "Web QR server failed: ${e.message ?: e.javaClass.simpleName}",
                    )
                }
            }
        }
    }

    private fun handleConnection(socket: Socket) {
        socket.use { sock ->
            runCatching {
                sock.soTimeout = 30_000
                val ins = BufferedInputStream(sock.getInputStream(), 64 * 1024)
                val out = BufferedOutputStream(sock.getOutputStream(), 64 * 1024)

                val reqLine = readLineAscii(ins) ?: return
                val parts = reqLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase(Locale.US)
                val rawPath = parts[1].substringBefore('?')

                val headers = HashMap<String, String>()
                while (true) {
                    val line = readLineAscii(ins) ?: break
                    if (line.isEmpty()) break
                    val sep = line.indexOf(':')
                    if (sep > 0) {
                        headers[line.substring(0, sep).trim().lowercase(Locale.US)] =
                            line.substring(sep + 1).trim()
                    }
                }

                if (method == "HEAD" || method == "OPTIONS") {
                    writeTextResponse(out, 200, "OK", "text/plain", "")
                    return
                }

                val st = _state.value
                val prefix = "/${st.token}"
                if (!rawPath.startsWith(prefix)) {
                    writeTextResponse(out, 404, "Not Found", "text/plain", "Not Found")
                    return
                }

                val subPath = rawPath.removePrefix(prefix).ifEmpty { "/" }
                val isKnownRoute = (method == "GET" && (subPath == "/" || subPath == "" || subPath == "/api/status" || subPath.startsWith("/download/"))) ||
                    (method == "POST" && (subPath == "/api/pin" || subPath == "/upload" || subPath == "/note"))
                if (!isKnownRoute) {
                    writeTextResponse(out, 404, "Not Found", "text/plain", "Not Found")
                    return
                }

                val cookies = parseCookies(headers["cookie"])
                val ip = sock.inetAddress?.hostAddress ?: "unknown"
                val label = parseUserAgentLabel(headers["user-agent"])
                val client = registerOrGetClient(ip, label, st.config.requireApproval)

                val pinValid = !st.config.pinEnabled || cookies["ks_pin"] == st.pinCode || ip in pinVerifiedIps
                val isApproved = !st.config.requireApproval || client.status == WebAccessStatus.Approved

                when {
                    method == "GET" && (subPath == "/" || subPath == "") -> {
                        writeTextResponse(
                            out = out,
                            code = 200,
                            reason = "OK",
                            contentType = "text/html; charset=utf-8",
                            body = buildWebHtml(st.token, deviceNameProvider()),
                        )
                    }

                    method == "GET" && subPath == "/api/status" -> {
                        val statusStr = when {
                            !st.config.requireApproval -> "approved"
                            client.status == WebAccessStatus.Approved -> "approved"
                            client.status == WebAccessStatus.Denied -> "denied"
                            else -> "pending"
                        }
                        val filesJson = if (isApproved && pinValid) {
                            st.sharedFiles.mapIndexed { idx, f ->
                                "{\"index\":$idx,\"name\":\"${escapeJson(f.name)}\",\"size\":${f.length()}}"
                            }.joinToString(",", "[", "]")
                        } else {
                            "[]"
                        }
                        val json = buildString {
                            append('{')
                            append("\"device\":\"${escapeJson(deviceNameProvider())}\",")
                            append("\"access\":\"$statusStr\",")
                            append("\"needsPin\":${st.config.pinEnabled && !pinValid},")
                            append("\"allowUploads\":${st.config.allowUploads},")
                            append("\"files\":$filesJson")
                            append('}')
                        }
                        writeTextResponse(
                            out = out,
                            code = 200,
                            reason = "OK",
                            contentType = "application/json; charset=utf-8",
                            body = json,
                        )
                    }

                    method == "POST" && subPath == "/api/pin" -> {
                        val len = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 256) ?: 0
                        val body = readExactBytes(ins, len).toString(StandardCharsets.UTF_8).trim()
                        if (!st.config.pinEnabled || body == st.pinCode) {
                            pinVerifiedIps.add(ip)
                            val pinCookie = "ks_pin=${st.pinCode}; Path=/; HttpOnly; SameSite=Lax"
                            writeTextResponse(
                                out = out,
                                code = 200,
                                reason = "OK",
                                contentType = "application/json",
                                body = "{\"ok\":true}",
                                extraCookies = listOf(pinCookie),
                            )
                        } else {
                            writeTextResponse(out, 403, "Forbidden", "application/json", "{\"ok\":false}")
                        }
                    }

                    method == "GET" && subPath.startsWith("/download/") -> {
                        if (!isApproved || !pinValid) {
                            writeTextResponse(out, 403, "Forbidden", "text/plain", "Access denied")
                            return
                        }
                        val idx = subPath.removePrefix("/download/").toIntOrNull()
                        val file = idx?.let { st.sharedFiles.getOrNull(it) }
                        if (file == null || !file.isFile || !file.canRead()) {
                            writeTextResponse(out, 404, "Not Found", "text/plain", "File not found")
                            return
                        }
                        streamFileResponse(out, file)
                        if (st.config.oneTimeShare && oneTimeTriggered.compareAndSet(false, true)) {
                            scope.launch {
                                delay(1_200L)
                                stop()
                            }
                        }
                    }

                    method == "POST" && subPath == "/upload" -> {
                        if (!isApproved || !pinValid || !st.config.allowUploads) {
                            writeTextResponse(out, 403, "Forbidden", "application/json", "{\"ok\":false}")
                            return
                        }
                        val contentLen = headers["content-length"]?.toLongOrNull() ?: -1L
                        if (contentLen <= 0L) {
                            writeTextResponse(out, 400, "Bad Request", "application/json", "{\"ok\":false}")
                            return
                        }
                        val encodedName = headers["x-file-name"].orEmpty()
                        val decodedName = runCatching {
                            URLDecoder.decode(encodedName, StandardCharsets.UTF_8.name())
                        }.getOrDefault(encodedName).ifBlank { "upload_${System.currentTimeMillis()}.bin" }

                        val saved = saveUploadedStream(decodedName, contentLen, ins)
                        val item = WebReceivedItem(
                            id = "f_${System.nanoTime()}",
                            name = saved.name,
                            file = saved,
                            noteText = null,
                            size = saved.length(),
                            timestampMs = System.currentTimeMillis(),
                            fromLabel = "${client.label} · ${client.ip}",
                        )
                        _state.update { it.copy(receivedItems = listOf(item) + it.receivedItems) }
                        onFileReceived()
                        writeTextResponse(
                            out = out,
                            code = 200,
                            reason = "OK",
                            contentType = "application/json",
                            body = "{\"ok\":true,\"name\":\"${escapeJson(saved.name)}\"}",
                        )
                    }

                    method == "POST" && subPath == "/note" -> {
                        if (!isApproved || !pinValid || !st.config.allowUploads) {
                            writeTextResponse(out, 403, "Forbidden", "application/json", "{\"ok\":false}")
                            return
                        }
                        val len = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 65_536) ?: 0
                        val text = readExactBytes(ins, len).toString(StandardCharsets.UTF_8).trim()
                        if (text.isEmpty()) {
                            writeTextResponse(out, 400, "Bad Request", "application/json", "{\"ok\":false}")
                            return
                        }
                        val item = WebReceivedItem(
                            id = "n_${System.nanoTime()}",
                            name = text.lines().first().take(48),
                            file = null,
                            noteText = text,
                            size = text.toByteArray(StandardCharsets.UTF_8).size.toLong(),
                            timestampMs = System.currentTimeMillis(),
                            fromLabel = "${client.label} · ${client.ip}",
                        )
                        _state.update { it.copy(receivedItems = listOf(item) + it.receivedItems) }
                        writeTextResponse(out, 200, "OK", "application/json", "{\"ok\":true}")
                    }

                    else -> writeTextResponse(out, 404, "Not Found", "text/plain", "Not Found")
                }
            }
        }
    }

    private fun registerOrGetClient(
        ip: String,
        label: String,
        requireApproval: Boolean,
    ): WebAccessClient {
        var changed = false
        val client = clients.compute(ip) { _, existing ->
            if (existing == null) {
                changed = true
                WebAccessClient(
                    id = ip,
                    label = label,
                    ip = ip,
                    status = if (requireApproval) WebAccessStatus.Pending else WebAccessStatus.Approved,
                    firstSeenMs = System.currentTimeMillis(),
                )
            } else if (labelSpecificity(label) > labelSpecificity(existing.label)) {
                changed = true
                existing.copy(label = label)
            } else {
                existing
            }
        }!!
        if (changed) publishClients()
        return client
    }

    private fun labelSpecificity(label: String): Int {
        var score = 0
        if (!label.startsWith("Device")) score += 1
        if (!label.endsWith("Browser")) score += 2
        return score
    }

    private fun publishClients() {
        val sorted = clients.values.sortedByDescending { it.firstSeenMs }
        _state.update { it.copy(accessClients = sorted) }
    }

    private fun saveUploadedStream(rawName: String, contentLength: Long, ins: InputStream): File {
        val target = allocateUniqueTarget(downloadDirProvider(), rawName)
        val buf = ByteArray(256 * 1024)
        var remaining = contentLength
        FileOutputStream(target).use { fos ->
            while (remaining > 0L) {
                val n = ins.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                if (n <= 0) break
                fos.write(buf, 0, n)
                remaining -= n
            }
            fos.flush()
        }
        return target
    }

    private fun allocateUniqueTarget(dir: File, rawName: String): File = synchronized(saveLock) {
        dir.mkdirs()
        val safe = DesktopProtocol.sanitizeFileName(rawName)
        val dot = safe.lastIndexOf('.')
        val base = if (dot > 0) safe.substring(0, dot) else safe
        val ext = if (dot > 0) safe.substring(dot) else ""
        var candidate = File(dir, safe)
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($counter)$ext")
            counter++
        }
        candidate.createNewFile()
        candidate
    }

    private fun streamFileResponse(out: BufferedOutputStream, file: File) {
        val encoded = URLEncoder.encode(file.name, StandardCharsets.UTF_8.name()).replace("+", "%20")
        val safeAscii = file.name.replace("\"", "_")
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: application/octet-stream\r\n")
            append("Content-Length: ${file.length()}\r\n")
            append("Content-Disposition: attachment; filename=\"$safeAscii\"; filename*=UTF-8''$encoded\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(StandardCharsets.UTF_8))
        val buf = ByteArray(256 * 1024)
        FileInputStream(file).use { fis ->
            while (true) {
                val n = fis.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
            }
        }
        out.flush()
    }

    private fun writeTextResponse(
        out: BufferedOutputStream,
        code: Int,
        reason: String,
        contentType: String,
        body: String,
        extraCookies: List<String> = emptyList(),
    ) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            for (c in extraCookies) append("Set-Cookie: $c\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(StandardCharsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun readLineAscii(ins: InputStream): String? {
        val out = ByteArrayOutputStream(128)
        var prev = -1
        var any = false
        while (true) {
            val b = ins.read()
            if (b == -1) return if (any) out.toString(StandardCharsets.US_ASCII.name()) else null
            any = true
            if (b == '\n'.code) break
            if (b != '\r'.code) out.write(b)
            prev = b
            if (out.size() > 8192) break
        }
        if (prev == '\r'.code && out.size() > 0) {
            return out.toString(StandardCharsets.US_ASCII.name()).trimEnd('\r')
        }
        return out.toString(StandardCharsets.US_ASCII.name())
    }

    private fun readExactBytes(ins: InputStream, length: Int): ByteArray {
        val buf = ByteArray(length)
        var off = 0
        while (off < length) {
            val n = ins.read(buf, off, length - off)
            if (n <= 0) break
            off += n
        }
        return if (off == length) buf else buf.copyOf(off)
    }

    private fun parseCookies(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        val map = HashMap<String, String>()
        for (part in raw.split(';')) {
            val eq = part.indexOf('=')
            if (eq > 0) {
                map[part.substring(0, eq).trim()] = part.substring(eq + 1).trim()
            }
        }
        return map
    }

    private fun parseUserAgentLabel(ua: String?): String {
        val s = ua.orEmpty().lowercase(Locale.US)
        val os = when {
            "android" in s -> "Android"
            "iphone" in s || "ipad" in s || "ipod" in s -> "iOS"
            "windows" in s -> "Windows"
            "mac os" in s || "macintosh" in s -> "macOS"
            "cros" in s -> "ChromeOS"
            "linux" in s -> "Linux"
            else -> "Device"
        }
        val browser = when {
            "samsungbrowser" in s -> "Samsung Internet"
            "edg" in s -> "Edge"
            "opr" in s || "opera" in s -> "Opera"
            "firefox" in s || "fxios" in s -> "Firefox"
            "yabrowser" in s -> "Yandex"
            "vivaldi" in s -> "Vivaldi"
            "brave" in s -> "Brave"
            "chrome" in s || "crios" in s -> "Chrome"
            "safari" in s -> "Safari"
            else -> "Browser"
        }
        return "$os · $browser"
    }

    private fun escapeJson(text: String): String = buildString(text.length + 8) {
        for (c in text) {
            when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(c)
            }
        }
    }

    private fun randomToken(len: Int): String = buildString(len) {
        repeat(len) { append(TOKEN_ALPHABET[random.nextInt(TOKEN_ALPHABET.length)]) }
    }

    private fun randomPin(): String = String.format(Locale.US, "%06d", random.nextInt(1_000_000))

    private fun buildWebHtml(token: String, deviceName: String): String {
        val safeName = deviceName.replace("<", "&lt;").replace(">", "&gt;")
        return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>K-Share · $safeName</title>
<style>
:root{--bg:#0e0c13;--card:#1b1822;--hi:#272233;--pri:#d0bcff;--onpri:#381e72;--txt:#ece6f0;--mut:#a69eb5;--ok:#b7f5c0;--err:#f2b8b5}
*{box-sizing:border-box;font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif}
body{margin:0;background:var(--bg);color:var(--txt);padding:18px;display:flex;justify-content:center}
.wrap{width:100%;max-width:640px;display:flex;flex-direction:column;gap:14px}
.card{background:var(--card);border-radius:24px;padding:18px}
h1{margin:0;font-size:20px} .sub{color:var(--mut);font-size:13px;margin-top:4px}
.btn{background:var(--pri);color:var(--onpri);border:0;border-radius:999px;padding:10px 18px;font-weight:700;cursor:pointer;text-decoration:none;display:inline-flex;align-items:center;gap:6px}
.btn2{background:var(--hi);color:var(--txt);border:0;border-radius:999px;padding:10px 16px;font-weight:600;cursor:pointer}
.row{display:flex;align-items:center;justify-content:space-between;gap:10px;background:var(--hi);border-radius:16px;padding:12px 14px;margin-top:8px}
.name{font-weight:600;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.drop{border:2px dashed #5d4d82;border-radius:18px;padding:20px;text-align:center;cursor:pointer}
input[type=text],input[type=password],textarea{width:100%;background:var(--hi);color:var(--txt);border:1px solid #3c3450;border-radius:14px;padding:11px 14px;font-size:14px}
.bar{height:8px;background:var(--hi);border-radius:99px;overflow:hidden;margin-top:10px;display:none}
.fill{height:100%;width:0;background:var(--pri);transition:width .12s}
.hide{display:none}
</style>
</head>
<body>
<div class="wrap">
  <div class="card">
    <h1>K-Share · $safeName</h1>
    <div id="status" class="sub">Connecting…</div>
  </div>

  <div id="pinCard" class="card hide">
    <div style="font-weight:700;margin-bottom:8px">Enter 6-digit PIN</div>
    <div style="display:flex;gap:8px">
      <input id="pinInput" type="password" inputmode="numeric" maxlength="6" placeholder="000000"/>
      <button class="btn" onclick="submitPin()">Unlock</button>
    </div>
    <div id="pinErr" class="sub" style="color:var(--err)"></div>
  </div>

  <div id="waitCard" class="card hide">
    <div id="waitMsg" style="font-weight:600">Waiting for approval on $safeName…</div>
    <div class="sub">Approve this browser under Access Requests on desktop.</div>
  </div>

  <div id="filesCard" class="card hide">
    <div style="font-weight:700;margin-bottom:4px">Shared Files</div>
    <div id="filesList" class="sub">No files shared yet.</div>
  </div>

  <div id="uploadCard" class="card hide">
    <div style="font-weight:700;margin-bottom:10px">Send to $safeName</div>
    <div class="drop" onclick="document.getElementById('picker').click()">
      Tap or drop files here to upload
      <input id="picker" type="file" multiple class="hide" onchange="uploadFiles(this.files)"/>
    </div>
    <div id="progBar" class="bar"><div id="progFill" class="fill"></div></div>
    <div id="upMsg" class="sub"></div>
    <div style="display:flex;gap:8px;margin-top:12px">
      <input id="noteInput" type="text" placeholder="Send a quick link or text note…"/>
      <button class="btn2" onclick="sendNote()">Send</button>
    </div>
  </div>
</div>
<script>
const base='/$token';
function fmt(b){if(b>=1e9)return(b/1e9).toFixed(2)+' GB';if(b>=1e6)return(b/1e6).toFixed(1)+' MB';if(b>=1e3)return Math.round(b/1e3)+' KB';return b+' B';}
async function poll(){
  try{
    const r=await fetch(base+'/api/status',{cache:'no-store'});
    if(!r.ok)throw 0;
    const d=await r.json();
    const wait=document.getElementById('waitCard'),pin=document.getElementById('pinCard'),fc=document.getElementById('filesCard'),uc=document.getElementById('uploadCard'),st=document.getElementById('status');
    if(d.access==='denied'){st.textContent='Access denied';wait.classList.remove('hide');document.getElementById('waitMsg').textContent='Request was declined by host.';pin.classList.add('hide');fc.classList.add('hide');uc.classList.add('hide');return;}
    if(d.access==='pending'){st.textContent='Waiting for host approval…';wait.classList.remove('hide');pin.classList.add('hide');fc.classList.add('hide');uc.classList.add('hide');return;}
    wait.classList.add('hide');
    if(d.needsPin){st.textContent='PIN required';pin.classList.remove('hide');fc.classList.add('hide');uc.classList.add('hide');return;}
    pin.classList.add('hide');st.textContent='Connected · Local LAN';fc.classList.remove('hide');
    if(d.allowUploads)uc.classList.remove('hide');else uc.classList.add('hide');
    const fl=document.getElementById('filesList');
    if(!d.files.length){fl.innerHTML='<div class="sub">No files shared yet.</div>';}
    else{fl.innerHTML=d.files.map(f=>'<div class="row"><div style="min-width:0"><div class="name">'+f.name.replace(/</g,'&lt;')+'</div><div class="sub">'+fmt(f.size)+'</div></div><a class="btn" href="'+base+'/download/'+f.index+'">Download</a></div>').join('');}
  }catch(e){document.getElementById('status').textContent='Server stopped or unreachable';}
}
async function submitPin(){
  const v=document.getElementById('pinInput').value.trim();
  const r=await fetch(base+'/api/pin',{method:'POST',body:v});
  if(r.ok){document.getElementById('pinErr').textContent='';poll();}
  else document.getElementById('pinErr').textContent='Wrong PIN';
}
async function uploadFiles(files){
  const bar=document.getElementById('progBar'),fill=document.getElementById('progFill'),msg=document.getElementById('upMsg');
  bar.style.display='block';
  for(const f of files){
    msg.textContent='Uploading '+f.name+'…';
    await new Promise((res,rej)=>{
      const x=new XMLHttpRequest();
      x.open('POST',base+'/upload');
      x.setRequestHeader('X-File-Name',encodeURIComponent(f.name));
      x.upload.onprogress=e=>{if(e.lengthComputable)fill.style.width=Math.round(e.loaded/e.total*100)+'%';};
      x.onload=()=>x.status===200?res():rej();
      x.onerror=rej;
      x.send(f);
    });
  }
  fill.style.width='100%';msg.textContent='Upload complete!';setTimeout(()=>{bar.style.display='none';fill.style.width='0%';},1500);
}
async function sendNote(){
  const inp=document.getElementById('noteInput');const t=inp.value.trim();if(!t)return;
  const r=await fetch(base+'/note',{method:'POST',body:t});
  if(r.ok){inp.value='';document.getElementById('upMsg').textContent='Note sent!';}
}
poll();setInterval(poll,2000);
</script>
</body>
</html>
        """.trimIndent()
    }

    private companion object {
        const val SESSION_TTL_SEC = 10 * 60
        const val TOKEN_ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789"
    }
}
