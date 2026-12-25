@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalComposeUiApi::class)

package com.kshare.phone

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale
import kotlin.math.roundToInt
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
                currentIndex = currentIndex,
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
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme

    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(item.uri) { mutableStateOf(true) }
    var durationMs by remember(item.uri) { mutableIntStateOf(0) }
    var positionMs by remember(item.uri) { mutableIntStateOf(0) }
    var pendingSeekMs by remember(item.uri) { mutableStateOf<Int?>(null) }
    var previewFrame by remember(item.uri) { mutableStateOf<ImageBitmap?>(null) }
    var seekFocused by remember { mutableStateOf(false) }
    var playbackSpeed by remember(item.uri) { mutableFloatStateOf(1.0f) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    val hiddenRootFocus = remember { FocusRequester() }
    val prevFocus = remember { FocusRequester() }
    val playPauseFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    val moreFocus = remember { FocusRequester() }
    val seekFocus = remember { FocusRequester() }
    val menuShareFocus = remember { FocusRequester() }
    val speedFocuses = remember { List(5) { FocusRequester() } }
    val speeds = remember { listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f) }

    BackHandler {
        when {
            showMoreMenu -> showMoreMenu = false
            pendingSeekMs != null -> pendingSeekMs = null
            controlsVisible -> controlsVisible = false
            else -> onDismiss()
        }
    }

    LaunchedEffect(controlsVisible, interactionTick, playing, showMoreMenu, pendingSeekMs) {
        if (controlsVisible && playing && !showMoreMenu && pendingSeekMs == null) {
            delay(5_000L)
            controlsVisible = false
        }
    }

    LaunchedEffect(controlsVisible) {
        delay(50)
        if (controlsVisible) {
            runCatching { playPauseFocus.requestFocus() }
        } else {
            runCatching { hiddenRootFocus.requestFocus() }
        }
    }

    var hadMenuOpen by remember { mutableStateOf(false) }
    LaunchedEffect(showMoreMenu) {
        if (showMoreMenu) {
            hadMenuOpen = true
            delay(40)
            val activeIdx = speeds.indexOf(playbackSpeed).coerceAtLeast(1)
            runCatching { speedFocuses[activeIdx].requestFocus() }
        } else if (hadMenuOpen) {
            hadMenuOpen = false
            delay(40)
            runCatching { moreFocus.requestFocus() }
        }
    }

    LaunchedEffect(item.uri, pendingSeekMs) {
        val target = pendingSeekMs
        if (target == null) {
            previewFrame = null
            return@LaunchedEffect
        }
        delay(80)
        previewFrame = withContext(Dispatchers.IO) {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(ctx, item.uri)
                mmr.getFrameAtTime(target.toLong() * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?.asImageBitmap()
            } catch (_: Exception) {
                null
            } finally {
                runCatching { mmr.release() }
            }
        }
    }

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(hiddenRootFocus)
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown) {
                    interactionTick++
                    if (!controlsVisible && ev.key != Key.Back) {
                        controlsVisible = true
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
            .focusable(enabled = !controlsVisible),
    ) {
        AndroidView(
            factory = { context ->
                VideoView(context).apply {
                    tag = item.uri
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
                        controlsVisible = true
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

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(220)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.90f)),
                        ),
                    ),
            )
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = slideInVertically(
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 360f),
            ) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 380f),
            ) { it } + fadeOut(tween(200)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AnimatedVisibility(
                    visible = pendingSeekMs != null,
                    enter = fadeIn(tween(140)) + scaleIn(spring(dampingRatio = 0.78f, stiffness = 400f), initialScale = 0.88f),
                    exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.90f),
                ) {
                    val frac = if (durationMs > 0) ((pendingSeekMs ?: 0).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val cardW = 168.dp
                        val maxOffset = (maxWidth - cardW).coerceAtLeast(0.dp)
                        val offsetX = maxOffset * frac
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = scheme.surfaceContainerHigh,
                            border = BorderStroke(2.dp, scheme.primary),
                            shadowElevation = 8.dp,
                            modifier = Modifier
                                .offset(x = offsetX)
                                .width(cardW),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(94.dp)
                                        .background(Color.Black),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (previewFrame != null) {
                                        Image(
                                            bitmap = previewFrame!!,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        LoadingIndicator(Modifier.size(28.dp))
                                    }
                                }
                                Text(
                                    text = formatMediaTime(pendingSeekMs ?: 0),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurface,
                                    modifier = Modifier.padding(vertical = 5.dp),
                                )
                            }
                        }
                    }
                }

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

                TvM3SeekBarPill(
                    positionMs = positionMs,
                    pendingSeekMs = pendingSeekMs,
                    durationMs = durationMs,
                    focused = seekFocused,
                    enabled = !showMoreMenu,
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
                    onHideControls = {
                        pendingSeekMs = null
                        controlsVisible = false
                    },
                    modifier = Modifier
                        .focusRequester(seekFocus)
                        .focusProperties {
                            canFocus = !showMoreMenu
                            up = FocusRequester.Cancel
                            down = playPauseFocus
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                        },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TvIconCircleButton(
                        containerColor = scheme.surfaceContainerHigh,
                        focusedContainerColor = scheme.primaryContainer,
                        contentColor = if (hasPrev) scheme.onSurface else scheme.onSurface.copy(alpha = 0.35f),
                        modifier = Modifier
                            .focusRequester(prevFocus)
                            .focusProperties {
                                canFocus = !showMoreMenu
                                left = FocusRequester.Cancel
                                right = playPauseFocus
                                up = seekFocus
                                down = FocusRequester.Cancel
                            },
                        onClick = { if (hasPrev) onPrev() },
                    ) { c -> TvPrevGlyph(20.dp, c) }

                    TvIconCircleButton(
                        containerColor = scheme.primary,
                        focusedContainerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                        size = 54.dp,
                        modifier = Modifier
                            .focusRequester(playPauseFocus)
                            .focusProperties {
                                canFocus = !showMoreMenu
                                left = prevFocus
                                right = nextFocus
                                up = seekFocus
                                down = FocusRequester.Cancel
                            },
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
                        modifier = Modifier
                            .focusRequester(nextFocus)
                            .focusProperties {
                                canFocus = !showMoreMenu
                                left = playPauseFocus
                                right = moreFocus
                                up = seekFocus
                                down = FocusRequester.Cancel
                            },
                        onClick = { if (hasNext) onNext() },
                    ) { c -> TvNextGlyph(20.dp, c) }

                    Spacer(Modifier.weight(1f))

                    TvIconCircleButton(
                        containerColor = if (showMoreMenu) scheme.primaryContainer else scheme.surfaceContainerHigh,
                        focusedContainerColor = scheme.primaryContainer,
                        contentColor = if (showMoreMenu) scheme.onPrimaryContainer else scheme.onSurface,
                        modifier = Modifier
                            .focusRequester(moreFocus)
                            .focusProperties {
                                canFocus = !showMoreMenu
                                left = nextFocus
                                right = FocusRequester.Cancel
                                up = seekFocus
                                down = FocusRequester.Cancel
                            },
                        onClick = { showMoreMenu = !showMoreMenu },
                    ) { c ->
                        Icon(Icons.Filled.MoreVert, contentDescription = null, tint = c, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showMoreMenu && controlsVisible,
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
                modifier = Modifier.width(368.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(menuShareFocus)
                            .focusProperties {
                                up = FocusRequester.Cancel
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                                down = speedFocuses[speeds.indexOf(playbackSpeed).coerceAtLeast(1)]
                            },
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
                        speeds.forEachIndexed { idx, spd ->
                            val sel = playbackSpeed == spd
                            val label = when (spd) {
                                1.0f -> "1x"
                                2.0f -> "2x"
                                else -> "${spd}x"
                            }
                            TvFocusableCard(
                                onClick = { applySpeed(spd) },
                                shape = CircleShape,
                                containerColor = if (sel) scheme.primary else scheme.surfaceContainerHighest,
                                focusedContainerColor = if (sel) scheme.primary else scheme.primaryContainer,
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(speedFocuses[idx])
                                    .focusProperties {
                                        up = menuShareFocus
                                        down = FocusRequester.Cancel
                                        left = if (idx == 0) FocusRequester.Cancel else speedFocuses[idx - 1]
                                        right = if (idx == speeds.lastIndex) FocusRequester.Cancel else speedFocuses[idx + 1]
                                    },
                            ) { focused ->
                                val fg = when {
                                    sel -> scheme.onPrimary
                                    focused -> scheme.onPrimaryContainer
                                    else -> scheme.onSurface
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = fg,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvM3SeekBarPill(
    positionMs: Int,
    pendingSeekMs: Int?,
    durationMs: Int,
    focused: Boolean,
    enabled: Boolean,
    onFocusChange: (Boolean) -> Unit,
    onStepLeft: () -> Unit,
    onStepRight: () -> Unit,
    onCommitSeek: () -> Unit,
    onHideControls: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val rawFraction = if (durationMs > 0) {
        ((pendingSeekMs ?: positionMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val animDuration = when {
        pendingSeekMs != null -> 90
        durationMs in 1..20_000 -> 45
        else -> 80
    }
    val smoothFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = tween(durationMillis = animDuration),
        label = "m3SmoothSeek",
    )

    Surface(
        shape = CircleShape,
        color = if (focused) scheme.surfaceContainerHighest.copy(alpha = 0.92f) else scheme.surfaceContainerHigh.copy(alpha = 0.62f),
        border = if (focused) BorderStroke(2.5.dp, scheme.primary) else null,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { onFocusChange(it.isFocused) }
            .onPreviewKeyEvent { ev ->
                if (!focused || !enabled || ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.DirectionUp -> {
                        onHideControls()
                        true
                    }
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
            .focusable(enabled = enabled),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = focused,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
                label = "seekBarStyleSwitch",
            ) { isFocused ->
                if (isFocused) {
                    LinearProgressIndicator(
                        progress = { smoothFraction },
                        color = scheme.primary,
                        trackColor = scheme.onSurface.copy(alpha = 0.22f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(CircleShape),
                    )
                } else {
                    LinearWavyProgressIndicator(
                        progress = { smoothFraction },
                        color = scheme.primary,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun TvImageViewerContent(
    item: TvMediaItem,
    currentIndex: Int,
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

    var resText by remember(item.uri) { mutableStateOf("") }
    var rotationDeg by remember(item.uri) { mutableFloatStateOf(0f) }
    var zoomed by remember(item.uri) { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var dockVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    val hiddenRootFocus = remember { FocusRequester() }
    val prevFocus = remember { FocusRequester() }
    val rotateFocus = remember { FocusRequester() }
    val zoomFocus = remember { FocusRequester() }
    val shareFocus = remember { FocusRequester() }
    val infoFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }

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

    LaunchedEffect(dockVisible, interactionTick) {
        if (dockVisible) {
            delay(5_000L)
            dockVisible = false
        }
    }

    LaunchedEffect(dockVisible) {
        delay(50)
        if (dockVisible) {
            runCatching { shareFocus.requestFocus() }
        } else {
            runCatching { hiddenRootFocus.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(hiddenRootFocus)
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown) {
                    interactionTick++
                    if (!dockVisible && ev.key != Key.Back) {
                        dockVisible = true
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
            .focusable(enabled = !dockVisible),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = currentIndex to item,
            transitionSpec = {
                val forward = targetState.first >= initialState.first
                val slideSpec = spring<IntOffset>(dampingRatio = 0.84f, stiffness = 360f)
                if (forward) {
                    (slideInHorizontally(slideSpec) { it / 2 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(slideSpec) { -it / 2 } + fadeOut(tween(180)))
                } else {
                    (slideInHorizontally(slideSpec) { -it / 2 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(slideSpec) { it / 2 } + fadeOut(tween(180)))
                }
            },
            modifier = Modifier.fillMaxSize(),
            label = "tvImageSlide",
        ) { (_, pageItem) ->
            val pageState by produceState<Pair<ImageBitmap?, Boolean>>(
                initialValue = null to false,
                pageItem.uri,
            ) {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching {
                        ctx.contentResolver.openInputStream(pageItem.uri)?.use { ins ->
                            BitmapFactory.decodeStream(ins)?.asImageBitmap()
                        }
                    }.getOrNull()
                }
                value = loaded to (loaded == null)
            }

            val (pageBmp, pageFailed) = pageState
            LaunchedEffect(pageBmp, pageItem.uri, item.uri) {
                if (pageItem.uri == item.uri && pageBmp != null) {
                    resText = "${pageBmp.width}×${pageBmp.height}"
                }
            }

            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when {
                    pageBmp != null -> {
                        val isActivePage = pageItem.uri == item.uri
                        val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                        val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                        val bmpW = pageBmp.width.toFloat().coerceAtLeast(1f)
                        val bmpH = pageBmp.height.toFloat().coerceAtLeast(1f)
                        val isSideways = ((rotationDeg / 90f).roundToInt() and 1) != 0
                        val baseFit = minOf(boxW / bmpW, boxH / bmpH)
                        val rotFit = minOf(boxW / bmpH, boxH / bmpW)
                        val targetFitScale = if (isActivePage && isSideways && baseFit > 0f) {
                            rotFit / baseFit
                        } else {
                            1f
                        }
                        val animFitScale by animateFloatAsState(
                            targetValue = targetFitScale,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
                            label = "imgRotFitScale",
                        )

                        Image(
                            bitmap = pageBmp,
                            contentDescription = pageItem.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    rotationZ = if (isActivePage) animRotation else 0f
                                    val sc = if (isActivePage) animFitScale * animScale else 1f
                                    scaleX = sc
                                    scaleY = sc
                                },
                        )
                    }
                    pageFailed -> {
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
            }
        }

        AnimatedVisibility(
            visible = showInfo && dockVisible,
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

        AnimatedVisibility(
            visible = dockVisible,
            enter = slideInVertically(
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 360f),
            ) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 380f),
            ) { it } + fadeOut(tween(200)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 20.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = scheme.surfaceContainerHigh.copy(alpha = 0.88f),
                tonalElevation = 8.dp,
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
                        modifier = Modifier
                            .focusRequester(prevFocus)
                            .focusProperties {
                                left = FocusRequester.Cancel
                                right = rotateFocus
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            },
                        onClick = { if (hasPrev) onPrev() },
                    ) { c -> TvPrevGlyph(18.dp, c) }

                    TvActionPill(
                        label = tvUiTr("Döndür", "Rotate"),
                        icon = Icons.Filled.Refresh,
                        containerColor = scheme.surfaceContainerHighest,
                        contentColor = scheme.onSurface,
                        onClick = { rotationDeg += 90f },
                        modifier = Modifier
                            .focusRequester(rotateFocus)
                            .focusProperties {
                                left = prevFocus
                                right = zoomFocus
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            },
                    )

                    TvActionPill(
                        label = if (zoomed) tvUiTr("Sığdır", "Fit") else tvUiTr("Yakınlaştır", "Zoom"),
                        containerColor = if (zoomed) scheme.primary else scheme.surfaceContainerHighest,
                        contentColor = if (zoomed) scheme.onPrimary else scheme.onSurface,
                        onClick = { zoomed = !zoomed },
                        modifier = Modifier
                            .focusRequester(zoomFocus)
                            .focusProperties {
                                left = rotateFocus
                                right = shareFocus
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            },
                    )

                    TvActionPill(
                        label = tvUiTr("Paylaş", "Share"),
                        icon = Icons.Filled.Share,
                        containerColor = scheme.primaryContainer,
                        contentColor = scheme.onPrimaryContainer,
                        onClick = onShare,
                        modifier = Modifier
                            .focusRequester(shareFocus)
                            .focusProperties {
                                left = zoomFocus
                                right = infoFocus
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            },
                    )

                    TvIconCircleButton(
                        containerColor = if (showInfo) scheme.primary else scheme.surfaceContainerHighest,
                        focusedContainerColor = scheme.primaryContainer,
                        contentColor = if (showInfo) scheme.onPrimary else scheme.onSurface,
                        modifier = Modifier
                            .focusRequester(infoFocus)
                            .focusProperties {
                                left = shareFocus
                                right = nextFocus
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            },
                        onClick = { showInfo = !showInfo },
                    ) { c -> Icon(Icons.Filled.Info, contentDescription = null, tint = c, modifier = Modifier.size(18.dp)) }

                    TvIconCircleButton(
                        containerColor = scheme.surfaceContainerHighest,
                        focusedContainerColor = scheme.primaryContainer,
                        contentColor = if (hasNext) scheme.onSurface else scheme.onSurface.copy(alpha = 0.35f),
                        modifier = Modifier
                            .focusRequester(nextFocus)
                            .focusProperties {
                                left = infoFocus
                                right = FocusRequester.Cancel
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                            },
                        onClick = { if (hasNext) onNext() },
                    ) { c -> TvNextGlyph(18.dp, c) }
                }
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
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    glyph: @Composable (Color) -> Unit,
) {
    TvFocusableCard(
        onClick = onClick,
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
