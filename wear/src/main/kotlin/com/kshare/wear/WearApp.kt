package com.kshare.wear

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.*
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.kshare.core.DeleteResult
import com.kshare.core.FileActions
import com.kshare.core.FileBrowser
import com.kshare.core.FileEntry
import com.kshare.core.FileStore
import com.kshare.core.IncomingRequest
import com.kshare.core.InstallSource
import com.kshare.core.KSharePermissions
import com.kshare.core.KShareViewModel
import com.kshare.core.Peer
import com.kshare.core.ShareState
import com.kshare.core.Stage
import com.kshare.core.Thumbs
import com.kshare.core.TransferItem
import com.kshare.core.WifiHelper
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Screen { Home, Pick, Note, Peers, Qr, Receive, Files, Name }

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

private fun wearTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

internal fun isWearTextFile(name: String): Boolean {
    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return ext in WearTextExtensions
}

private fun saveWearNoteToCache(ctx: Context, text: String): Uri? = runCatching {
    val dir = File(ctx.cacheDir, "shared_text").apply { mkdirs() }
    val stamp = SimpleDateFormat("HHmmss", Locale.US).format(Date())
    val file = File(dir, "KShare_Note_$stamp.txt")
    file.writeText(text)
    Uri.fromFile(file)
}.getOrNull()

private suspend fun readWearText(ctx: Context, source: WearTextSource): String? = withContext(Dispatchers.IO) {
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

private fun copyWearText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("K-Share", text))
    Toast.makeText(ctx, wearTr("Panoya kopyalandı", "Copied to clipboard"), Toast.LENGTH_SHORT).show()
}

private fun depthOf(s: Screen): Int = when (s) {
    Screen.Home -> 0
    Screen.Peers -> 2
    Screen.Qr -> 3
    else -> 1
}

/** M3'ün vurgulu (emphasized) yavaşlama eğrisi. */
private val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** İleri giderken sağdan, geri dönerken soldan kayan geçiş (M3 shared-axis X benzeri). */
@Composable
private fun <T> SlideSwitch(target: T, depth: (T) -> Int, content: @Composable (T) -> Unit) {
    AnimatedContent(
        targetState = target,
        transitionSpec = {
            val forward = depth(targetState) >= depth(initialState)
            val slide = tween<IntOffset>(durationMillis = 380, easing = Emphasized)
            if (forward) {
                (slideInHorizontally(slide) { it / 3 } + fadeIn(tween(240))) togetherWith
                    (slideOutHorizontally(slide) { -it / 3 } + fadeOut(tween(160)))
            } else {
                (slideInHorizontally(slide) { -it / 3 } + fadeIn(tween(240))) togetherWith
                    (slideOutHorizontally(slide) { it / 3 } + fadeOut(tween(160)))
            }
        },
        label = "slideSwitch",
    ) { content(it) }
}

@Composable
fun WearApp(
    vm: KShareViewModel,
    externalText: WearTextSource? = null,
    onConsumeExternalText: () -> Unit = {},
    onReady: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val name by vm.deviceNameFlow.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf(Screen.Home) }
    var granted by remember { mutableStateOf(KSharePermissions.granted(ctx)) }
    var resumeTick by remember { mutableIntStateOf(0) }
    var installSource by remember { mutableStateOf<InstallSource?>(null) }
    var textSource by remember { mutableStateOf<WearTextSource?>(null) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted = KSharePermissions.granted(ctx) }

    LaunchedEffect(Unit) { onReady() }

    LaunchedEffect(externalText) {
        if (externalText != null) {
            textSource = externalText
            onConsumeExternalText()
        }
    }

    LaunchedEffect(Unit) {
        if (!granted) permLauncher.launch(KSharePermissions.required() + mediaPermissions())
    }

    LifecycleResumeEffect(Unit) {
        resumeTick++
        onPauseOrDispose { }
    }
    LaunchedEffect(screen, granted, resumeTick) {
        if (!granted) return@LaunchedEffect
        val s = vm.state.value.stage
        if (screen == Screen.Peers && s != Stage.Discovering && s != Stage.Connecting && s != Stage.Transferring && s != Stage.Done) {
            vm.startSending()
        }
        if (screen == Screen.Receive && s != Stage.Advertising && s != Stage.Connecting && s != Stage.Transferring) {
            vm.startReceiving()
        }
    }

    BackHandler(enabled = screen != Screen.Home && screen != Screen.Qr && installSource == null && textSource == null) {
        vm.stop()
        screen = Screen.Home
    }

    AppScaffold(timeText = {}) {
        Box(Modifier.fillMaxSize()) {
            SlideSwitch(target = screen, depth = { depthOf(it) }) { s ->
                when (s) {
                    Screen.Home -> HomeScreen(
                        name = name,
                        onSend = { vm.clearSelected(); screen = Screen.Pick },
                        onSendNote = { vm.clearSelected(); screen = Screen.Note },
                        onReceive = { screen = Screen.Receive },
                        onFiles = { screen = Screen.Files },
                        onName = { screen = Screen.Name },
                    )
                    Screen.Pick -> PickScreen(
                        selected = selected,
                        onToggle = vm::toggle,
                        onNext = { screen = Screen.Peers },
                    )
                    Screen.Note -> NoteScreen(
                        onSend = { uri ->
                            vm.setSelected(listOf(uri))
                            screen = Screen.Peers
                        },
                    )
                    Screen.Peers -> PeersScreen(
                        state = state,
                        onPick = vm::sendTo,
                        onQr = { vm.stop(); screen = Screen.Qr },
                        onRetry = { vm.startSending() },
                        onDone = { vm.stop(); vm.clearSelected(); screen = Screen.Home },
                        onCancel = vm::cancel,
                        onBack = { vm.stop(); screen = Screen.Home },
                    )
                    Screen.Qr -> WearQrScreen(
                        uris = selected,
                        onClose = { screen = Screen.Peers },
                    )
                    Screen.Receive -> ReceiveScreen(
                        state = state,
                        name = name,
                        onAccept = vm::accept,
                        onDecline = vm::decline,
                        onCancel = vm::cancel,
                        onInstall = { installSource = it },
                        onPreviewText = { textSource = it },
                    )
                    Screen.Files -> FilesScreen(
                        onSendUris = { uris -> vm.setSelected(uris); screen = Screen.Peers },
                        onInstall = { installSource = it },
                        onPreviewText = { textSource = it },
                    )
                    Screen.Name -> NameScreen(
                        current = name,
                        onSave = { vm.setDeviceName(it); screen = Screen.Home },
                        onReset = { vm.resetDeviceName(); screen = Screen.Home },
                    )
                }
            }

            AnimatedVisibility(
                visible = installSource != null,
                enter = fadeIn(tween(240)) + scaleIn(
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = 320f),
                    initialScale = 0.86f,
                ),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.88f),
            ) {
                installSource?.let { src ->
                    WearInstallerScreen(
                        source = src,
                        onDismiss = { installSource = null },
                    )
                }
            }

            AnimatedVisibility(
                visible = textSource != null,
                enter = fadeIn(tween(240)) + scaleIn(
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = 320f),
                    initialScale = 0.86f,
                ),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.88f),
            ) {
                textSource?.let { src ->
                    WearTextViewerScreen(
                        source = src,
                        onDismiss = { textSource = null },
                    )
                }
            }
        }
    }
}

