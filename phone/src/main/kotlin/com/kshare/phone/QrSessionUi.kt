@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AssistChip
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.kshare.core.FileActions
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
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

private fun qrTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

private val QrUrlPattern = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)

// ---------- QR Tarayıcı (CameraX + ZXing) ----------

@Composable
fun QrScannerOverlay(
    onScanned: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme

    BackHandler(onBack = onDismiss)

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> hasCameraPerm = granted }

    LaunchedEffect(Unit) {
        if (!hasCameraPerm) permLauncher.launch(Manifest.permission.CAMERA)
    }

    val handled = remember { AtomicBoolean(false) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val cameraProviderRef = remember { mutableStateOf<ProcessCameraProvider?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { cameraProviderRef.value?.unbindAll() }
            analysisExecutor.shutdown()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (hasCameraPerm) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewCtx ->
                    val previewView = PreviewView(viewCtx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                    val future = ProcessCameraProvider.getInstance(viewCtx)
                    future.addListener(
                        {
                            val provider = runCatching { future.get() }.getOrNull() ?: return@addListener
                            cameraProviderRef.value = provider
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val reader = MultiFormatReader().apply {
                                setHints(
                                    mapOf(
                                        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                                        DecodeHintType.TRY_HARDER to true,
                                    ),
                                )
                            }
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                            analysis.setAnalyzer(analysisExecutor) { image ->
                                try {
                                    if (handled.get()) return@setAnalyzer
                                    val plane = image.planes[0]
                                    val w = image.width
                                    val h = image.height
                                    val rowStride = plane.rowStride
                                    val buf = plane.buffer
                                    val data = ByteArray(w * h)
                                    if (rowStride == w) {
                                        buf.get(data, 0, w * h)
                                    } else {
                                        val row = ByteArray(rowStride)
                                        for (y in 0 until h) {
                                            val toRead = minOf(rowStride, buf.remaining())
                                            if (toRead <= 0) break
                                            buf.get(row, 0, toRead)
                                            System.arraycopy(row, 0, data, y * w, minOf(w, toRead))
                                        }
                                    }
                                    val src = PlanarYUVLuminanceSource(data, w, h, 0, 0, w, h, false)
                                    val result = runCatching {
                                        reader.decodeWithState(BinaryBitmap(HybridBinarizer(src)))
                                    }.getOrNull()
                                    val text = result?.text?.trim()
                                    if (!text.isNullOrEmpty()) {
                                        val resolved = extractKShareSessionUrl(text)
                                        if (resolved != null && handled.compareAndSet(false, true)) {
                                            previewView.post {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onScanned(resolved)
                                            }
                                        }
                                    }
                                } finally {
                                    image.close()
                                }
                            }
                            runCatching {
                                provider.unbindAll()
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis,
                                )
                            }
                        },
                        ContextCompat.getMainExecutor(viewCtx),
                    )
                    previewView
                },
            )

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(250.dp)
                    .border(2.5.dp, scheme.primary, RoundedCornerShape(28.dp)),
            )

            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 44.dp),
            ) {
                Text(
                    text = qrTr("K-Share QR kodunu çerçeveye hizala", "Align the K-Share QR code in the frame"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = qrTr("QR kod taramak için kamera izni gerekli", "Camera permission is required to scan QR codes"),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) {
                    Text(qrTr("İzin Ver", "Grant Permission"))
                }
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.6f)) {
                Text(
                    text = qrTr("QR Tara", "Scan QR"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            FilledTonalIconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, contentDescription = qrTr("Kapat", "Close"))
            }
        }
    }
}

// ---------- Yerel Oturum İstemcisi (Doğrudan TCP / TLS Soket) ----------

private data class ParsedSessionUrl(
    val host: String,
    val port: Int,
    val tokenPrefix: String,
    val isHttps: Boolean,
    val certFingerprintHex: String?,
)

private data class RawHttpResponse(
    val statusCode: Int,
    val contentLength: Long,
    val body: String,
)

private data class RemoteFileItem(
    val index: Int,
    val name: String,
    val sizeText: String,
    val rawSize: Long,
    val media: String,
    val preview: String?,
)

