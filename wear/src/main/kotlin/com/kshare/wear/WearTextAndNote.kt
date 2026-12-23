package com.kshare.wear

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class WearTextSource(
    val name: String,
    val uri: Uri? = null,
    val file: File? = null,
)

private val WearUrlPattern = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)

private val WearTextExtensions = setOf(
    "txt", "md", "log", "json", "csv", "xml", "ini", "cfg", "conf",
    "yaml", "yml", "kt", "java", "py", "js", "html", "css",
)

internal fun isWearTextFile(name: String): Boolean {
    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return ext in WearTextExtensions
}

internal fun saveWearNoteToCache(ctx: Context, text: String): Uri? = runCatching {
    val dir = File(ctx.cacheDir, "shared_text").apply { mkdirs() }
    val stamp = SimpleDateFormat("HHmmss", Locale.US).format(Date())
    val file = File(dir, "KShare_Note_$stamp.txt")
    file.writeText(text)
    Uri.fromFile(file)
}.getOrNull()

internal suspend fun readWearText(ctx: Context, source: WearTextSource): String? = withContext(Dispatchers.IO) {
    runCatching {
        val stream = when {
            source.file != null && source.file.exists() -> source.file.inputStream()
            source.uri != null && source.uri.scheme == "file" ->
                File(source.uri.path ?: return@runCatching null).inputStream()
            source.uri != null -> ctx.contentResolver.openInputStream(source.uri)
            else -> null
        } ?: return@runCatching null

        stream.use { ins ->
            val maxBytes = 128 * 1024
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

internal fun copyWearText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("K-Share", text))
    Toast.makeText(ctx, wearTr("Panoya kopyalandı", "Copied to clipboard"), Toast.LENGTH_SHORT).show()
}

@Composable
internal fun NoteScreen(onSend: (Uri) -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scheme = MaterialTheme.colorScheme
    var text by remember { mutableStateOf("") }

    val clipboardText = remember {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim().orEmpty()
    }

    ListScreen(
        edgeButton = {
            EdgeButton(
                enabled = text.trim().isNotEmpty(),
                onClick = {
                    val trimmed = text.trim()
                    if (trimmed.isEmpty()) return@EdgeButton
                    keyboardController?.hide()
                    focusManager.clearFocus()
                    val uri = saveWearNoteToCache(ctx, trimmed)
                    if (uri != null) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSend(uri)
                    } else {
                        Toast.makeText(
                            ctx,
                            wearTr("Not hazırlanamadı", "Could not prepare note"),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
            ) { Text(wearTr("Gönder", "Send")) }
        },
    ) { spec ->
        item { KHeader(spec, wearTr("Not Gönder", "Send Note")) }
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(scheme.surfaceContainer)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (text.isEmpty()) {
                    Text(
                        text = wearTr("Yaz veya dikte et…", "Type or dictate…"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = { text = it.take(4096) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        },
                    ),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = scheme.onSurface,
                        textAlign = TextAlign.Start,
                    ),
                    cursorBrush = SolidColor(scheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (clipboardText.isNotEmpty() && text != clipboardText) {
            item {
                KButton(
                    spec,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        text = clipboardText
                    },
                    tonal = true,
                    icon = { CopyGlyph() },
                    label = { Text(wearTr("Panodan Yapıştır", "Paste Clipboard")) },
                )
            }
        }
        if (text.isNotEmpty()) {
            item {
                KButton(
                    spec,
                    onClick = { text = "" },
                    tonal = true,
                    icon = { Icon(Icons.Filled.Close, contentDescription = null) },
                    label = { Text(wearTr("Temizle", "Clear")) },
                )
            }
        }
    }
}

@Composable
internal fun WearTextViewerScreen(
    source: WearTextSource,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme

    BackHandler(onBack = onDismiss)

    var loaded by remember(source) { mutableStateOf(false) }
    var text by remember(source) { mutableStateOf<String?>(null) }
    var fontSp by remember { mutableFloatStateOf(15f) }

    LaunchedEffect(source) {
        loaded = false
        text = readWearText(ctx, source)
        loaded = true
    }

    val detectedUrl = remember(text) { text?.let { WearUrlPattern.find(it)?.value } }
    val amoledCard = Color(0xFF101014)
    val amoledText = Color(0xFFECECF1)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } >= 2) {
                            val zoom = event.calculateZoom()
                            if (zoom != 1f) {
                                fontSp = (fontSp * zoom).coerceIn(10f, 32f)
                                event.changes.forEach { if (it.pressed) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        ListScreen { spec ->
            item {
                KHeader(spec, source.name)
            }
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(amoledCard)
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                ) {
                    val body = when {
                        !loaded -> wearTr("Yükleniyor…", "Loading…")
                        text == null -> wearTr("Dosya okunamadı.", "Could not read file.")
                        text!!.isEmpty() -> wearTr("Dosya boş.", "File is empty.")
                        else -> text!!
                    }
                    SelectionContainer {
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = fontSp.sp,
                                lineHeight = (fontSp + 5f).sp,
                            ),
                            color = if (!loaded || text.isNullOrEmpty()) scheme.onSurfaceVariant else amoledText,
                            textAlign = TextAlign.Start,
                        )
                    }
                }
            }
            if (!text.isNullOrEmpty()) {
                item {
                    KButton(
                        spec,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            copyWearText(ctx, text.orEmpty())
                        },
                        icon = { CopyGlyph() },
                        label = { Text(wearTr("Kopyala", "Copy")) },
                    )
                }
                if (detectedUrl != null) {
                    item {
                        KButton(
                            spec,
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                runCatching {
                                    ctx.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(detectedUrl))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }.onFailure {
                                    Toast.makeText(
                                        ctx,
                                        wearTr("Link açılamadı", "Could not open link"),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                            tonal = true,
                            icon = { LinkGlyph() },
                            label = { Text(wearTr("Linki Aç", "Open Link")) },
                        )
                    }
                }
                item {
                    KButton(
                        spec,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            fontSp = when {
                                fontSp < 14f -> 15f
                                fontSp < 18f -> 19f
                                else -> 12f
                            }
                        },
                        tonal = true,
                        icon = {
                            Text(
                                "Aa",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        },
                        secondary = { Text("${fontSp.roundToInt()} sp") },
                        label = { Text(wearTr("Yazı Boyutu", "Text Size")) },
                    )
                }
            }
            item {
                KButton(
                    spec,
                    onClick = onDismiss,
                    tonal = true,
                    icon = { Icon(Icons.Filled.Close, contentDescription = null) },
                    label = { Text(wearTr("Kapat", "Close")) },
                )
            }
        }
    }
}