@Composable
private fun NoteScreen(onSend: (Uri) -> Unit) {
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
private fun WearTextViewerScreen(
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

internal fun openWifi(ctx: android.content.Context) {
    if (!WifiHelper.openSettings(ctx)) {
        Toast.makeText(ctx, ctx.getString(R.string.error_open_wifi), Toast.LENGTH_SHORT).show()
    }
}

// ---------- ortak parçalar ----------

@Composable
private fun <T> rememberThrottled(value: T, periodMs: Long): T {
    var shown by remember { mutableStateOf(value) }
    val latest by rememberUpdatedState(value)
    LaunchedEffect(periodMs) {
        snapshotFlow { latest }.collect { v ->
            shown = v
            delay(periodMs)
        }
    }
    return shown
}

@Composable
private fun ListScreen(
    edgeButton: (@Composable BoxScope.() -> Unit)? = null,
    listState: TransformingLazyColumnState = rememberTransformingLazyColumnState(),
    trailingSpace: Dp? = null,
    topPadding: Dp? = null,
    content: TransformingLazyColumnScope.(TransformationSpec) -> Unit,
) {
    val spec = rememberTransformationSpec()
    val trailing = trailingSpace ?: (LocalConfiguration.current.screenHeightDp * 0.38f).dp
    val body: @Composable (PaddingValues) -> Unit = { scaffoldPadding ->
        val padding = if (topPadding == null) {
            scaffoldPadding
        } else {
            PaddingValues(
                start = scaffoldPadding.calculateLeftPadding(LayoutDirection.Ltr),
                top = topPadding,
                end = scaffoldPadding.calculateRightPadding(LayoutDirection.Ltr),
                bottom = scaffoldPadding.calculateBottomPadding(),
            )
        }
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            content(this, spec)
            if (trailing > 0.dp) item { Spacer(Modifier.height(trailing)) }
        }
    }
    if (edgeButton != null) {
        ScreenScaffold(scrollState = listState, scrollIndicator = {}, edgeButton = edgeButton) { body(it) }
    } else {
        ScreenScaffold(scrollState = listState, scrollIndicator = {}) { body(it) }
    }
}

@Composable
private fun TransformingLazyColumnItemScope.KHeader(spec: TransformationSpec, text: String) {
    ListHeader(
        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
        transformation = SurfaceTransformation(spec),
    ) { Text(text, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

private val HomeTopGap = 17.dp
private val TitleBottomGap = 3.dp

@Composable
private fun TransformingLazyColumnItemScope.KTitle(@Suppress("UNUSED_PARAMETER") spec: TransformationSpec) {
    val scheme = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val ver = remember {
        try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        } catch (_: Exception) {
            ""
        }
    }
    val spin = remember { Animatable(-120f) }
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) {
        launch { spin.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 120f)) }
        pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 300f))
    }
    Box(
        Modifier.fillMaxWidth().padding(bottom = TitleBottomGap),
        contentAlignment = Alignment.TopCenter,
    ) {
        Row(
            Modifier
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .clip(RoundedCornerShape(50))
                .background(scheme.primaryContainer)
                .padding(start = 7.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(32.dp)
                    .graphicsLayer { rotationZ = spin.value }
                    .clip(PolygonShape(badgePolygon))
                    .background(scheme.primary),
                contentAlignment = Alignment.Center,
            ) { AppGlyph(22.dp, scheme.onPrimary) }
            Spacer(Modifier.size(8.dp))
            Column {
                Text("K-Share", style = MaterialTheme.typography.titleLarge, color = scheme.onPrimaryContainer)
                Text(
                    "v$ver",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onPrimaryContainer.copy(alpha = 0.7f),
                )
            }
        }
    }
}

@Composable
private fun TransformingLazyColumnItemScope.KButton(
    spec: TransformationSpec,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    tonal: Boolean = false,
    icon: (@Composable BoxScope.() -> Unit)? = null,
    secondary: (@Composable RowScope.() -> Unit)? = null,
    label: @Composable RowScope.() -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
        onLongClick = onLongClick,
        onLongClickLabel = if (onLongClick != null) stringResource(R.string.action_select) else null,
        colors = if (tonal) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors(),
        transformation = SurfaceTransformation(spec),
        icon = icon,
        secondaryLabel = secondary,
        label = label,
    )
}

