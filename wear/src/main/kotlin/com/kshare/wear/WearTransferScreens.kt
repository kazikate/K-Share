package com.kshare.wear

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.kshare.core.FileActions
import com.kshare.core.FileBrowser
import com.kshare.core.FileStore
import com.kshare.core.IncomingRequest
import com.kshare.core.InstallSource
import com.kshare.core.Peer
import com.kshare.core.ShareState
import com.kshare.core.Stage
import com.kshare.core.Thumbs
import com.kshare.core.TransferItem
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PeersScreen(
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
        delay(20_000)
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
            val singlePeer = chosen ?: state.peers.firstOrNull()
            WearPeerStage(
                phase = phase,
                peerName = singlePeer?.name,
                isWatch = singlePeer?.isWatch == true,
                isTv = singlePeer?.isTv == true,
                isDesktop = singlePeer?.isDesktop == true,
                progress = state.overall,
                slow = state.isSlow && phase == WPhase.Sending,
                error = state.error,
                verificationCode = state.outgoingCode,
                onQr = onQr,
                onTap = { singlePeer?.let { chosen = it; onPick(it) } },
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
                when {
                    peer.isWatch -> PeerWatchGlyph(74.dp, scheme.onPrimaryContainer, scheme.primaryContainer)
                    peer.isTv -> WearTvGlyph(56.dp, scheme.onPrimaryContainer, scheme.primaryContainer)
                    peer.isDesktop -> WearDesktopGlyph(58.dp, scheme.onPrimaryContainer, scheme.primaryContainer)
                    else -> WearPixelPhoneGlyph(68.dp, scheme.onPrimaryContainer, scheme.primaryContainer)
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
internal fun WearPixelPhoneGlyph(glyphSize: Dp, color: Color, bg: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val s = size.minDimension
        val bodyH = s * 0.90f
        val bodyW = bodyH * 0.52f
        val left = (size.width - bodyW) / 2f
        val top = (size.height - bodyH) / 2f
        val bodyRadius = CornerRadius(bodyW * 0.20f)

        val bodyBrush = Brush.verticalGradient(
            0f to color,
            0.48f to color.copy(alpha = 0.86f).compositeOver(bg),
            1f to color.copy(alpha = 0.42f).compositeOver(bg),
            startY = top,
            endY = top + bodyH,
        )
        drawRoundRect(
            brush = bodyBrush,
            topLeft = Offset(left, top),
            size = Size(bodyW, bodyH),
            cornerRadius = bodyRadius,
        )

        val visorW = bodyW * 0.80f
        val visorH = bodyH * 0.165f
        val visorLeft = left + (bodyW - visorW) / 2f
        val visorTop = top + bodyH * 0.105f
        val visorColor = color.copy(alpha = 0.18f).compositeOver(bg)
        drawRoundRect(
            color = visorColor,
            topLeft = Offset(visorLeft, visorTop),
            size = Size(visorW, visorH),
            cornerRadius = CornerRadius(visorH / 2f),
        )
    }
}

@Composable
internal fun WearTvGlyph(glyphSize: Dp, color: Color, bg: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val s = size.minDimension
        val screenW = s
        val screenH = s * 0.646f
        val legStroke = s * 0.072f
        val legDrop = s * 0.090f
        val totalH = screenH + legDrop + legStroke * 0.5f

        val left = (size.width - screenW) / 2f
        val top = (size.height - totalH) / 2f + s * 0.015f
        val outerR = CornerRadius(s * 0.120f)

        val legStartY = top + screenH - s * 0.025f
        val legEndY = top + screenH + legDrop
        val legBrush = Brush.verticalGradient(
            0f to color.copy(alpha = 0.52f).compositeOver(bg),
            1f to color.copy(alpha = 0.86f).compositeOver(bg),
            startY = top + screenH,
            endY = legEndY + legStroke * 0.5f,
        )
        drawLine(
            brush = legBrush,
            start = Offset(left + screenW * 0.221f, legStartY),
            end = Offset(left + screenW * 0.144f, legEndY),
            strokeWidth = legStroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            brush = legBrush,
            start = Offset(left + screenW * 0.779f, legStartY),
            end = Offset(left + screenW * 0.856f, legEndY),
            strokeWidth = legStroke,
            cap = StrokeCap.Round,
        )

        val frameBrush = Brush.verticalGradient(
            0f to color,
            0.55f to color.copy(alpha = 0.88f).compositeOver(bg),
            1f to color.copy(alpha = 0.68f).compositeOver(bg),
            startY = top,
            endY = top + screenH,
        )
        drawRoundRect(
            brush = frameBrush,
            topLeft = Offset(left, top),
            size = Size(screenW, screenH),
            cornerRadius = outerR,
        )

        val bezel = s * 0.084f
        val inL = left + bezel
        val inT = top + bezel
        val inW = screenW - bezel * 2f
        val inH = screenH - bezel * 2f
        val inR = CornerRadius(s * 0.042f)

        val isDarkContainer = color.luminance() > bg.luminance()
        val panelBg = if (isDarkContainer) {
            Color.Black.copy(alpha = 0.38f).compositeOver(bg)
        } else {
            color.copy(alpha = 0.22f).compositeOver(bg)
        }
        val glowTint = if (isDarkContainer) color else bg

        drawRoundRect(
            color = panelBg,
            topLeft = Offset(inL, inT),
            size = Size(inW, inH),
            cornerRadius = inR,
        )

        clipPath(Path().apply { addRoundRect(RoundRect(inL, inT, inL + inW, inT + inH, inR)) }) {
            val glowCenter = Offset(inL + inW * 0.50f, inT + inH * 0.98f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glowTint.copy(alpha = 0.56f),
                        glowTint.copy(alpha = 0.22f),
                        glowTint.copy(alpha = 0f),
                    ),
                    center = glowCenter,
                    radius = inW * 0.62f,
                ),
                radius = inW * 0.62f,
                center = glowCenter,
            )
        }
    }
}

