package com.kshare.phone

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Locale
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import org.json.JSONObject

internal fun qrTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

internal data class ParsedSessionUrl(
    val host: String,
    val port: Int,
    val tokenPrefix: String,
    val isHttps: Boolean,
    val certFingerprintHex: String?,
)

internal data class RawHttpResponse(
    val statusCode: Int,
    val contentLength: Long,
    val body: String,
)

internal data class RemoteFileItem(
    val index: Int,
    val name: String,
    val sizeText: String,
    val rawSize: Long,
    val media: String,
    val preview: String?,
)

internal sealed interface SessionFetchResult {
    data class Ready(val allowUpload: Boolean, val files: List<RemoteFileItem>) : SessionFetchResult
    data object PinRequired : SessionFetchResult
    data class ApprovalRequired(val status: String) : SessionFetchResult
    data class Error(val message: String) : SessionFetchResult
}

internal fun extractKShareSessionUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.startsWith("kshare://join", ignoreCase = true)) {
        val inner = runCatching { Uri.parse(trimmed).getQueryParameter("url") }.getOrNull()?.trim()
        if (!inner.isNullOrEmpty()) return extractKShareSessionUrl(inner)
        return null
    }
    return parseSessionUrl(trimmed)?.let { trimmed }
}

internal fun parseSessionUrl(raw: String): ParsedSessionUrl? {
    val trimmed = raw.trim()
    val frag = trimmed.substringAfter('#', "")
    val withoutFrag = trimmed.substringBefore('#').substringBefore('?').trimEnd('/')
    val url = runCatching { URL(withoutFrag) }.getOrNull() ?: return null
    val proto = url.protocol.lowercase(Locale.US)
    if (proto != "http" && proto != "https") return null
    val host = url.host ?: return null
    val addr = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return null
    if (addr !is Inet4Address || !addr.isSiteLocalAddress) return null
    val token = url.path?.trim('/').orEmpty()
    if (token.isEmpty() || '/' in token) return null
    val port = if (url.port > 0) url.port else if (proto == "https") 443 else 80

    var fpHex: String? = null
    if (frag.isNotEmpty()) {
        for (part in frag.split('&')) {
            if (part.startsWith("fp=")) {
                val candidate = part.removePrefix("fp=").replace(":", "").lowercase(Locale.US)
                if (candidate.length == 64 && candidate.all { it in '0'..'9' || it in 'a'..'f' }) {
                    fpHex = candidate
                }
            }
        }
    }
    return ParsedSessionUrl(
        host = host,
        port = port,
        tokenPrefix = "/$token",
        isHttps = proto == "https",
        certFingerprintHex = fpHex,
    )
}