@Composable
internal fun RoundIconButton(
    icon: ImageVector,
    desc: String,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    size: Dp = 54.dp,
) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(container)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = desc, tint = content, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
private fun TransformingLazyColumnItemScope.FilePill(
    spec: TransformationSpec,
    t: TransferItem,
    onInstall: (InstallSource) -> Unit,
    onPreviewText: (WearTextSource) -> Unit,
) {
    val ctx = LocalContext.current
    val thumb by produceState<Bitmap?>(initialValue = null, t.uri) {
        val u = t.uri
        value = if (u == null) null else withContext(Dispatchers.IO) {
            Thumbs.load(ctx, Uri.parse(u), t.name, 96)
        }
    }
    val isTextNote = t.finished && !t.sending && t.uri != null && isWearTextFile(t.name)
    val noteSnippet by produceState<String?>(initialValue = null, t.uri, isTextNote) {
        if (!isTextNote) {
            value = null
            return@produceState
        }
        val u = t.uri?.let { Uri.parse(it) }
        value = if (u != null) readWearText(ctx, WearTextSource(name = t.name, uri = u))?.ifEmpty { null } else null
    }

    val pct = if (t.finished) 100 else (t.fraction * 100).toInt().coerceIn(0, 99)
    val sizeLine = when {
        noteSnippet != null -> noteSnippet!!.replace('\n', ' ')
        t.total <= 0 -> "…"
        t.finished -> FileStore.sizeText(t.total)
        else -> "${FileStore.sizeText(t.done)} / ${FileStore.sizeText(t.total)}"
    }

    Button(
        onClick = {
            if (t.finished) {
                val rawUri = t.uri?.let { Uri.parse(it) }
                // Gönderilen dosyada kaynak dosyayı aç; alınanda Download/K-Share kopyasını
                val savedFile = if (t.sending) {
                    rawUri?.takeIf { it.scheme == "file" }?.path?.let { File(it) }?.takeIf { it.exists() }
                } else {
                    File(FileBrowser.root, "Download/K-Share/${t.name}").takeIf { it.exists() }
                }
                val parsedUri = if (t.sending) rawUri?.takeIf { it.scheme != "file" } else rawUri
                when {
                    FileActions.isInstallable(t.name) -> {
                        if (savedFile != null) {
                            onInstall(InstallSource(name = t.name, file = savedFile))
                        } else if (parsedUri != null) {
                            onInstall(InstallSource(name = t.name, uri = parsedUri))
                        }
                    }
                    isWearTextFile(t.name) -> {
                        if (savedFile != null) {
                            onPreviewText(WearTextSource(name = t.name, file = savedFile))
                        } else if (parsedUri != null) {
                            onPreviewText(WearTextSource(name = t.name, uri = parsedUri))
                        }
                    }
                    savedFile != null -> {
                        FileActions.open(ctx, savedFile)?.let {
                            Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
                        }
                    }
                    parsedUri != null -> {
                        FileActions.openUri(ctx, parsedUri, t.name)?.let {
                            Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .transformedHeight(this, spec)
            .padding(horizontal = 12.dp),
        shape = CircleShape,
        colors = ButtonDefaults.filledTonalButtonColors(),
        transformation = SurfaceTransformation(spec),
        contentPadding = PaddingValues(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 16.dp),
        icon = {
            Box(Modifier.size(44.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
                val bmp = thumb
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            t.name.substringAfterLast('.', "?").take(4).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                        )
                    }
                }
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (t.finished) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                    } else {
                        Text(
                            stringResource(R.string.percent_format, pct),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }
            }
        },
        secondaryLabel = { Text(sizeLine, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        label = { Text(t.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    )
}

@Composable
private fun TransferView(
    live: ShareState,
    onCancel: () -> Unit,
    onInstall: (InstallSource) -> Unit,
    onPreviewText: (WearTextSource) -> Unit,
) {
    val ctx = LocalContext.current
    val throttled = rememberThrottled(live, 200L)
    val liveDone = live.transfers.isNotEmpty() && live.transfers.all { it.finished }
    val rawState = if (liveDone || live.stage == Stage.Done) live else throttled
    // Gönderim "Bitti" aşamasına geçtiyse gönderilen satırlar %99'da asılı kalmasın
    // Alınan dosya Download/K-Share'te duruyorsa ama aktarım artık sürmüyorsa satır "bitti" sayılsın
    val state = if (rawState.transfers.any { !it.finished } && rawState.stage != Stage.Transferring) {
        rawState.copy(
            transfers = rawState.transfers.map {
                val landed = if (it.sending) {
                    rawState.stage == Stage.Done
                } else {
                    it.total > 0 && File(FileBrowser.root, "Download/K-Share/${it.name}").exists()
                }
                if (!it.finished && landed) it.copy(finished = true, done = it.total) else it
            },
        )
    } else {
        rawState
    }
    val listState = rememberTransformingLazyColumnState()
    val active = state.stage == Stage.Transferring && state.transfers.any { !it.finished }
    val allDone = state.transfers.isNotEmpty() && state.transfers.all { it.finished }

    val slowActive = state.isSlow && active
    val wifi = remember(ctx, slowActive) { wifiEdge(ctx, slowActive) }
    val screenPx = ctx.resources.displayMetrics.heightPixels.toFloat()
    LaunchedEffect(slowActive) {
        if (slowActive) {
            delay(500)
            listState.animateScrollBy(screenPx * 0.8f, tween(durationMillis = 700, easing = LinearEasing))
        }
    }

    val progress = animateFloatAsState(
        targetValue = if (allDone) 1f else state.overall,
        animationSpec = tween(250),
        label = "overall",
    )
    var showBar by remember { mutableStateOf(true) }
    LaunchedEffect(active) {
        if (active) {
            showBar = true
        } else {
            delay(900)
            showBar = false
        }
    }

    val pct = if (allDone) 100 else (state.overall * 100).toInt().coerceIn(0, 99)
    val receiving = state.transfers.firstOrNull()?.sending == false
    val headerText = when {
        active -> stringResource(R.string.receiving_progress, pct)
        allDone -> stringResource(R.string.done_tap_open)
        else -> stringResource(R.string.done)
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().padding(9.dp)) {
            ListScreen(edgeButton = wifi, listState = listState, trailingSpace = 0.dp) { spec ->
                item { KHeader(spec, headerText) }
                for (t in state.transfers) {
                    item(key = t.id) { FilePill(spec, t, onInstall, onPreviewText) }
                }
                if (state.isSlow && active) {
                    item {
                        Text(
                            stringResource(R.string.slow_transfer_hint),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
        Pop(visible = showBar, enter = fadeIn(), exit = fadeOut()) {
            BezelProgress(progress = { progress.value }, modifier = Modifier.fillMaxSize())
        }
        Pop(
            visible = active && !slowActive,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
            enter = fadeIn() + scaleIn(animationSpec = spring(dampingRatio = 0.5f, stiffness = 400f), initialScale = 0.3f),
            exit = fadeOut() + scaleOut(targetScale = 0.3f),
        ) { CancelFab(onClick = onCancel) }
    }
}

@Composable
private fun SendFab(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val arrowX = remember { Animatable(0f) }
    val arrowA = remember { Animatable(1f) }
    Box(
        modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(scheme.primary)
            .clickable {
                scope.launch {
                    launch { arrowA.animateTo(0f, tween(170)) }
                    arrowX.animateTo(18f, tween(190, easing = Emphasized))
                    onClick()
                    arrowX.snapTo(0f)
                    arrowA.snapTo(1f)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = stringResource(R.string.cd_next),
            tint = scheme.onPrimary,
            modifier = Modifier
                .size(26.dp)
                .offset { IntOffset(arrowX.value.dp.roundToPx(), 0) }
                .graphicsLayer { alpha = arrowA.value },
        )
    }
}

// ---------- ekranlar ----------

@Composable
private fun HomeScreen(
    name: String,
    onSend: () -> Unit,
    onSendNote: () -> Unit,
    onReceive: () -> Unit,
    onFiles: () -> Unit,
    onName: () -> Unit,
) {
    ListScreen(topPadding = HomeTopGap) { spec ->
        item { KTitle(spec) }
        item {
            KButton(
                spec, onClick = onSend,
                icon = { SendGlyph() },
                secondary = { Text(stringResource(R.string.home_send_sub)) },
                label = { Text(stringResource(R.string.home_send)) },
            )
        }
        item {
            KButton(
                spec, onClick = onReceive, tonal = true,
                icon = { ReceiveGlyph() },
                secondary = { Text(stringResource(R.string.home_receive_sub)) },
                label = { Text(stringResource(R.string.home_receive)) },
            )
        }
        item {
            KButton(
                spec, onClick = onSendNote, tonal = true,
                icon = { NoteGlyph() },
                secondary = { Text(wearTr("Metin veya sesli dikte", "Text or voice note")) },
                label = { Text(wearTr("Not Gönder", "Send Note")) },
            )
        }
        item {
            KButton(
                spec, onClick = onFiles, tonal = true,
                icon = { FolderGlyph() },
                secondary = { Text(stringResource(R.string.home_files_sub)) },
                label = { Text(stringResource(R.string.home_files)) },
            )
        }
        item {
            KButton(
                spec, onClick = onName, tonal = true,
                icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                secondary = { Text(name, maxLines = 1) },
                label = { Text(stringResource(R.string.device_name)) },
            )
        }
    }
}

@Composable
private fun PickScreen(
    selected: List<Uri>,
    onToggle: (Uri) -> Unit,
    onNext: () -> Unit,
) {
    val ctx = LocalContext.current
    val files = remember { loadRecentFiles(ctx) }
    Box(Modifier.fillMaxSize()) {
        ListScreen { spec ->
            item {
                KHeader(
                    spec,
                    when (selected.size) {
                        0 -> stringResource(R.string.pick_files)
                        1 -> stringResource(R.string.selected_count_one)
                        else -> stringResource(R.string.selected_count_many, selected.size)
                    },
                )
            }
            if (files.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.pick_empty),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            for (f in files) {
                item {
                    val sel = f.uri in selected
                    KButton(
                        spec, onClick = { onToggle(f.uri) }, tonal = !sel,
                        icon = { if (sel) Icon(Icons.Filled.Check, contentDescription = null) },
                        secondary = { Text(formatSize(f.size)) },
                        label = { Text(f.name, maxLines = 1) },
                    )
                }
            }
        }
        Pop(
            visible = selected.isNotEmpty(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
            enter = fadeIn() + scaleIn(animationSpec = spring(dampingRatio = 0.5f, stiffness = 400f), initialScale = 0.3f),
            exit = fadeOut() + scaleOut(targetScale = 0.3f),
        ) { SendFab(onClick = onNext) }
    }
}

@Composable
private fun PeersScreen(
    state: ShareState,
    onPick: (Peer) -> Unit,
    onQr: () -> Unit,
    onRetry: () -> Unit,
    onDone: () -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit,
) {
    var chosen by remember { mutableStateOf<Peer?>(null) }
    var timedOut by remember { mutableStateOf(false) }
    var searchKey by remember { mutableIntStateOf(0) }
    val latest by rememberUpdatedState(state)

    LaunchedEffect(searchKey) {
        timedOut = false
        delay(10_000)
        if (latest.peers.isEmpty()) timedOut = true
    }

    val phase = when {
        state.stage == Stage.Done -> WPhase.Done
        state.stage == Stage.Connecting -> WPhase.Connecting
        state.stage == Stage.Transferring ->
            if (state.transfers.isEmpty()) WPhase.Connecting else WPhase.Sending
        state.peers.isNotEmpty() -> WPhase.Found
        timedOut -> WPhase.NotFound
        else -> WPhase.Searching
    }

    LaunchedEffect(state.error, phase) {
        if (state.error == null && phase == WPhase.Found && chosen != null) {
            chosen = null
        }
    }
    val holdingError = state.error != null && chosen != null && phase == WPhase.Found
    val isMultiFound = phase == WPhase.Found && state.peers.size > 1 && !holdingError

    var lastMultiPeers by remember { mutableStateOf(state.peers) }
    if (state.peers.size > 1) lastMultiPeers = state.peers

    AnimatedContent(
        targetState = isMultiFound,
        transitionSpec = {
            (fadeIn(tween(240, delayMillis = 80)) +
                scaleIn(
                    animationSpec = spring(dampingRatio = 0.58f, stiffness = 360f),
                    initialScale = 0.72f,
                )) togetherWith
                (fadeOut(tween(150)) +
                    scaleOut(
                        animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f),
                        targetScale = 0.65f,
                    ))
        },
        label = "peersSwitch",
    ) { multi ->
        if (multi) {
            MultiPeerPager(
                peers = if (state.peers.size > 1) state.peers else lastMultiPeers,
                onPick = { p -> chosen = p; onPick(p) },
                onBack = onBack,
            )
        } else {
            WearPeerStage(
                phase = phase,
                peerName = (chosen ?: state.peers.firstOrNull())?.name,
                progress = state.overall,
                slow = state.isSlow && phase == WPhase.Sending,
                error = state.error,
                verificationCode = state.outgoingCode,
                onQr = onQr,
                onTap = { (chosen ?: state.peers.firstOrNull())?.let { chosen = it; onPick(it) } },
                onRetry = { chosen = null; searchKey++; onRetry() },
                onDone = onDone,
                onCancel = { chosen = null; searchKey++; onCancel() },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MultiPeerPager(
    peers: List<Peer>,
    onPick: (Peer) -> Unit,
    onBack: () -> Unit,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val pagerState = rememberPagerState(pageCount = { peers.size })
    val stepPx = with(LocalDensity.current) { 32.dp.toPx() }
    var rotaryAccum by remember { mutableFloatStateOf(0f) }
    var lastRotaryMs by remember { mutableLongStateOf(0L) }

    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { ev ->
                val native = ev.nativeKeyEvent
                if (native.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (native.action == KeyEvent.ACTION_UP && !native.isCanceled) {
                        onBack()
                    }
                    true
                } else {
                    false
                }
            }
            .onRotaryScrollEvent { ev ->
                val now = System.currentTimeMillis()
                if (now - lastRotaryMs > 280L ||
                    (rotaryAccum != 0f && ev.verticalScrollPixels * rotaryAccum < 0f)
                ) {
                    rotaryAccum = 0f
                }
                lastRotaryMs = now
                rotaryAccum += ev.verticalScrollPixels
                if (abs(rotaryAccum) >= stepPx) {
                    val dir = if (rotaryAccum > 0f) 1 else -1
                    rotaryAccum = 0f
                    val target = (pagerState.targetPage + dir)
                        .coerceIn(0, (peers.size - 1).coerceAtLeast(0))
                    if (target != pagerState.targetPage) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        scope.launch {
                            pagerState.animateScrollToPage(
                                page = target,
                                animationSpec = spring(dampingRatio = 0.75f, stiffness = 380f),
                            )
                        }
                    }
                }
                true
            }
            .focusRequester(focusRequester)
            .focusable(),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            key = { idx -> peers.getOrNull(idx)?.id ?: idx },
        ) { page ->
            val peer = peers.getOrNull(page) ?: return@HorizontalPager
            val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
            val dist = abs(pageOffset).coerceIn(0f, 1f)
            val scale = 1f - dist * 0.24f
            val alpha = 1f - dist * 0.55f

            PeerPagerTile(
                peer = peer,
                modifier = Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                },
                onClick = { onPick(peer) },
            )
        }

        Text(
            text = stringResource(R.string.pick_device),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 18.dp),
        )

        CurvedPageIndicator(
            count = peers.size,
            currentPosition = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
        )
    }
}

@Composable
private fun PeerPagerTile(
    peer: Peer,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val spinTransition = rememberInfiniteTransition(label = "peerBadgeSpin")
    val spin by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 20_000, easing = LinearEasing)),
        label = "spin",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = spin }
                        .clip(PolygonShape(badgePolygon))
                        .background(scheme.primaryContainer),
                )
                if (peer.isWatch) {
                    PeerWatchGlyph(74.dp, scheme.onPrimaryContainer, scheme.primaryContainer)
                } else {
                    PeerPhoneGlyph(60.dp, scheme.onPrimaryContainer, scheme.primaryContainer)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = peer.name,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CurvedPageIndicator(
    count: Int,
    currentPosition: () -> Float,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val activeColor = scheme.primary
    val inactiveColor = scheme.onSurface.copy(alpha = 0.28f)

    Canvas(modifier.fillMaxSize()) {
        if (count <= 1) return@Canvas
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension / 2f - 7.dp.toPx()
        val pos = currentPosition().coerceIn(0f, (count - 1).toFloat())

        if (count <= 6) {
            val stepDeg = 10f
            val startDeg = -((count - 1) * stepDeg) / 2f
            val dotRadius = 2.4.dp.toPx()
            val activeRadius = 3.2.dp.toPx()

            for (i in 0 until count) {
                val rad = (startDeg + i * stepDeg) * (PI / 180.0)
                val x = cx + (r * cos(rad)).toFloat()
                val y = cy + (r * sin(rad)).toFloat()
                drawCircle(color = inactiveColor, radius = dotRadius, center = Offset(x, y))
            }

            val activeRad = (startDeg + pos * stepDeg) * (PI / 180.0)
            val ax = cx + (r * cos(activeRad)).toFloat()
            val ay = cy + (r * sin(activeRad)).toFloat()
            drawCircle(color = activeColor, radius = activeRadius, center = Offset(ax, ay))
        } else {
            val trackSpan = 56f
            val startDeg = -trackSpan / 2f
            val strokeW = 4.dp.toPx()
            val tl = Offset(cx - r, cy - r)
            val sz = Size(r * 2f, r * 2f)
            drawArc(
                color = inactiveColor,
                startAngle = startDeg,
                sweepAngle = trackSpan,
                useCenter = false,
                topLeft = tl,
                size = sz,
                style = Stroke(width = strokeW, cap = StrokeCap.Round),
            )
            val thumbSpan = (trackSpan / count).coerceAtLeast(10f)
            val thumbStart = startDeg + (pos / (count - 1)) * (trackSpan - thumbSpan)
            drawArc(
                color = activeColor,
                startAngle = thumbStart,
                sweepAngle = thumbSpan,
                useCenter = false,
                topLeft = tl,
                size = sz,
                style = Stroke(width = strokeW, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun PeerWatchGlyph(glyphSize: Dp, color: Color, bg: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val s = size.minDimension
        fun x(v: Float) = v / 512f * s
        fun o(a: Float, b: Float) = Offset(x(a), x(b))

        drawRoundRect(
            color.copy(alpha = 0.85f),
            topLeft = o(378f, 226f),
            size = Size(x(28f), x(60f)),
            cornerRadius = CornerRadius(x(10f)),
        )

        val strap = Brush.verticalGradient(
            0f to color,
            0.6f to color,
            1f to color.copy(alpha = 0.55f),
            startY = x(63f),
            endY = x(449f),
        )
        val top = Path().apply {
            moveTo(x(166f), x(196f))
            cubicTo(x(172f), x(150f), x(186f), x(124f), x(190f), x(100f))
            cubicTo(x(192f), x(78f), x(206f), x(63f), x(232f), x(63f))
            lineTo(x(280f), x(63f))
            cubicTo(x(306f), x(63f), x(320f), x(78f), x(322f), x(100f))
            cubicTo(x(326f), x(124f), x(340f), x(150f), x(346f), x(196f))
            close()
        }
        val bottom = Path().apply {
            moveTo(x(166f), x(316f))
            cubicTo(x(172f), x(362f), x(186f), x(388f), x(190f), x(412f))
            cubicTo(x(192f), x(434f), x(206f), x(449f), x(232f), x(449f))
            lineTo(x(280f), x(449f))
            cubicTo(x(306f), x(449f), x(320f), x(434f), x(322f), x(412f))
            cubicTo(x(326f), x(388f), x(340f), x(362f), x(346f), x(316f))
            close()
        }
        drawPath(top, strap)
        drawPath(bottom, strap)

        val c = o(256f, 256f)
        val r = x(131f)
        val edge = color.copy(alpha = 0.30f).compositeOver(bg)
        drawCircle(
            Brush.radialGradient(0f to bg, 0.6f to bg, 1f to edge, center = c, radius = r),
            radius = r,
            center = c,
        )
        clipPath(Path().apply { addOval(Rect(center = c, radius = r)) }) {
            val g = o(256f, 372f)
            drawCircle(
                Brush.radialGradient(
                    listOf(color.copy(alpha = 0.5f), color.copy(alpha = 0f)),
                    center = g,
                    radius = x(95f),
                ),
                radius = x(95f),
                center = g,
            )
        }

        drawLine(color.copy(alpha = 0.8f), o(262f, 254f), o(324f, 219f), strokeWidth = x(17f), cap = StrokeCap.Round)
        drawLine(color, o(198f, 220f), o(258f, 256f), strokeWidth = x(44f), cap = StrokeCap.Round)
        val m = o(260f, 254f)
        drawCircle(
            Brush.radialGradient(
                listOf(color.copy(alpha = 0.9f), color.copy(alpha = 0f)),
                center = m,
                radius = x(20f),
            ),
            radius = x(20f),
            center = m,
        )
    }
}

@Composable
private fun PeerPhoneGlyph(glyphSize: Dp, color: Color, bg: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val h = size.height
        val bodyH = h * 0.94f
        val bodyW = bodyH * 0.465f
        val left = (w - bodyW) / 2f
        val top = (h - bodyH) / 2f
        val r = bodyW * 0.13f

        val bw = bodyW * 0.05f
        val bx = left + bodyW - bw * 0.45f
        val br = CornerRadius(bw / 2f)
        drawRoundRect(color.copy(alpha = 0.85f), Offset(bx, top + bodyH * 0.19f), Size(bw, bodyH * 0.13f), br)
        drawRoundRect(color.copy(alpha = 0.85f), Offset(bx, top + bodyH * 0.37f), Size(bw, bodyH * 0.07f), br)

        drawRoundRect(color, Offset(left, top), Size(bodyW, bodyH), CornerRadius(r))

        val inset = bodyW * 0.05f
        val sl = left + inset
        val st = top + inset
        val sw = bodyW - inset * 2f
        val sh = bodyH - inset * 2f
        val sr = CornerRadius(r - inset * 0.7f)
        drawRoundRect(bg, Offset(sl, st), Size(sw, sh), sr)
        clipPath(Path().apply { addRoundRect(RoundRect(sl, st, sl + sw, st + sh, sr)) }) {
            val wave = Path().apply {
                moveTo(sl, st + sh * 0.40f)
                cubicTo(sl + sw * 0.30f, st + sh * 0.20f, sl + sw * 0.62f, st + sh * 0.58f, sl + sw, st + sh * 0.34f)
                lineTo(sl + sw, st + sh)
                lineTo(sl, st + sh)
                close()
            }
            drawPath(wave, color.copy(alpha = 0.22f))
            val cell = sw * 0.17f
            val gap = (sw - cell * 4f) / 5f
            for (i in 0 until 4) {
                val cx = sl + gap + i * (cell + gap)
                drawRoundRect(
                    color.copy(alpha = 0.55f), Offset(cx, st + sh * 0.72f), Size(cell, cell), CornerRadius(cell * 0.3f),
                )
                drawRoundRect(
                    color.copy(alpha = 0.40f), Offset(cx, st + sh * 0.86f), Size(cell, cell), CornerRadius(cell * 0.3f),
                )
            }
        }
        drawCircle(color, radius = bodyW * 0.032f, center = Offset(left + bodyW / 2f, st + bodyW * 0.07f))
    }
}

@Composable
private fun ReceiveScreen(
    state: ShareState,
    name: String,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onCancel: () -> Unit,
    onInstall: (InstallSource) -> Unit,
    onPreviewText: (WearTextSource) -> Unit,
) {
    val inc = state.incoming
    val hasTransfers = state.transfers.isNotEmpty()
    val connecting = state.stage == Stage.Transferring && !hasTransfers && inc == null
    Box(Modifier.fillMaxSize()) {
        Pop(
            visible = !hasTransfers,
            enter = fadeIn(),
            exit = fadeOut(tween(250)) + scaleOut(animationSpec = tween(350), targetScale = 0.3f),
        ) {
            HeroListScreen(
                icon = {
                    Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                        ExpressiveLoader(Modifier.size(120.dp))
                    }
                },
                text = { ReceiveText(name, inc, connecting, state.error) },
                wifiEnabled = !connecting,
                dock = inc != null,
                compact = connecting || (state.error != null && inc == null),
                onCancel = if (connecting) onCancel else null,
                overlay = { IncomingButtons(inc, onAccept, onDecline) },
            )
        }
        Pop(
            visible = hasTransfers,
            enter = fadeIn(tween(350, delayMillis = 150)) +
                scaleIn(animationSpec = tween(350, delayMillis = 150), initialScale = 0.85f),
            exit = fadeOut(),
        ) {
            TransferView(
                live = state,
                onCancel = onCancel,
                onInstall = onInstall,
                onPreviewText = onPreviewText,
            )
        }
    }
}

@Composable
private fun ReceiveText(name: String, inc: IncomingRequest?, connecting: Boolean, error: String?) {
    AnimatedContent(
        targetState = inc,
        transitionSpec = {
            (fadeIn(tween(260, delayMillis = 120)) + slideInVertically(tween(300)) { it / 4 }) togetherWith
                (fadeOut(tween(140)) + slideOutVertically(tween(200)) { -it / 4 })
        },
        label = "recvText",
    ) { i ->
        if (i == null) {
            Column(
                Modifier.padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (connecting) stringResource(R.string.connecting) else stringResource(R.string.visible_as, name),
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (error != null && !connecting) {
                    Text(
                        error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                    )
                }
            }
        } else {
            Column(
                Modifier.padding(horizontal = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(R.string.incoming_title, i.name),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(stringResource(R.string.incoming_code, i.code), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun BoxScope.IncomingButtons(inc: IncomingRequest?, onAccept: () -> Unit, onDecline: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Pop(
        visible = inc != null,
        enter = fadeIn(tween(260, delayMillis = 160)) + slideInVertically(tween(320, delayMillis = 160)) { it / 2 },
        exit = fadeOut(tween(120)),
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        Row(
            Modifier.padding(bottom = 30.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            RoundIconButton(
                Icons.Filled.Close,
                stringResource(R.string.action_decline),
                scheme.errorContainer,
                scheme.onErrorContainer,
                onDecline,
                56.dp,
            )
            RoundIconButton(
                Icons.Filled.Check,
                stringResource(R.string.action_accept),
                scheme.primary,
                scheme.onPrimary,
                onAccept,
                56.dp,
            )
        }
    }
}

private data class FNav(
    val stack: List<File>,
    val detail: File? = null,
    val actions: Boolean = false,
) {
    val dir: File get() = stack.last()
}

@Composable
private fun FilesScreen(
    onSendUris: (List<Uri>) -> Unit,
    onInstall: (InstallSource) -> Unit,
    onPreviewText: (WearTextSource) -> Unit,
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val root = remember { FileBrowser.root }
    var access by remember { mutableStateOf(FileBrowser.hasAllFilesAccess()) }
    var nav by remember { mutableStateOf(FNav(listOf(root))) }
    var tick by remember { mutableIntStateOf(0) }
    var selection by remember { mutableStateOf(setOf<String>()) }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        selection = emptySet()
        nav = nav.copy(detail = null, actions = false)
        tick++
    }

    LifecycleResumeEffect(Unit) {
        access = FileBrowser.hasAllFilesAccess()
        tick++
        onPauseOrDispose { }
    }
    BackHandler(enabled = nav.actions || nav.detail != null || nav.stack.size > 1) {
        nav = when {
            nav.actions -> nav.copy(actions = false)
            nav.detail != null -> nav.copy(detail = null)
            else -> FNav(nav.stack.dropLast(1))
        }
    }
    BackHandler(enabled = selection.isNotEmpty() && !nav.actions) { selection = emptySet() }

    val entries by produceState<List<FileEntry>?>(initialValue = null, nav.dir, tick) {
        value = withContext(Dispatchers.IO) { FileBrowser.list(nav.dir) }
    }
    val picked = entries.orEmpty().filter { it.file.path in selection }
    val sendable = picked.filter { !it.isDir }

    fun toggle(path: String) {
        selection = if (path in selection) selection - path else selection + path
    }

    fun selectAllOrNone() {
        val all = entries.orEmpty().map { it.file.path }.toSet()
        selection = if (all.isNotEmpty() && selection.containsAll(all)) emptySet() else all
    }

    fun deleteSelected() {
        when (val r = FileBrowser.deleteMany(ctx, picked.map { it.file })) {
            DeleteResult.Done -> {
                selection = emptySet()
                nav = nav.copy(detail = null, actions = false)
                tick++
            }
            DeleteResult.Failed ->
                Toast.makeText(ctx, ctx.getString(R.string.error_delete_failed), Toast.LENGTH_SHORT).show()
            is DeleteResult.NeedsConsent -> consent.launch(IntentSenderRequest.Builder(r.sender).build())
        }
    }

    Box(Modifier.fillMaxSize()) {
        SlideSwitch(
            target = nav,
            depth = { n ->
                (n.stack.size - 1) * 3 +
                    (if (n.detail != null) 1 else 0) + (if (n.actions) 1 else 0)
            },
        ) { n ->
            val d = n.detail
            when {
                n.actions -> ListScreen { spec ->
                    item { KHeader(spec, stringResource(R.string.files_selected_count, picked.size)) }
                    item {
                        KButton(
                            spec,
                            onClick = {
                                if (sendable.isEmpty()) {
                                    Toast.makeText(
                                        ctx,
                                        ctx.getString(R.string.error_cannot_send_folder),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    onSendUris(sendable.map { Uri.fromFile(it.file) })
                                }
                            },
                            icon = { Icon(Icons.Filled.Share, contentDescription = null) },
                            secondary = {
                                Text(
                                    if (sendable.size == 1) stringResource(R.string.file_count_one)
                                    else stringResource(R.string.file_count_many, sendable.size),
                                )
                            },
                            label = { Text(stringResource(R.string.action_send_to_phone)) },
                        )
                    }
                    item {
                        KButton(
                            spec, onClick = { deleteSelected() }, tonal = true,
                            icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                            label = { Text(stringResource(R.string.action_delete)) },
                        )
                    }
                    item {
                        KButton(
                            spec,
                            onClick = { selection = emptySet(); nav = nav.copy(actions = false) },
                            tonal = true,
                            label = { Text(stringResource(R.string.action_clear_selection)) },
                        )
                    }
                }
                d != null -> {
                    val isPkg = FileActions.isInstallable(d.name)
                    val isTxt = isWearTextFile(d.name)
                    ListScreen { spec ->
                        item { KHeader(spec, stringResource(R.string.header_file)) }
                        item {
                            Text(d.name, textAlign = TextAlign.Center, maxLines = 3, modifier = Modifier.fillMaxWidth())
                        }
                        if (isTxt) {
                            item {
                                KButton(
                                    spec,
                                    onClick = { onPreviewText(WearTextSource(name = d.name, file = d)) },
                                    icon = { CopyGlyph() },
                                    label = { Text(wearTr("Oku ve Kopyala", "Read & Copy")) },
                                )
                            }
                            item {
                                KButton(
                                    spec,
                                    onClick = {
                                        scope.launch {
                                            val content = readWearText(ctx, WearTextSource(name = d.name, file = d))
                                            if (!content.isNullOrEmpty()) {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                copyWearText(ctx, content)
                                            }
                                        }
                                    },
                                    tonal = true,
                                    icon = { Icon(Icons.Filled.Check, contentDescription = null) },
                                    label = { Text(wearTr("Panoya Kopyala", "Copy to Clipboard")) },
                                )
                            }
                        } else {
                            item {
                                KButton(
                                    spec,
                                    onClick = {
                                        if (isPkg) {
                                            onInstall(InstallSource(name = d.name, file = d))
                                        } else {
                                            FileActions.open(ctx, d)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
                                        }
                                    },
                                    icon = { Icon(Icons.Filled.Check, contentDescription = null) },
                                    label = { Text(stringResource(if (isPkg) R.string.action_install else R.string.action_open)) },
                                )
                            }
                        }
                        item {
                            KButton(
                                spec, onClick = { onSendUris(listOf(Uri.fromFile(d))) }, tonal = true,
                                icon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                label = { Text(stringResource(R.string.action_send_to_phone)) },
                            )
                        }
                        item {
                            KButton(
                                spec,
                                onClick = {
                                    when (val r = FileBrowser.deleteOrRequest(ctx, d)) {
                                        DeleteResult.Done -> {
                                            nav = n.copy(detail = null)
                                            tick++
                                        }
                                        DeleteResult.Failed ->
                                            Toast.makeText(
                                                ctx,
                                                ctx.getString(R.string.error_delete_failed),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        is DeleteResult.NeedsConsent ->
                                            consent.launch(IntentSenderRequest.Builder(r.sender).build())
                                    }
                                },
                                tonal = true,
                                icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                                label = { Text(stringResource(R.string.action_delete)) },
                            )
                        }
                    }
                }
                else -> ListScreen { spec ->
                    item {
                        KHeader(spec, if (n.dir == root) stringResource(R.string.header_storage) else n.dir.name)
                    }
                    if (!access) {
                        item {
                            KButton(
                                spec,
                                onClick = {
                                    if (!FileBrowser.requestAccess(ctx)) {
                                        Toast.makeText(
                                            ctx,
                                            ctx.getString(R.string.error_no_access_screen),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                },
                                tonal = true,
                                icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                                secondary = { Text(stringResource(R.string.action_grant_access_sub)) },
                                label = { Text(stringResource(R.string.action_grant_access)) },
                            )
                        }
                    }
                    if (n.dir == root) {
                        item {
                            KButton(
                                spec,
                                onClick = { nav = FNav(n.stack + File(root, "Download/K-Share")) },
                                icon = { FolderGlyph() },
                                secondary = { Text(stringResource(R.string.kshare_folder_sub)) },
                                label = { Text(stringResource(R.string.kshare_folder)) },
                            )
                        }
                    }
                    val list = entries
                    if (list == null) {
                        item {
                            Text(
                                stringResource(R.string.loading),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else if (list.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.empty_or_no_access),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        for (e in list) {
                            item(key = e.file.path) {
                                val sel = e.file.path in selection
                                KButton(
                                    spec,
                                    onClick = {
                                        if (selection.isNotEmpty()) {
                                            toggle(e.file.path)
                                        } else {
                                            nav = if (e.isDir) FNav(n.stack + e.file) else n.copy(detail = e.file)
                                        }
                                    },
                                    onLongClick = { toggle(e.file.path) },
                                    tonal = !sel,
                                    icon = { if (sel) Icon(Icons.Filled.Check, contentDescription = null) },
                                    secondary = {
                                        Text(
                                            if (e.isDir) stringResource(R.string.file_folder) else FileStore.sizeText(e.size),
                                            maxLines = 1,
                                        )
                                    },
                                    label = { Text(e.name, maxLines = 1) },
                                )
                            }
                        }
                    }
                }
            }
        }

        Pop(
            visible = selection.isNotEmpty() && nav.detail == null && !nav.actions,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
            enter = fadeIn() + scaleIn(animationSpec = spring(dampingRatio = 0.5f, stiffness = 400f), initialScale = 0.3f),
            exit = fadeOut() + scaleOut(targetScale = 0.3f),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                RoundIconButton(
                    Icons.Filled.MoreVert,
                    stringResource(R.string.cd_options),
                    scheme.primary,
                    scheme.onPrimary,
                    onClick = { nav = nav.copy(actions = true) },
                    size = 52.dp,
                )
                RoundIconButton(
                    Icons.Filled.CheckCircle,
                    stringResource(R.string.cd_select_all),
                    scheme.secondaryContainer,
                    scheme.onSecondaryContainer,
                    onClick = { selectAllOrNone() },
                    size = 52.dp,
                )
            }
        }
    }
}

@Composable
private fun NameScreen(current: String, onSave: (String) -> Unit, onReset: () -> Unit) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var text by remember { mutableStateOf(current) }
    ListScreen(
        edgeButton = { EdgeButton(onClick = { onSave(text) }) { Text(stringResource(R.string.action_save)) } },
    ) { spec ->
        item { KHeader(spec, stringResource(R.string.device_name)) }
        item {
            BasicTextField(
                value = text,
                onValueChange = { text = it.take(32) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    },
                ),
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        item {
            KButton(spec, onClick = onReset, tonal = true, label = { Text(stringResource(R.string.action_reset)) })
        }
    }
}

// ---------- özel M3 vektör ikonları ----------

@Composable
private fun NoteGlyph(size: Dp = 20.dp, color: Color = LocalContentColor.current) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.095f
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.16f, h * 0.12f),
            size = Size(w * 0.68f, h * 0.76f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = Stroke(sw),
        )
        drawLine(color, Offset(w * 0.30f, h * 0.36f), Offset(w * 0.70f, h * 0.36f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.30f, h * 0.52f), Offset(w * 0.70f, h * 0.52f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.30f, h * 0.68f), Offset(w * 0.54f, h * 0.68f), sw, StrokeCap.Round)
    }
}

@Composable
private fun CopyGlyph(size: Dp = 20.dp, color: Color = LocalContentColor.current) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.10f
        val r = CornerRadius(w * 0.12f, w * 0.12f)
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.30f, h * 0.26f),
            size = Size(w * 0.56f, h * 0.62f),
            cornerRadius = r,
            style = Stroke(width = sw),
        )
        val back = Path().apply {
            moveTo(w * 0.64f, h * 0.22f)
            lineTo(w * 0.64f, h * 0.18f)
            quadraticTo(w * 0.64f, h * 0.12f, w * 0.56f, h * 0.12f)
            lineTo(w * 0.22f, h * 0.12f)
            quadraticTo(w * 0.14f, h * 0.12f, w * 0.14f, h * 0.20f)
            lineTo(w * 0.14f, h * 0.66f)
            quadraticTo(w * 0.14f, h * 0.74f, w * 0.22f, h * 0.74f)
            lineTo(w * 0.26f, h * 0.74f)
        }
        drawPath(back, color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun LinkGlyph(size: Dp = 20.dp, color: Color = LocalContentColor.current) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.105f
        val st = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val leftLoop = Path().apply {
            moveTo(w * 0.44f, h * 0.34f)
            lineTo(w * 0.30f, h * 0.34f)
            cubicTo(w * 0.14f, h * 0.34f, w * 0.14f, h * 0.66f, w * 0.30f, h * 0.66f)
            lineTo(w * 0.44f, h * 0.66f)
        }
        val rightLoop = Path().apply {
            moveTo(w * 0.56f, h * 0.34f)
            lineTo(w * 0.70f, h * 0.34f)
            cubicTo(w * 0.86f, h * 0.34f, w * 0.86f, h * 0.66f, w * 0.70f, h * 0.66f)
            lineTo(w * 0.56f, h * 0.66f)
        }
        drawPath(leftLoop, color, style = st)
        drawPath(rightLoop, color, style = st)
        drawLine(color, Offset(w * 0.36f, h * 0.50f), Offset(w * 0.64f, h * 0.50f), sw, StrokeCap.Round)
    }
}

@Composable
private fun SendGlyph(size: Dp = 22.dp, color: Color = LocalContentColor.current) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.105f
        val st = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.64f), Offset(w * 0.5f, h * 0.16f), strokeWidth = stroke, cap = StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.27f, h * 0.39f)
            lineTo(w * 0.50f, h * 0.16f)
            lineTo(w * 0.73f, h * 0.39f)
        }
        drawPath(head, color, style = st)
        val tray = Path().apply {
            moveTo(w * 0.18f, h * 0.64f)
            lineTo(w * 0.18f, h * 0.78f)
            quadraticTo(w * 0.18f, h * 0.84f, w * 0.25f, h * 0.84f)
            lineTo(w * 0.75f, h * 0.84f)
            quadraticTo(w * 0.82f, h * 0.84f, w * 0.82f, h * 0.78f)
            lineTo(w * 0.82f, h * 0.64f)
        }
        drawPath(tray, color, style = st)
    }
}

@Composable
private fun ReceiveGlyph(size: Dp = 22.dp, color: Color = LocalContentColor.current) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.105f
        val st = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.16f), Offset(w * 0.5f, h * 0.62f), strokeWidth = stroke, cap = StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.27f, h * 0.40f)
            lineTo(w * 0.50f, h * 0.63f)
            lineTo(w * 0.73f, h * 0.40f)
        }
        drawPath(head, color, style = st)
        val tray = Path().apply {
            moveTo(w * 0.18f, h * 0.64f)
            lineTo(w * 0.18f, h * 0.78f)
            quadraticTo(w * 0.18f, h * 0.84f, w * 0.25f, h * 0.84f)
            lineTo(w * 0.75f, h * 0.84f)
            quadraticTo(w * 0.82f, h * 0.84f, w * 0.82f, h * 0.78f)
            lineTo(w * 0.82f, h * 0.64f)
        }
        drawPath(tray, color, style = st)
    }
}

@Composable
private fun FolderGlyph(size: Dp = 22.dp, color: Color = LocalContentColor.current) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.12f, h * 0.26f)
            quadraticTo(w * 0.12f, h * 0.18f, w * 0.20f, h * 0.18f)
            lineTo(w * 0.40f, h * 0.18f)
            quadraticTo(w * 0.44f, h * 0.18f, w * 0.47f, h * 0.22f)
            lineTo(w * 0.52f, h * 0.28f)
            lineTo(w * 0.80f, h * 0.28f)
            quadraticTo(w * 0.88f, h * 0.28f, w * 0.88f, h * 0.36f)
            lineTo(w * 0.88f, h * 0.74f)
            quadraticTo(w * 0.88f, h * 0.82f, w * 0.80f, h * 0.82f)
            lineTo(w * 0.20f, h * 0.82f)
            quadraticTo(w * 0.12f, h * 0.82f, w * 0.12f, h * 0.74f)
            close()
        }
        drawPath(path, color)
    }
}
