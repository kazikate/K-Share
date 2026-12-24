@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal data class TvMediaItem(
    val uri: Uri,
    val name: String,
    val isVideo: Boolean,
)

internal fun isImageFile(name: String): Boolean {
    val l = name.lowercase(Locale.ROOT)
    return l.endsWith(".jpg") || l.endsWith(".jpeg") || l.endsWith(".png") ||
        l.endsWith(".webp") || l.endsWith(".bmp") || l.endsWith(".heic") || l.endsWith(".gif")
}

internal fun isVideoFile(name: String): Boolean {
    val l = name.lowercase(Locale.ROOT)
    return l.endsWith(".mp4") || l.endsWith(".mkv") || l.endsWith(".webm") ||
        l.endsWith(".mov") || l.endsWith(".avi") || l.endsWith(".m4v") || l.endsWith(".3gp")
}

@Composable
internal fun TvMediaViewerOverlay(
    items: List<TvMediaItem>,
    initialIndex: Int,
    onShare: (Uri) -> Unit,
    onDismiss: () -> Unit,
) {
    if (items.isEmpty()) {
        onDismiss()
        return
    }
    var currentIndex by remember(items, initialIndex) {
        mutableIntStateOf(initialIndex.coerceIn(0, items.lastIndex))
    }
    val item = items[currentIndex]
    val hasPrev = currentIndex > 0
    val hasNext = currentIndex < items.lastIndex

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (item.isVideo) {
            TvVideoPlayerContent(
                item = item,
                hasPrev = hasPrev,
                hasNext = hasNext,
                onPrev = { if (hasPrev) currentIndex-- },
                onNext = { if (hasNext) currentIndex++ },
                onShare = { onShare(item.uri) },
                onDismiss = onDismiss,
            )
        } else {
            TvImageViewerContent(
                item = item,
                indexLabel = "${currentIndex + 1} / ${items.size}",
                hasPrev = hasPrev,
                hasNext = hasNext,
                onPrev = { if (hasPrev) currentIndex-- },
                onNext = { if (hasNext) currentIndex++ },
                onShare = { onShare(item.uri) },
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
private fun TvVideoPlayerContent(
    item: TvMediaItem,
    hasPrev: Boolean,
    hasNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme

    var videoViewRef by remember(item.uri) { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember(item.uri) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(item.uri) { mutableStateOf(true) }
    var durationMs by remember(item.uri) { mutableIntStateOf(0) }
    var positionMs by remember(item.uri) { mutableIntStateOf(0) }
    var pendingSeekMs by remember(item.uri) { mutableStateOf<Int?>(null) }
    var seekFocused by remember(item.uri) { mutableStateOf(false) }
    var playbackSpeed by remember(item.uri) { mutableFloatStateOf(1.0f) }
    var showMoreMenu by remember(item.uri) { mutableStateOf(false) }

    val playPauseFocus = remember { FocusRequester() }

    BackHandler {
        if (showMoreMenu) showMoreMenu = false else onDismiss()
    }

    LaunchedEffect(item.uri) {
        runCatching { playPauseFocus.requestFocus() }
    }

    // 33ms pürüzsüz güncelleme (tak tak atlamayı önler)
    LaunchedEffect(item.uri, videoViewRef) {
        while (true) {
            val vv = videoViewRef
            if (vv != null) {
                val dur = vv.duration.coerceAtLeast(0)
                val pos = vv.currentPosition.coerceAtLeast(0)
                if (dur > 0) durationMs = dur
                positionMs = pos
                playing = vv.isPlaying
            }
            delay(33L)
        }
    }

    fun applySpeed(speed: Float) {
        playbackSpeed = speed
        runCatching {
            val mp = mediaPlayerRef ?: return
            val params = mp.playbackParams
            params.speed = speed
            mp.playbackParams = params
            if (!playing) mp.pause()
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { context ->
                VideoView(context).apply {
                    setVideoURI(item.uri)
                    setOnPreparedListener { mp ->
                        mediaPlayerRef = mp
                        mp.isLooping = false
                        durationMs = mp.duration.coerceAtLeast(0)
                        start()
                        playing = true
                    }
                    setOnCompletionListener {
                        playing = false
                    }
                    videoViewRef = this
                }
            },
            update = { vv ->
                if (vv.tag != item.uri) {
                    vv.tag = item.uri
                    vv.setVideoURI(item.uri)
                    vv.start()
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Alt Gradient Dim + Kontroller
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)),
                    ),
                )
                .padding(horizontal = 28.dp, vertical = 20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Üst Bilgi Satırı
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    val displayPos = pendingSeekMs ?: positionMs
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (pendingSeekMs != null) {
                            Surface(shape = CircleShape, color = scheme.primary) {
                                Text(
                                    text = tvUiTr("Atlamak için OK", "Press OK to seek"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                )
                            }
                        }
                        if (playbackSpeed != 1.0f) {
                            Surface(shape = CircleShape, color = scheme.secondaryContainer) {
                                Text(
                                    text = "${playbackSpeed}x",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        Text(
                            text = "${formatMediaTime(displayPos)} / ${formatMediaTime(durationMs)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                            color = Color.White.copy(alpha = 0.9f),
                        )
                    }
                }

                // Pürüzsüz + Odaklanınca Kalın (Bold) M3 Seekbar
                TvExpressiveSeekBar(
                    positionMs = positionMs,
                    pendingSeekMs = pendingSeekMs,
                    durationMs = durationMs,
                    playing = playing,
                    focused = seekFocused,
                    onFocusChange = { f ->
                        seekFocused = f
                        if (!f) pendingSeekMs = null
                    },
                    onStepLeft = {
                        val base = pendingSeekMs ?: positionMs
                        pendingSeekMs = (base - 10_000).coerceAtLeast(0)
                    },
                    onStepRight = {
                        val base = pendingSeekMs ?: positionMs
                        pendingSeekMs = (base + 10_000).coerceAtMost(durationMs)
                    },
                    onCommitSeek = {
                        val target = pendingSeekMs
                        if (target != null) {
                            videoViewRef?.seekTo(target)
                            positionMs = target
                            pendingSeekMs = null
                        }
                    },
                )

                // Alt Kontrol Çubuğu: Önceki - Play/Pause (yazısız) - Sonraki | Sağda 3 Nokta
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TvIconCircleButton(
                        containerColor = scheme.surfaceContainerHigh,
                        focusedContainerColor = scheme.primaryContainer,
                        contentColor = if (hasPrev) scheme.onSurface else scheme.onSurface.copy(alpha = 0.35f),
                        enabled = hasPrev,
                        onClick = onPrev,
                    ) { c -> TvPrevGlyph(20.dp, c) }

                    TvIconCircleButton(
                        containerColor = scheme.primary,
                        focusedContainerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                        size = 54.dp,
                        modifier = Modifier.focusRequester(playPauseFocus),
                        onClick = {
                            val vv = videoViewRef ?: return@TvIconCircleButton
                            if (vv.isPlaying) {
                                vv.pause()
                                playing = false
                            } else {
                                vv.start()
                                playing = true
                            }
                        },
                    ) { c ->
                        if (playing) TvPauseGlyph(24.dp, c) else TvPlayGlyph(24.dp, c)
                    }

                    TvIconCircleButton(
                        containerColor = scheme.surfaceContainerHigh,
                        focusedContainerColor = scheme.primaryContainer,
                        contentColor = if (hasNext) scheme.onSurface else scheme.onSurface.copy(alpha = 0.35f),
                        enabled = hasNext,
                        onClick = onNext,
                    ) { c -> TvNextGlyph(20.dp, c) }

                    Spacer(Modifier.weight(1f))

                    TvIconCircleButton(
                        containerColor = if (showMoreMenu) scheme.primaryContainer else scheme.surfaceContainerHigh,
                        focusedContainerColor = scheme.primaryContainer,
                        contentColor = if (showMoreMenu) scheme.onPrimaryContainer else scheme.onSurface,
                        onClick = { showMoreMenu = !showMoreMenu },
                    ) { c ->
                        Icon(Icons.Filled.MoreVert, contentDescription = null, tint = c, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }

        // 3 Nokta Menüsü (Paylaş + Oynatma Hızı)
        AnimatedVisibility(
            visible = showMoreMenu,
            enter = fadeIn(motion.defaultEffectsSpec()) + scaleIn(spring(dampingRatio = 0.76f, stiffness = 380f), initialScale = 0.9f),
            exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 28.dp, bottom = 92.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerHigh,
                tonalElevation = 8.dp,
                modifier = Modifier.width(300.dp),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TvActionPill(
                        label = tvUiTr("K-Share ile Paylaş", "Share via K-Share"),
                        icon = Icons.Filled.Share,
                        containerColor = scheme.primaryContainer,
                        contentColor = scheme.onPrimaryContainer,
                        onClick = {
                            showMoreMenu = false
                            onShare()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = tvUiTr("Oynatma Hızı", "Playback Speed"),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                            val sel = playbackSpeed == spd
                            TvActionPill(
                                label = if (spd == 1.0f) "1x" else "${spd}x",
                                containerColor = if (sel) scheme.primary else scheme.surfaceContainerHighest,
                                contentColor = if (sel) scheme.onPrimary else scheme.onSurface,
                                onClick = { applySpeed(spd) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvExpressiveSeekBar(
    positionMs: Int,
    pendingSeekMs: Int?,
    durationMs: Int,
    playing: Boolean,
    focused: Boolean,
    onFocusChange: (Boolean) -> Unit,
    onStepLeft: () -> Unit,
    onStepRight: () -> Unit,
    onCommitSeek: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val rawFraction = if (durationMs > 0) {
        ((pendingSeekMs ?: positionMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    // Video uzunluğuna göre yumuşatma süresi
    val animDuration = when {
        pendingSeekMs != null -> 90
        durationMs in 1..20_000 -> 45
        else -> 80
    }
    val smoothFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = tween(durationMillis = animDuration),
        label = "smoothSeek",
    )

    val trackHeight by animateDpAsState(
        targetValue = if (focused) 14.dp else 5.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "seekHeight",
    )

    val wavePhase = remember(positionMs) { (positionMs / 220f) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .onFocusChanged { onFocusChange(it.isFocused) }
            .onPreviewKeyEvent { ev ->
                if (!focused || ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.DirectionLeft -> {
                        onStepLeft()
                        true
                    }
                    Key.DirectionRight -> {
                        onStepRight()
                        true
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (pendingSeekMs != null) {
                            onCommitSeek()
                            true
                        } else false
                    }
                    else -> false
                }
            }
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        val activeColor = scheme.primary
        val trackColor = Color.White.copy(alpha = if (focused) 0.30f else 0.22f)
        val handleColor = Color.White

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight.coerceAtLeast(5.dp)),
        ) {
            val h = size.height
            val w = size.width
            val cy = h / 2f
            val r = CornerRadius(h / 2f, h / 2f)
            val activeW = (w * smoothFraction).coerceIn(0f, w)

            if (focused) {
                // Bold Material 3 çubuk tasarımı
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(0f, 0f),
                    size = Size(w, h),
                    cornerRadius = r,
                )
                if (activeW > 0f) {
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(0f, 0f),
                        size = Size(activeW, h),
                        cornerRadius = r,
                    )
                }
                // Parlak dikey pill tutamaç
                val pillW = 6.dp.toPx()
                val pillH = h + 8.dp.toPx()
                val px = (activeW - pillW / 2f).coerceIn(0f, w - pillW)
                drawRoundRect(
                    color = handleColor,
                    topLeft = Offset(px, cy - pillH / 2f),
                    size = Size(pillW, pillH),
                    cornerRadius = CornerRadius(pillW / 2f, pillW / 2f),
                )
            } else {
                // Odaksızken zarif M3 dalgalı/akıcı çizgi
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(0f, cy - h / 2f),
                    size = Size(w, h),
                    cornerRadius = r,
                )
                if (activeW > 2f) {
                    val path = Path()
                    val step = 6f
                    val amp = if (playing) 2.5.dp.toPx() else 0f
                    var x = 0f
                    path.moveTo(0f, cy)
                    while (x <= activeW) {
                        val y = cy + sin((x / 24f) + wavePhase) * amp
                        path.lineTo(x, y)
                        x += step
                    }
                    drawPath(
                        path = path,
                        color = activeColor,
                        style = Stroke(width = h, cap = StrokeCap.Round),
                    )
                }
                drawCircle(
                    color = handleColor,
                    radius = h * 0.9f,
                    center = Offset(activeW.coerceIn(h, w - h), cy),
                )
            }
        }
    }
}

@Composable
private fun TvImageViewerContent(
    item: TvMediaItem,
    indexLabel: String,
    hasPrev: Boolean,
    hasNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme

    var bitmap by remember(item.uri) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(item.uri) { mutableStateOf(false) }
    var rotationDeg by remember(item.uri) { mutableFloatStateOf(0f) }
    var zoomed by remember(item.uri) { mutableStateOf(false) }
    var showInfo by remember(item.uri) { mutableStateOf(false) }
    val firstFocus = remember { FocusRequester() }

    val animRotation by animateFloatAsState(
        targetValue = rotationDeg,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "imgRot",
    )
    val animScale by animateFloatAsState(
        targetValue = if (zoomed) 1.65f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "imgZoom",
    )

    BackHandler {
        if (zoomed) zoomed = false else onDismiss()
    }

    LaunchedEffect(item.uri) {
        runCatching { firstFocus.requestFocus() }
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                ctx.contentResolver.openInputStream(item.uri)?.use { ins ->
                    BitmapFactory.decodeStream(ins)?.asImageBitmap()
                }
            }.getOrNull()
        }
        bitmap = loaded
        failed = loaded == null
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            bitmap != null -> {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = animRotation
                            scaleX = animScale
                            scaleY = animScale
                        },
                )
            }
            failed -> {
                Surface(shape = RoundedCornerShape(24.dp), color = scheme.errorContainer) {
                    Text(
                        text = tvUiTr("Görsel açılamadı.", "Could not load image."),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onErrorContainer,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
            else -> LoadingIndicator(Modifier.size(64.dp))
        }

        // Üst Bilgi Kartı (İsteğe bağlı)
        AnimatedVisibility(
            visible = showInfo,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 20.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = scheme.surfaceContainerHigh.copy(alpha = 0.9f),
            ) {
                val resText = bitmap?.let { "${it.width}×${it.height}" }.orEmpty()
                Text(
                    text = "${item.name} · $indexLabel" + if (resText.isNotEmpty()) " · $resText" else "",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }
        }

        // Alt M3 Expressive Floating Dock (Kapatma butonu yok; Geri tuşuyla çıkılır)
        Surface(
            shape = CircleShape,
            color = scheme.surfaceContainerHigh.copy(alpha = 0.88f),
            tonalElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TvIconCircleButton(
                    containerColor = scheme.surfaceContainerHighest,
                    focusedContainerColor = scheme.primaryContainer,
                    contentColor = if (hasPrev) scheme.onSurface else scheme.onSurface.copy(alpha = 0.35f),
                    enabled = hasPrev,
                    onClick = onPrev,
                ) { c -> TvPrevGlyph(18.dp, c) }

                TvActionPill(
                    label = tvUiTr("Döndür", "Rotate"),
                    icon = Icons.Filled.Refresh,
                    containerColor = scheme.surfaceContainerHighest,
                    contentColor = scheme.onSurface,
                    onClick = { rotationDeg += 90f },
                )

                TvActionPill(
                    label = if (zoomed) tvUiTr("Sığdır", "Fit") else tvUiTr("Yakınlaştır", "Zoom"),
                    containerColor = if (zoomed) scheme.primary else scheme.surfaceContainerHighest,
                    contentColor = if (zoomed) scheme.onPrimary else scheme.onSurface,
                    onClick = { zoomed = !zoomed },
                )

                TvActionPill(
                    label = tvUiTr("Paylaş", "Share"),
                    icon = Icons.Filled.Share,
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                    onClick = onShare,
                    modifier = Modifier.focusRequester(firstFocus),
                )

                TvIconCircleButton(
                    containerColor = if (showInfo) scheme.primary else scheme.surfaceContainerHighest,
                    focusedContainerColor = scheme.primaryContainer,
                    contentColor = if (showInfo) scheme.onPrimary else scheme.onSurface,
                    onClick = { showInfo = !showInfo },
                ) { c -> Icon(Icons.Filled.Info, contentDescription = null, tint = c, modifier = Modifier.size(18.dp)) }

                TvIconCircleButton(
                    containerColor = scheme.surfaceContainerHighest,
                    focusedContainerColor = scheme.primaryContainer,
                    contentColor = if (hasNext) scheme.onSurface else scheme.onSurface.copy(alpha = 0.35f),
                    enabled = hasNext,
                    onClick = onNext,
                ) { c -> TvNextGlyph(18.dp, c) }
            }
        }
    }
}

@Composable
private fun TvIconCircleButton(
    containerColor: Color,
    focusedContainerColor: Color,
    contentColor: Color,
    size: Dp = 44.dp,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    glyph: @Composable (Color) -> Unit,
) {
    TvFocusableCard(
        onClick = { if (enabled) onClick() },
        shape = CircleShape,
        containerColor = containerColor,
        focusedContainerColor = focusedContainerColor,
        modifier = modifier.size(size),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            glyph(contentColor)
        }
    }
}

@Composable
private fun TvPlayGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.26f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.50f)
            lineTo(w * 0.26f, h * 0.84f)
            close()
        }
        drawPath(p, color)
    }
}

@Composable
private fun TvPauseGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val barW = w * 0.22f
        val r = CornerRadius(barW / 2f, barW / 2f)
        drawRoundRect(color, Offset(w * 0.22f, h * 0.18f), Size(barW, h * 0.64f), r)
        drawRoundRect(color, Offset(w * 0.56f, h * 0.18f), Size(barW, h * 0.64f), r)
    }
}

@Composable
private fun TvPrevGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRoundRect(color, Offset(w * 0.18f, h * 0.22f), Size(w * 0.12f, h * 0.56f), CornerRadius(w * 0.06f, w * 0.06f))
        val p = Path().apply {
            moveTo(w * 0.82f, h * 0.22f)
            lineTo(w * 0.36f, h * 0.50f)
            lineTo(w * 0.82f, h * 0.78f)
            close()
        }
        drawPath(p, color)
    }
}

@Composable
private fun TvNextGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRoundRect(color, Offset(w * 0.70f, h * 0.22f), Size(w * 0.12f, h * 0.56f), CornerRadius(w * 0.06f, w * 0.06f))
        val p = Path().apply {
            moveTo(w * 0.18f, h * 0.22f)
            lineTo(w * 0.64f, h * 0.50f)
            lineTo(w * 0.18f, h * 0.78f)
            close()
        }
        drawPath(p, color)
    }
}

private fun formatMediaTime(ms: Int): String {
    val sec = (ms / 1000).coerceAtLeast(0)
    val m = sec / 60
    val s = sec % 60
    return String.format(Locale.US, "%02d:%02d", m, s)
}