@Composable
internal fun WearDesktopGlyph(glyphSize: Dp, color: Color, bg: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val s = size.minDimension
        val cx = size.width / 2f
        val screenW = s
        val screenH = s * 0.60f
        val neckW = s * 0.14f
        val neckH = s * 0.14f
        val baseW = s * 0.46f
        val baseH = s * 0.085f
        val totalH = screenH + neckH + baseH

        val left = cx - screenW / 2f
        val top = (size.height - totalH) / 2f
        val outerR = CornerRadius(s * 0.115f)

        val neckBrush = Brush.verticalGradient(
            0f to color.copy(alpha = 0.48f).compositeOver(bg),
            1f to color.copy(alpha = 0.85f).compositeOver(bg),
            startY = top + screenH,
            endY = top + screenH + neckH,
        )
        drawRoundRect(
            brush = neckBrush,
            topLeft = Offset(cx - neckW / 2f, top + screenH - s * 0.02f),
            size = Size(neckW, neckH + s * 0.04f),
            cornerRadius = CornerRadius(s * 0.03f),
        )

        drawRoundRect(
            color = color.copy(alpha = 0.88f),
            topLeft = Offset(cx - baseW / 2f, top + screenH + neckH),
            size = Size(baseW, baseH),
            cornerRadius = CornerRadius(baseH / 2f),
        )

        val frameBrush = Brush.verticalGradient(
            0f to color,
            0.55f to color.copy(alpha = 0.88f).compositeOver(bg),
            1f to color.copy(alpha = 0.70f).compositeOver(bg),
            startY = top,
            endY = top + screenH,
        )
        drawRoundRect(
            brush = frameBrush,
            topLeft = Offset(left, top),
            size = Size(screenW, screenH),
            cornerRadius = outerR,
        )

        val bezel = s * 0.075f
        val chin = s * 0.115f
        val inL = left + bezel
        val inT = top + bezel
        val inW = screenW - bezel * 2f
        val inH = screenH - bezel - chin
        val inR = CornerRadius(s * 0.040f)

        val isDarkContainer = color.luminance() > bg.luminance()
        val panelBg = if (isDarkContainer) {
            Color.Black.copy(alpha = 0.38f).compositeOver(bg)
        } else {
            color.copy(alpha = 0.22f).compositeOver(bg)
        }
        val glowTint = if (isDarkContainer) color else bg

        drawRoundRect(
            color = panelBg,
            topLeft = Offset(inL, inT),
            size = Size(inW, inH),
            cornerRadius = inR,
        )

        clipPath(Path().apply { addRoundRect(RoundRect(inL, inT, inL + inW, inT + inH, inR)) }) {
            val glowCenter = Offset(inL + inW * 0.50f, inT + inH * 0.96f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glowTint.copy(alpha = 0.54f),
                        glowTint.copy(alpha = 0.20f),
                        glowTint.copy(alpha = 0f),
                    ),
                    center = glowCenter,
                    radius = inW * 0.60f,
                ),
                radius = inW * 0.60f,
                center = glowCenter,
            )
        }

        drawCircle(
            color = panelBg,
            radius = s * 0.022f,
            center = Offset(cx, top + screenH - chin * 0.5f),
        )
    }
}