internal class QrSessionClient(
    private val ctx: Context,
    private val session: ParsedSessionUrl,
    private val clientName: String,
) {
    private val cookies = LinkedHashMap<String, String>()

    private val asciiClientHeader: String = "K-Share - $clientName"
        .map { ch -> if (ch.code in 0x20..0x7E) ch else ' ' }
        .joinToString("")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifEmpty { "K-Share App" }
        .take(40)

    private val pinnedSslContext: SSLContext? by lazy {
        val fp = session.certFingerprintHex ?: return@lazy null
        val expectedBytes = hexToBytes(fp) ?: return@lazy null
        val tm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull() ?: throw CertificateException("Empty certificate chain")
                val actual = MessageDigest.getInstance("SHA-256").digest(leaf.encoded)
                if (!MessageDigest.isEqual(actual, expectedBytes)) {
                    throw CertificateException("Certificate fingerprint mismatch")
                }
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(tm), SecureRandom())
        }
    }

    private fun openSocket(readTimeoutMs: Int = 8_000): Socket {
        val raw = Socket()
        raw.tcpNoDelay = true
        raw.connect(InetSocketAddress(session.host, session.port), 4_000)
        raw.soTimeout = readTimeoutMs
        if (!session.isHttps) return raw

        val sslCtx = pinnedSslContext ?: run {
            runCatching { raw.close() }
            throw IOException(
                qrTr(
                    "HTTPS oturumu için sertifika parmak izi eksik. QR kodu yeniden okut.",
                    "Missing certificate fingerprint for HTTPS session. Rescan the QR code.",
                ),
            )
        }
        val ssl = sslCtx.socketFactory.createSocket(raw, session.host, session.port, true) as SSLSocket
        ssl.soTimeout = readTimeoutMs
        ssl.startHandshake()
        return ssl
    }

    private fun buildCookieHeader(): String? = synchronized(cookies) {
        if (cookies.isEmpty()) null
        else cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun recordSetCookie(headerValue: String) {
        val kv = headerValue.substringBefore(';').trim()
        val eq = kv.indexOf('=')
        if (eq > 0) {
            synchronized(cookies) {
                cookies[kv.substring(0, eq).trim()] = kv.substring(eq + 1).trim()
            }
        }
    }

    private fun readAsciiLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) return if (out.size() == 0) null else out.toString("UTF-8")
            if (b == '\n'.code) {
                val bytes = out.toByteArray()
                val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, StandardCharsets.UTF_8)
            }
            out.write(b)
            prev = b
        }
    }

    private fun readResponseHead(input: InputStream): Pair<Int, Long> {
        val statusLine = readAsciiLine(input) ?: throw IOException("Empty HTTP response")
        val statusCode = statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: throw IOException("Invalid HTTP status")
        var contentLength = -1L
        while (true) {
            val line = readAsciiLine(input) ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                val k = line.substring(0, colon).trim().lowercase(Locale.US)
                val v = line.substring(colon + 1).trim()
                if (k == "set-cookie") recordSetCookie(v)
                else if (k == "content-length") contentLength = v.toLongOrNull() ?: -1L
            }
        }
        return statusCode to contentLength
    }

    private fun readBodyBytes(input: InputStream, contentLength: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8_192)
        if (contentLength >= 0L) {
            var remaining = contentLength
            while (remaining > 0L) {
                val n = input.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                if (n <= 0) break
                out.write(buf, 0, n)
                remaining -= n
            }
        } else {
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
            }
        }
        return out.toByteArray()
    }

    private fun executeRequest(
        method: String,
        subPath: String,
        bodyBytes: ByteArray? = null,
        extraHeaders: Map<String, String> = emptyMap(),
        readTimeoutMs: Int = 8_000,
    ): RawHttpResponse {
        return openSocket(readTimeoutMs).use { sock ->
            val out = sock.getOutputStream()
            val sb = StringBuilder()
                .append(method).append(' ').append(session.tokenPrefix).append(subPath).append(" HTTP/1.1\r\n")
                .append("Host: ").append(session.host).append(':').append(session.port).append("\r\n")
                .append("X-KShare-Client: ").append(asciiClientHeader).append("\r\n")
                .append("Connection: close\r\n")
            buildCookieHeader()?.let { sb.append("Cookie: ").append(it).append("\r\n") }
            for ((k, v) in extraHeaders) {
                sb.append(k).append(": ").append(v).append("\r\n")
            }
            if (bodyBytes != null || method == "POST") {
                sb.append("Content-Length: ").append(bodyBytes?.size ?: 0).append("\r\n")
            }
            sb.append("\r\n")
            out.write(sb.toString().toByteArray(StandardCharsets.UTF_8))
            if (bodyBytes != null && bodyBytes.isNotEmpty()) {
                out.write(bodyBytes)
            }
            out.flush()

            val ins = BufferedInputStream(sock.getInputStream(), 16_384)
            val (code, len) = readResponseHead(ins)
            val body = String(readBodyBytes(ins, len), StandardCharsets.UTF_8)
            RawHttpResponse(code, len, body)
        }
    }

    fun fetchFiles(): SessionFetchResult {
        return try {
            val resp = executeRequest("GET", "/api/files")
            when (resp.statusCode) {
                200 -> {
                    val root = JSONObject(resp.body)
                    val allowUp = root.optBoolean("allowUpload", false)
                    val arr = root.optJSONArray("files")
                    val items = ArrayList<RemoteFileItem>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            items += RemoteFileItem(
                                index = o.optInt("index", i),
                                name = o.optString("name", "file_$i"),
                                sizeText = o.optString("size", ""),
                                rawSize = o.optLong("rawSize", -1L),
                                media = o.optString("media", "other"),
                                preview = o.optString("preview", "").ifEmpty { null },
                            )
                        }
                    }
                    SessionFetchResult.Ready(allowUp, items)
                }
                401 -> SessionFetchResult.PinRequired
                403 -> {
                    val json = runCatching { JSONObject(resp.body) }.getOrNull()
                    if (json?.optBoolean("approvalRequired", false) == true) {
                        SessionFetchResult.ApprovalRequired(json.optString("status", "none"))
                    } else {
                        SessionFetchResult.Error(qrTr("Erişim reddedildi veya oturum süresi doldu.", "Access denied or session expired."))
                    }
                }
                else -> SessionFetchResult.Error("HTTP ${resp.statusCode}")
            }
        } catch (_: SocketTimeoutException) {
            SessionFetchResult.Error(
                qrTr(
                    "Cihaza ulaşılamadı (${session.host}:${session.port}). İki cihazın aynı Wi-Fi'da ve karşı QR ekranının açık olduğundan emin ol.",
                    "Could not reach device (${session.host}:${session.port}). Ensure both devices are on the same Wi-Fi and the QR screen is open.",
                ),
            )
        } catch (e: Exception) {
            SessionFetchResult.Error(e.message ?: qrTr("Bağlantı kurulamadı.", "Connection failed."))
        }
    }

    fun submitPin(pin: String): Pair<Boolean, Boolean> {
        return try {
            val resp = executeRequest("POST", "/api/auth", pin.toByteArray(StandardCharsets.UTF_8))
            (resp.statusCode == 200) to (resp.statusCode == 429)
        } catch (_: Exception) {
            false to false
        }
    }

    fun requestAccess(): String {
        return try {
            val resp = executeRequest("POST", "/api/request-access", ByteArray(0))
            if (resp.statusCode == 429) return "rate_limited"
            if (resp.statusCode == 401) return "pin_required"
            runCatching { JSONObject(resp.body).optString("status", "pending") }.getOrDefault("pending")
        } catch (_: Exception) {
            "error"
        }
    }

    fun pollApprovalStatus(): String {
        return try {
            val resp = executeRequest("GET", "/api/approval-status")
            if (resp.statusCode == 401) return "pin_required"
            runCatching { JSONObject(resp.body).optString("status", "pending") }.getOrDefault("pending")
        } catch (_: Exception) {
            "error"
        }
    }

    fun downloadFile(item: RemoteFileItem, onProgress: (Float) -> Unit): Uri? {
        val encodedName = URLEncoder.encode(item.name, "UTF-8").replace("+", "%20")
        val resolver = ctx.contentResolver
        var savedUri: Uri? = null
        return try {
            openSocket(readTimeoutMs = 60_000).use { sock ->
                val out = sock.getOutputStream()
                val sb = StringBuilder()
                    .append("GET ").append(session.tokenPrefix).append("/file/").append(item.index).append('/').append(encodedName).append(" HTTP/1.1\r\n")
                    .append("Host: ").append(session.host).append(':').append(session.port).append("\r\n")
                    .append("X-KShare-Client: ").append(asciiClientHeader).append("\r\n")
                    .append("Connection: close\r\n")
                buildCookieHeader()?.let { sb.append("Cookie: ").append(it).append("\r\n") }
                sb.append("\r\n")
                out.write(sb.toString().toByteArray(StandardCharsets.UTF_8))
                out.flush()

                val ins = BufferedInputStream(sock.getInputStream(), 65_536)
                val (code, len) = readResponseHead(ins)
                if (code != 200) return null
                val total = len.takeIf { it > 0L } ?: item.rawSize
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, item.name)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/K-Share")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                savedUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
                var downloaded = 0L
                resolver.openOutputStream(savedUri)?.use { fileOut ->
                    val buf = ByteArray(65_536)
                    var remaining = len
                    while (remaining < 0L || remaining > 0L) {
                        val toRead = if (remaining < 0L) buf.size else minOf(buf.size.toLong(), remaining).toInt()
                        val n = ins.read(buf, 0, toRead)
                        if (n <= 0) break
                        fileOut.write(buf, 0, n)
                        downloaded += n
                        if (remaining > 0L) remaining -= n
                        if (total > 0L) {
                            onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    fileOut.flush()
                } ?: throw IOException("Output stream unavailable")

                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(savedUri, done, null, null)
                onProgress(1f)
                savedUri
            }
        } catch (_: Exception) {
            savedUri?.let { runCatching { resolver.delete(it, null, null) } }
            null
        }
    }

    fun uploadFile(uri: Uri, onProgress: (Float) -> Unit): Boolean {
        val (name, size) = queryNameAndSize(ctx, uri)
        if (size < 0L) return false
        val encoded = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
        return try {
            openSocket(readTimeoutMs = 60_000).use { sock ->
                val out = sock.getOutputStream()
                val sb = StringBuilder()
                    .append("POST ").append(session.tokenPrefix).append("/upload?name=").append(encoded).append(" HTTP/1.1\r\n")
                    .append("Host: ").append(session.host).append(':').append(session.port).append("\r\n")
                    .append("X-KShare-Client: ").append(asciiClientHeader).append("\r\n")
                    .append("X-File-Name: ").append(encoded).append("\r\n")
                    .append("Content-Length: ").append(size).append("\r\n")
                    .append("Connection: close\r\n")
                buildCookieHeader()?.let { sb.append("Cookie: ").append(it).append("\r\n") }
                sb.append("\r\n")
                out.write(sb.toString().toByteArray(StandardCharsets.UTF_8))

                val fileIn = ctx.contentResolver.openInputStream(uri) ?: return false
                fileIn.use { input ->
                    val buf = ByteArray(65_536)
                    var sent = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        sent += n
                        if (size > 0L) {
                            onProgress((sent.toFloat() / size.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
                out.flush()

                val ins = BufferedInputStream(sock.getInputStream(), 8_192)
                val (code, _) = readResponseHead(ins)
                code in 200..299
            }
        } catch (_: Exception) {
            false
        }
    }

    fun sendText(text: String): Boolean {
        return try {
            val resp = executeRequest("POST", "/text", text.toByteArray(StandardCharsets.UTF_8))
            resp.statusCode in 200..299
        } catch (_: Exception) {
            false
        }
    }
}

private fun queryNameAndSize(ctx: Context, uri: Uri): Pair<String, Long> {
    var name: String? = null
    var size = -1L
    runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0) name = c.getString(ni)
                    if (si >= 0) size = c.getLong(si)
                }
            }
    }
    if (size < 0L) {
        size = runCatching {
            ctx.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }
        }.getOrNull() ?: -1L
    }
    val finalName = name?.ifBlank { null }
        ?: uri.lastPathSegment?.substringAfterLast('/')
        ?: "file_${System.currentTimeMillis()}"
    return finalName to size
}

private fun hexToBytes(hex: String): ByteArray? {
    if (hex.length % 2 != 0) return null
    return runCatching {
        ByteArray(hex.length / 2) { i ->
            hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }.getOrNull()
}