private sealed interface SessionFetchResult {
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

private fun parseSessionUrl(raw: String): ParsedSessionUrl? {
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

private class QrSessionClient(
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

// ---------- Uygulama İçi QR Oturum Ekranı ----------

private enum class JoinPhase { Loading, Pin, Waiting, Denied, Ready, Error }

@Composable
fun QrJoinSheet(
    sessionUrl: String,
    deviceName: String,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val parsed = remember(sessionUrl) { parseSessionUrl(sessionUrl) }
    val client = remember(parsed, deviceName) {
        parsed?.let { QrSessionClient(ctx.applicationContext, it, deviceName) }
    }

    var phase by remember(sessionUrl) {
        mutableStateOf(if (parsed == null) JoinPhase.Error else JoinPhase.Loading)
    }
    var errorMsg by remember(sessionUrl) {
        mutableStateOf(
            if (parsed == null) qrTr("Geçersiz veya yerel ağ dışı QR adresi.", "Invalid or non-local QR address.") else null,
        )
    }
    var files by remember(sessionUrl) { mutableStateOf<List<RemoteFileItem>>(emptyList()) }
    var allowUpload by remember(sessionUrl) { mutableStateOf(false) }
    var pinInput by remember(sessionUrl) { mutableStateOf("") }
    var pinError by remember(sessionUrl) { mutableStateOf<String?>(null) }
    var textInput by remember(sessionUrl) { mutableStateOf("") }
    var uploadStatus by remember(sessionUrl) { mutableStateOf<String?>(null) }
    var uploadProgress by remember(sessionUrl) { mutableFloatStateOf(-1f) }

    val downloadProgress = remember(sessionUrl) { mutableStateMapOf<Int, Float>() }
    val downloadedUris = remember(sessionUrl) { mutableStateMapOf<Int, Uri>() }

    suspend fun refreshSession() {
        val c = client ?: return
        phase = JoinPhase.Loading
        val res = withTimeoutOrNull(7_000L) {
            withContext(Dispatchers.IO) { c.fetchFiles() }
        } ?: SessionFetchResult.Error(
            qrTr(
                "Bağlantı zaman aşımına uğradı (${parsed?.host}:${parsed?.port}).",
                "Connection timed out (${parsed?.host}:${parsed?.port}).",
            ),
        )
        when (res) {
            is SessionFetchResult.Ready -> {
                allowUpload = res.allowUpload
                files = res.files
                phase = JoinPhase.Ready
            }
            SessionFetchResult.PinRequired -> {
                phase = JoinPhase.Pin
            }
            is SessionFetchResult.ApprovalRequired -> {
                if (res.status == "denied") {
                    phase = JoinPhase.Denied
                } else {
                    phase = JoinPhase.Waiting
                    val reqStatus = withTimeoutOrNull(7_000L) {
                        withContext(Dispatchers.IO) { c.requestAccess() }
                    } ?: "error"
                    when (reqStatus) {
                        "approved" -> refreshSession()
                        "denied" -> phase = JoinPhase.Denied
                        "pin_required" -> phase = JoinPhase.Pin
                        "rate_limited" -> {
                            errorMsg = qrTr("Çok fazla istek gönderildi. Biraz bekle.", "Too many requests. Please wait.")
                            phase = JoinPhase.Error
                        }
                        "error" -> {
                            errorMsg = qrTr("Oturuma bağlanılamadı.", "Could not connect to session.")
                            phase = JoinPhase.Error
                        }
                        else -> phase = JoinPhase.Waiting
                    }
                }
            }
            is SessionFetchResult.Error -> {
                errorMsg = res.message
                phase = JoinPhase.Error
            }
        }
    }

    LaunchedEffect(sessionUrl) {
        if (client != null) refreshSession()
    }

    LaunchedEffect(phase, sessionUrl) {
        val c = client ?: return@LaunchedEffect
        if (phase != JoinPhase.Waiting) return@LaunchedEffect
        while (phase == JoinPhase.Waiting) {
            delay(1_500)
            val st = withContext(Dispatchers.IO) { c.pollApprovalStatus() }
            when (st) {
                "approved" -> {
                    // refreshSession() phase'i Loading yapar; bu efekt phase'e bağlı olduğu için
                    // doğrudan çağrılırsa kendi coroutine'i iptal olur ve ekran "bağlanılıyor"da kalır.
                    scope.launch { refreshSession() }
                    break
                }
                "denied" -> {
                    phase = JoinPhase.Denied
                    break
                }
                "pin_required" -> {
                    phase = JoinPhase.Pin
                    break
                }
            }
        }
    }

    val uploadPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        val c = client ?: return@rememberLauncherForActivityResult
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            var allOk = true
            uris.forEachIndexed { idx, uri ->
                uploadStatus = qrTr("Gönderiliyor (${idx + 1}/${uris.size})…", "Sending (${idx + 1}/${uris.size})…")
                uploadProgress = 0f
                val ok = withContext(Dispatchers.IO) {
                    c.uploadFile(uri) { p -> uploadProgress = p }
                }
                if (!ok) allOk = false
            }
            uploadProgress = -1f
            uploadStatus = if (allOk) {
                qrTr("Karşı cihaza gönderildi ✓", "Sent to device ✓")
            } else {
                qrTr("Bazı dosyalar gönderilemedi.", "Some files failed to send.")
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (parsed?.isHttps == true) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = qrTr("K-Share QR Oturumu", "K-Share QR Session"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
            }
            if (parsed != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${parsed.host}:${parsed.port}" + if (parsed.isHttps) " · TLS" else "",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = scheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(16.dp))

            when (phase) {
                JoinPhase.Loading -> {
                    LoadingIndicator(Modifier.size(56.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = qrTr("Oturuma bağlanılıyor…", "Connecting to session…"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }

                JoinPhase.Pin -> {
                    Text(
                        text = qrTr("Karşı cihazdaki 4 haneli PIN kodunu gir", "Enter the 4-digit PIN shown on the other device"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { s -> pinInput = s.filter { it.isDigit() }.take(4) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (pinInput.length == 4 && client != null) {
                                    scope.launch {
                                        val (ok, locked) = withContext(Dispatchers.IO) { client.submitPin(pinInput) }
                                        if (ok) {
                                            pinError = null
                                            refreshSession()
                                        } else {
                                            pinError = if (locked) {
                                                qrTr("Çok fazla hatalı deneme. 30 saniye bekle.", "Too many attempts. Wait 30 seconds.")
                                            } else {
                                                qrTr("PIN hatalı, tekrar dene.", "Incorrect PIN, try again.")
                                            }
                                        }
                                    }
                                }
                            },
                        ),
                        placeholder = { Text("••••") },
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (pinError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(pinError.orEmpty(), color = scheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        enabled = pinInput.length == 4,
                        onClick = {
                            val c = client ?: return@Button
                            scope.launch {
                                val (ok, locked) = withContext(Dispatchers.IO) { c.submitPin(pinInput) }
                                if (ok) {
                                    pinError = null
                                    refreshSession()
                                } else {
                                    pinError = if (locked) {
                                        qrTr("Çok fazla hatalı deneme. 30 saniye bekle.", "Too many attempts. Wait 30 seconds.")
                                    } else {
                                        qrTr("PIN hatalı, tekrar dene.", "Incorrect PIN, try again.")
                                    }
                                }
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) {
                        Text(qrTr("Doğrula", "Unlock"), fontWeight = FontWeight.SemiBold)
                    }
                }

                JoinPhase.Waiting -> {
                    LoadingIndicator(Modifier.size(56.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = qrTr("Onay Bekleniyor", "Waiting for Approval"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = qrTr(
                            "Karşı cihazdaki erişim isteğini kabul ettiğinde dosyalar burada açılacak.",
                            "Files will appear here once the other device accepts your request.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                JoinPhase.Denied -> {
                    Text(
                        text = qrTr("Erişim Reddedildi", "Access Denied"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.error,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = qrTr("Karşı cihaz erişim isteğini reddetti.", "The other device declined your access request."),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(14.dp))
                    FilledTonalButton(
                        onClick = { scope.launch { refreshSession() } },
                        shape = CircleShape,
                    ) {
                        Text(qrTr("Tekrar İstek Gönder", "Request Again"))
                    }
                }

                JoinPhase.Error -> {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = scheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = errorMsg ?: qrTr("Bağlantı hatası.", "Connection error."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onErrorContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    if (client != null) {
                        Spacer(Modifier.height(12.dp))
                        FilledTonalButton(
                            onClick = { scope.launch { refreshSession() } },
                            shape = CircleShape,
                        ) {
                            Text(qrTr("Tekrar Dene", "Retry"))
                        }
                    }
                }

                JoinPhase.Ready -> {
                    if (files.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = qrTr(
                                    "Paylaşılan dosya yok. Aşağıdan karşı cihaza dosya veya metin gönderebilirsin.",
                                    "No shared files. You can send files or text to the device below.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(files, key = { it.index }) { f ->
                                val prog = downloadProgress[f.index]
                                val saved = downloadedUris[f.index]
                                val detectedUrl = remember(f.preview) { f.preview?.let { QrUrlPattern.find(it)?.value } }
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = scheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable(enabled = saved != null) {
                                            if (saved != null) {
                                                FileActions.openUri(ctx, saved, f.name)?.let {
                                                    Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        },
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    text = f.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = if (saved != null) {
                                                        "${f.sizeText} · ${qrTr("İndirildi (açmak için dokun)", "Saved (tap to open)")}"
                                                    } else {
                                                        f.sizeText
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                            }
                                            Spacer(Modifier.width(10.dp))
                                            if (saved != null) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(CircleShape)
                                                        .background(scheme.primaryContainer),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = null,
                                                        tint = scheme.onPrimaryContainer,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            } else {
                                                FilledTonalButton(
                                                    enabled = prog == null,
                                                    onClick = {
                                                        val c = client ?: return@FilledTonalButton
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        downloadProgress[f.index] = 0f
                                                        scope.launch {
                                                            val uri = withContext(Dispatchers.IO) {
                                                                c.downloadFile(f) { p -> downloadProgress[f.index] = p }
                                                            }
                                                            downloadProgress.remove(f.index)
                                                            if (uri != null) {
                                                                downloadedUris[f.index] = uri
                                                            } else {
                                                                Toast.makeText(
                                                                    ctx,
                                                                    qrTr("İndirme başarısız", "Download failed"),
                                                                    Toast.LENGTH_SHORT,
                                                                ).show()
                                                            }
                                                        }
                                                    },
                                                    shape = CircleShape,
                                                ) {
                                                    Text(
                                                        if (prog != null) "%${(prog * 100).toInt()}" else qrTr("İndir", "Save"),
                                                        fontSize = 13.sp,
                                                    )
                                                }
                                            }
                                        }

                                        if (prog != null) {
                                            LinearWavyProgressIndicator(
                                                progress = { prog },
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }

                                        if (f.preview != null) {
                                            Text(
                                                text = f.preview,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = scheme.onSurface,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                AssistChip(
                                                    onClick = {
                                                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                        cm?.setPrimaryClip(ClipData.newPlainText("K-Share", f.preview))
                                                        Toast.makeText(ctx, qrTr("Panoya kopyalandı", "Copied"), Toast.LENGTH_SHORT).show()
                                                    },
                                                    label = { Text(qrTr("Kopyala", "Copy")) },
                                                )
                                                if (detectedUrl != null) {
                                                    AssistChip(
                                                        onClick = {
                                                            runCatching {
                                                                ctx.startActivity(
                                                                    Intent(Intent.ACTION_VIEW, Uri.parse(detectedUrl))
                                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                                                )
                                                            }
                                                        },
                                                        label = { Text(qrTr("Linki Aç", "Open Link")) },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (allowUpload) {
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { uploadPicker.launch(arrayOf("*/*")) },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(qrTr("Karşı Cihaza Dosya Gönder", "Send Files to Device"), fontWeight = FontWeight.SemiBold)
                        }
                        AnimatedVisibility(visible = uploadProgress >= 0f) {
                            LinearWavyProgressIndicator(
                                progress = { uploadProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = textInput,
                                onValueChange = { textInput = it },
                                placeholder = { Text(qrTr("Metin veya link gönder…", "Send text or link…")) },
                                singleLine = true,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.weight(1f),
                            )
                            FilledTonalButton(
                                enabled = textInput.trim().isNotEmpty(),
                                onClick = {
                                    val c = client ?: return@FilledTonalButton
                                    val txt = textInput.trim()
                                    scope.launch {
                                        val ok = withContext(Dispatchers.IO) { c.sendText(txt) }
                                        if (ok) {
                                            textInput = ""
                                            uploadStatus = qrTr("Metin gönderildi ✓", "Text sent ✓")
                                        } else {
                                            uploadStatus = qrTr("Metin gönderilemedi.", "Failed to send text.")
                                        }
                                    }
                                },
                                shape = CircleShape,
                            ) {
                                Text(qrTr("Gönder", "Send"))
                            }
                        }
                        if (uploadStatus != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = uploadStatus.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.primary,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            FilledTonalButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text(qrTr("Kapat", "Close"), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
internal fun QrScanGlyph(size: androidx.compose.ui.unit.Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.105f
        val c = w * 0.24f
        val p = w * 0.14f
        drawLine(color, Offset(p, p + c), Offset(p, p), sw, StrokeCap.Round)
        drawLine(color, Offset(p, p), Offset(p + c, p), sw, StrokeCap.Round)

        drawLine(color, Offset(w - p - c, p), Offset(w - p, p), sw, StrokeCap.Round)
        drawLine(color, Offset(w - p, p), Offset(w - p, p + c), sw, StrokeCap.Round)

        drawLine(color, Offset(p, h - p - c), Offset(p, h - p), sw, StrokeCap.Round)
        drawLine(color, Offset(p, h - p), Offset(p + c, h - p), sw, StrokeCap.Round)

        drawLine(color, Offset(w - p - c, h - p), Offset(w - p, h - p), sw, StrokeCap.Round)
        drawLine(color, Offset(w - p, h - p), Offset(w - p, h - p - c), sw, StrokeCap.Round)

        drawLine(color, Offset(w * 0.22f, h * 0.50f), Offset(w * 0.78f, h * 0.50f), sw, StrokeCap.Round)
    }
}
