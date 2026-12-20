package com.kshare.phone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

data class PhoneTextSource(
    val name: String,
    val uri: Uri? = null,
    val file: File? = null,
)

object PhoneTextViewerBus {
    val pending = MutableStateFlow<PhoneTextSource?>(null)

    fun open(source: PhoneTextSource) {
        pending.value = source
    }

    fun close() {
        pending.value = null
    }
}

private val PhoneTextExtensions = setOf(
    "txt", "md", "log", "json", "csv", "xml", "ini", "cfg", "conf",
    "yaml", "yml", "kt", "java", "py", "js", "html", "css",
)

private val ViewerUrlPattern = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)

private fun tvTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

fun isPhoneTextFile(name: String): Boolean {
    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return ext in PhoneTextExtensions
}

private suspend fun readPhoneText(ctx: Context, source: PhoneTextSource): String? = withContext(Dispatchers.IO) {
    runCatching {
        val stream = when {
            source.file != null && source.file.exists() -> source.file.inputStream()
            source.uri != null && source.uri.scheme == "file" ->
                File(source.uri.path ?: return@runCatching null).inputStream()
            source.uri != null -> ctx.contentResolver.openInputStream(source.uri)
            else -> null
        } ?: return@runCatching null

        stream.use { ins ->
            val maxBytes = 256 * 1024
            val buf = ByteArray(8192)
            val out = ByteArrayOutputStream()
            var total = 0
            var truncated = false
            while (true) {
                val toRead = minOf(buf.size, maxBytes - total)
                if (toRead <= 0) {
                    if (ins.read() != -1) truncated = true
                    break
                }
                val n = ins.read(buf, 0, toRead)
                if (n <= 0) break
                out.write(buf, 0, n)
                total += n
            }
            val text = out.toString(Charsets.UTF_8.name()).trim()
            if (text.isEmpty()) "" else if (truncated) "$text\n\n…" else text
        }
    }.getOrNull()
}

@Composable
fun PhoneTextViewerScreen(
    source: PhoneTextSource,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme

    BackHandler(onBack = onDismiss)

    var loaded by remember(source) { mutableStateOf(false) }
    var text by remember(source) { mutableStateOf<String?>(null) }
    var fontSp by remember { mutableFloatStateOf(15f) }

    LaunchedEffect(source) {
        loaded = false
        text = readPhoneText(ctx, source)
        loaded = true
    }

    val detectedUrl = remember(text) { text?.let { ViewerUrlPattern.find(it)?.value } }
    val amoledCard = Color(0xFF0E0E12)
    val amoledText = Color(0xFFECECF1)
    val amoledMuted = Color(0xFF9E9EA8)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Üst çubuk
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalIconButton(
                onClick = onDismiss,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = Color(0xFF1A1A22),
                    contentColor = amoledText,
                ),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = source.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = amoledText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = tvTr(
                        "İki parmakla büyüt · Uzun basıp seç",
                        "Pinch to zoom · Long-press to select",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = amoledMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = CircleShape,
                color = Color(0xFF1A1A22),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    fontSp = when {
                        fontSp < 14f -> 15f
                        fontSp < 18f -> 19f
                        fontSp < 23f -> 24f
                        else -> 12f
                    }
                },
            ) {
                Text(
                    text = "${fontSp.roundToInt()} sp",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.primary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }

        // Metin alanı (Pinch-to-Zoom + SelectionContainer)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(amoledCard)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            if (event.changes.count { it.pressed } >= 2) {
                                val zoom = event.calculateZoom()
                                if (zoom != 1f) {
                                    fontSp = (fontSp * zoom).coerceIn(10f, 34f)
                                    event.changes.forEach { if (it.pressed) it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
        ) {
            val body = when {
                !loaded -> tvTr("Yükleniyor…", "Loading…")
                text == null -> tvTr("Dosya okunamadı.", "Could not read file.")
                text!!.isEmpty() -> tvTr("Dosya boş.", "File is empty.")
                else -> text!!
            }
            SelectionContainer {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = fontSp.sp,
                        lineHeight = (fontSp + 7f).sp,
                    ),
                    color = if (!loaded || text.isNullOrEmpty()) amoledMuted else amoledText,
                )
            }
        }

        // Alt aksiyon çubuğu
        if (!text.isNullOrEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (detectedUrl != null) {
                    FilledTonalButton(
                        onClick = {
                            runCatching {
                                ctx.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(detectedUrl))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                    ) {
                        Text(tvTr("Linki Aç", "Open Link"), fontWeight = FontWeight.SemiBold)
                    }
                }
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("K-Share", text))
                        Toast.makeText(
                            ctx,
                            tvTr("Panoya kopyalandı", "Copied to clipboard"),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1.2f)
                        .height(50.dp),
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tvTr("Tümünü Kopyala", "Copy All"), fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            Spacer(Modifier.height(14.dp))
        }
    }
}