@Composable
internal fun ReceiveScreen(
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
                val savedFile = if (t.sending) {
                    rawUri?.takeIf { it.scheme == "file" }?.path?.let { File(it) }?.takeIf { it.exists() }
                } else {
                    resolveReceivedFile(ctx, rawUri, t.name)
                }
                val parsedUri = if (t.sending) rawUri?.takeIf { it.scheme != "file" } else rawUri
                when {
                    FileActions.isInstallable(t.name) -> {
                        if (savedFile != null) {
                            onInstall(InstallSource(name = savedFile.name, file = savedFile))
                        } else if (parsedUri != null) {
                            onInstall(InstallSource(name = t.name, uri = parsedUri))
                        }
                    }
                    isWearTextFile(t.name) -> {
                        if (savedFile != null) {
                            onPreviewText(WearTextSource(name = savedFile.name, file = savedFile))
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
    val state = if (rawState.transfers.any { !it.finished } && rawState.stage != Stage.Transferring) {
        rawState.copy(
            transfers = rawState.transfers.map {
                val landed = if (it.sending) {
                    rawState.stage == Stage.Done
                } else {
                    it.total > 0 && resolveReceivedFile(ctx, it.uri?.let(Uri::parse), it.name) != null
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

private fun resolveReceivedFile(ctx: Context, rawUri: Uri?, fallbackName: String): File? {
    if (rawUri != null) {
        if (rawUri.scheme == "file") {
            val f = rawUri.path?.let { File(it) }
            if (f != null && f.exists() && f.length() > 0L) return f
        } else if (rawUri.scheme == "content") {
            runCatching {
                ctx.contentResolver.query(
                    rawUri,
                    arrayOf(
                        MediaStore.MediaColumns.DISPLAY_NAME,
                        MediaStore.MediaColumns.RELATIVE_PATH,
                    ),
                    null,
                    null,
                    null,
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val nameIdx = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                        val pathIdx = c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                        val actualName = if (nameIdx >= 0) c.getString(nameIdx) else null
                        val relPath = if (pathIdx >= 0) c.getString(pathIdx) else null
                        if (!actualName.isNullOrBlank()) {
                            val dir = relPath?.trim('/')?.ifEmpty { null } ?: "Download/K-Share"
                            val resolved = File(FileBrowser.root, "$dir/$actualName")
                            if (resolved.exists() && resolved.length() > 0L) return resolved
                        }
                    }
                }
            }
        }
    }
    return File(FileBrowser.root, "Download/K-Share/$fallbackName").takeIf { it.exists() && it.length() > 0L }
}
