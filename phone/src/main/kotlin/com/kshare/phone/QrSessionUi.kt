@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AssistChip
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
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
import com.kshare.core.FileActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val QrUrlPattern = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)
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
                        text = qrTr("Karşı cihazdaki 6 haneli PIN kodunu gir", "Enter the 6-digit PIN shown on the other device"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { s -> pinInput = s.filter { it.isDigit() }.take(6) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (pinInput.length == 6 && client != null) {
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
                        placeholder = { Text("••••••") },
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (pinError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(pinError.orEmpty(), color = scheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        enabled = pinInput.length == 6,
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
