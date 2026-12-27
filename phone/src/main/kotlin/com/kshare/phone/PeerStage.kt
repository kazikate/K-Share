@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kshare.core.Peer
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Phase { Searching, NotFound, Found, Connecting, Sending, Done }

private enum class BadgeMode { Idle, Connecting, Sending, Done }

private val BadgeSize = 176.dp
private val MultiBadgeSize = 100.dp
private val PeerLabelHeight = 28.dp
private val MaxTileWidth = 140.dp
private val TileGapX = 16.dp
private val TileGapY = 8.dp

private fun peerTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

@Composable
fun PeerStage(
    phase: Phase,
    peers: List<Peer>,
    chosen: Peer?,
    progress: Float,
    sentCount: Int,
    needsFiles: Boolean,
    error: String? = null,
    holdingError: Boolean = false,
    verificationCode: String? = null,
    onPeer: (Peer) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val prefs = remember(ctx) { ctx.applicationContext.getSharedPreferences("kshare", 0) }
    var seenTapHint by remember { mutableStateOf(prefs.getBoolean("seen_tap_to_send_hint", false)) }

    val spatialFloat = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val spatialDp = MaterialTheme.motionScheme.defaultSpatialSpec<Dp>()
    val spatialOffset = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val effectsFloat = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    val inTransfer = phase == Phase.Connecting || phase == Phase.Sending || phase == Phase.Done
    val focusedPeer = if (inTransfer || holdingError) chosen else null
    val focusedMode = when {
        phase == Phase.Connecting -> BadgeMode.Connecting
        phase == Phase.Sending -> BadgeMode.Sending
        phase == Phase.Done -> BadgeMode.Done
        else -> BadgeMode.Idle
    }

    var lastPeers by remember { mutableStateOf(peers) }
    if (peers.isNotEmpty()) lastPeers = peers

    val displayPeers = remember(peers, lastPeers, focusedPeer) {
        val base = if (peers.isNotEmpty()) peers else lastPeers
        when {
            focusedPeer == null -> base
            base.any { it.id == focusedPeer.id } -> base
            else -> base + focusedPeer
        }
    }

    val badgesNeeded = phase == Phase.Found || inTransfer
    var showBadges by remember { mutableStateOf(false) }
    LaunchedEffect(badgesNeeded) {
        if (badgesNeeded) {
            delay(260)
            showBadges = true
        } else {
            showBadges = false
        }
    }
    val notFound = phase == Phase.NotFound
    var showX by remember { mutableStateOf(false) }
    LaunchedEffect(notFound) {
        if (notFound) {
            delay(260)
            showX = true
        } else {
            showX = false
        }
    }

    val targetBoxHeight = when {
        phase == Phase.Searching -> 250.dp
        phase == Phase.NotFound -> 190.dp
        focusedPeer != null -> 250.dp
        phase == Phase.Found && displayPeers.size >= 2 -> {
            val rows = (displayPeers.size + 1) / 2
            val gridH = (MultiBadgeSize + PeerLabelHeight) * rows + TileGapY * (rows - 1)
            maxOf(250.dp, gridH)
        }
        else -> 250.dp
    }
    val boxHeight by animateDpAsState(
        targetValue = targetBoxHeight,
        animationSpec = spatialDp,
        label = "stageHeight",
    )

    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.fillMaxWidth().height(boxHeight), contentAlignment = Alignment.Center) {
            Pop(
                visible = phase == Phase.Searching,
                enter = fadeIn() + scaleIn(animationSpec = spatialFloat, initialScale = 0.4f),
                exit = fadeOut() + scaleOut(animationSpec = spatialFloat, targetScale = 0.1f),
            ) { LoadingIndicator(Modifier.size(230.dp)) }

            Pop(
                visible = showX,
                enter = fadeIn() + scaleIn(animationSpec = spatialFloat, initialScale = 0.2f),
                exit = fadeOut() + scaleOut(animationSpec = spatialFloat, targetScale = 0.1f),
            ) { ErrorBadge() }

            Pop(
                visible = showBadges,
                enter = fadeIn() + scaleIn(animationSpec = spatialFloat, initialScale = 0.15f) +
                    slideInVertically(animationSpec = spatialOffset) { it / 3 },
                exit = fadeOut() + scaleOut(animationSpec = spatialFloat, targetScale = 0.6f),
            ) {
                PeerGrid(
                    peers = displayPeers,
                    focusedPeer = focusedPeer,
                    focusedMode = focusedMode,
                    progress = progress,
                    containerHeight = boxHeight,
                    targetContainerHeight = targetBoxHeight,
                    onPeer = { peer ->
                        if (!seenTapHint) {
                            seenTapHint = true
                            prefs.edit().putBoolean("seen_tap_to_send_hint", true).apply()
                        }
                        onPeer(peer)
                    },
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        val labelKey = Triple(phase, focusedPeer?.id, peers.size > 1)
        AnimatedContent(
            targetState = labelKey,
            transitionSpec = { fadeIn(effectsFloat) togetherWith fadeOut(effectsFloat) },
            label = "stageText",
        ) {
            Text(
                stageLabel(phase, peers, focusedPeer ?: chosen, focusedPeer != null, progress, sentCount),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
        }
        AnimatedVisibility(
            visible = showBadges && phase == Phase.Found && !holdingError && !seenTapHint && peers.isNotEmpty(),
            enter = fadeIn(effectsFloat) + expandVertically(expandFrom = Alignment.Top),
            exit = fadeOut(effectsFloat) + shrinkVertically(shrinkTowards = Alignment.Top),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.padding(top = 10.dp),
            ) {
                Text(
                    text = peerTr("↑ Göndermek için cihaza dokun", "↑ Tap the device to send"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
        AnimatedVisibility(
            visible = phase == Phase.Connecting && !verificationCode.isNullOrBlank(),
            enter = fadeIn(effectsFloat) + expandVertically(expandFrom = Alignment.Top),
            exit = fadeOut(effectsFloat) + shrinkVertically(shrinkTowards = Alignment.Top),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 12.dp, start = 16.dp, end = 16.dp),
            ) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(
                        text = stringResource(R.string.incoming_code, verificationCode.orEmpty()),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = peerTr(
                        "Karşı cihazdaki kodla eşleştiğini doğrula",
                        "Verify this code matches the other device",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        AnimatedVisibility(
            visible = error != null && (phase == Phase.Found || phase == Phase.NotFound || phase == Phase.Searching),
            enter = fadeIn(effectsFloat) + expandVertically(expandFrom = Alignment.Top),
            exit = fadeOut(effectsFloat) + shrinkVertically(shrinkTowards = Alignment.Top),
        ) {
            Text(
                text = error.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp, start = 16.dp, end = 16.dp),
            )
        }
        if (notFound) {
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
        }
    }
}

@Composable
private fun PeerGrid(
    peers: List<Peer>,
    focusedPeer: Peer?,
    focusedMode: BadgeMode,
    progress: Float,
    containerHeight: Dp,
    targetContainerHeight: Dp,
    onPeer: (Peer) -> Unit,
) {
    var skipInitialIds by remember { mutableStateOf(peers.map { it.id }.toSet()) }
    LaunchedEffect(Unit) { skipInitialIds = emptySet() }

    BoxWithConstraints(Modifier.fillMaxWidth().height(containerHeight)) {
        val count = peers.size
        if (count == 0) return@BoxWithConstraints

        val isSingle = count == 1
        val tileW = minOf(MaxTileWidth, ((maxWidth - TileGapX) / 2).coerceAtLeast(88.dp))
        val multiBadge = minOf(MultiBadgeSize, (tileW - 12.dp).coerceAtLeast(72.dp))
        val tileH = multiBadge + PeerLabelHeight
        val rows = (count + 1) / 2
        val gridTotalH = tileH * rows + TileGapY * (rows - 1)
        val gridStartY = ((targetContainerHeight - gridTotalH) / 2).coerceAtLeast(0.dp)

        peers.forEachIndexed { index, peer ->
            val isFocused = focusedPeer != null && peer.id == focusedPeer.id
            val isDimmedOut = focusedPeer != null && !isFocused

            val targetX: Dp
            val targetY: Dp
            val targetBadgeSize: Dp
            val targetTileWidth: Dp
            val showLabel: Boolean

            if (isFocused || (focusedPeer == null && isSingle)) {
                targetX = (maxWidth - BadgeSize) / 2
                targetY = (targetContainerHeight - BadgeSize) / 2
                targetBadgeSize = BadgeSize
                targetTileWidth = BadgeSize
                showLabel = false
            } else {
                val row = index / 2
                val col = index % 2
                val itemsInRow = if (row == rows - 1 && count % 2 == 1) 1 else 2
                val rowWidth = if (itemsInRow == 1) tileW else tileW * 2 + TileGapX
                val rowStartX = (maxWidth - rowWidth) / 2
                targetX = rowStartX + (tileW + TileGapX) * col
                targetY = gridStartY + (tileH + TileGapY) * row
                targetBadgeSize = multiBadge
                targetTileWidth = tileW
                showLabel = !isDimmedOut
            }

            key(peer.id) {
                PeerGridItem(
                    peer = peer,
                    mode = if (isFocused) focusedMode else BadgeMode.Idle,
                    progress = if (isFocused) progress else 0f,
                    targetX = targetX,
                    targetY = targetY,
                    targetBadgeSize = targetBadgeSize,
                    targetTileWidth = targetTileWidth,
                    showLabel = showLabel,
                    dimmedOut = isDimmedOut,
                    animateEntry = peer.id !in skipInitialIds,
                    onClick = { onPeer(peer) },
                )
            }
        }
    }
}

@Composable
private fun PeerGridItem(
    peer: Peer,
    mode: BadgeMode,
    progress: Float,
    targetX: Dp,
    targetY: Dp,
    targetBadgeSize: Dp,
    targetTileWidth: Dp,
    showLabel: Boolean,
    dimmedOut: Boolean,
    animateEntry: Boolean,
    onClick: () -> Unit,
) {
    val spatialDp = MaterialTheme.motionScheme.defaultSpatialSpec<Dp>()
    val spatialFloat = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val effectsFloat = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    val animatedX by animateDpAsState(targetX, spatialDp, label = "peerX")
    val animatedY by animateDpAsState(targetY, spatialDp, label = "peerY")
    val animatedBadge by animateDpAsState(targetBadgeSize, spatialDp, label = "peerBadge")
    val animatedTileW by animateDpAsState(targetTileWidth, spatialDp, label = "peerTileW")

    val focusScale by animateFloatAsState(
        targetValue = if (dimmedOut) 0.55f else 1f,
        animationSpec = spatialFloat,
        label = "peerFocusScale",
    )
    val focusAlpha by animateFloatAsState(
        targetValue = if (dimmedOut) 0f else 1f,
        animationSpec = effectsFloat,
        label = "peerFocusAlpha",
    )

    val appearScale = remember { Animatable(if (animateEntry) 0.2f else 1f) }
    val appearAlpha = remember { Animatable(if (animateEntry) 0f else 1f) }
    val appearOffsetY = remember { Animatable(if (animateEntry) 24f else 0f) }

    LaunchedEffect(Unit) {
        if (animateEntry) {
            launch { appearScale.animateTo(1f, spatialFloat) }
            launch { appearAlpha.animateTo(1f, effectsFloat) }
            launch { appearOffsetY.animateTo(0f, spatialFloat) }
        }
    }

    Column(
        modifier = Modifier
            .offset { IntOffset(animatedX.roundToPx(), animatedY.roundToPx()) }
            .width(animatedTileW)
            .graphicsLayer {
                val s = appearScale.value * focusScale
                scaleX = s
                scaleY = s
                alpha = (appearAlpha.value * focusAlpha).coerceIn(0f, 1f)
                translationY = appearOffsetY.value.dp.toPx()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PeerBadge(
            mode = mode,
            progress = progress,
            size = animatedBadge,
            isWatch = peer.isWatch,
            isTv = peer.isTv,
            isDesktop = peer.isDesktop,
            clickable = !dimmedOut && mode == BadgeMode.Idle,
            onClick = onClick,
        )
        AnimatedVisibility(
            visible = showLabel,
            enter = fadeIn(effectsFloat) + expandVertically(expandFrom = Alignment.Top),
            exit = fadeOut(effectsFloat) + shrinkVertically(shrinkTowards = Alignment.Top),
        ) {
            Text(
                peer.name,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = targetTileWidth)
                    .padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun stageLabel(
    phase: Phase,
    peers: List<Peer>,
    chosen: Peer?,
    focused: Boolean,
    progress: Float,
    sentCount: Int,
): String {
    val name = chosen?.name ?: peers.firstOrNull()?.name ?: ""
    return when (phase) {
        Phase.Searching -> stringResource(R.string.stage_searching)
        Phase.NotFound -> stringResource(R.string.stage_not_found)
        Phase.Found -> if (focused) name else if (peers.size > 1) stringResource(R.string.stage_pick_device) else name
        Phase.Connecting -> stringResource(R.string.stage_connecting, name)
        Phase.Sending -> stringResource(R.string.stage_sending, name, (progress * 100).toInt())
        Phase.Done -> if (sentCount == 1) {
            stringResource(R.string.stage_done_one, name)
        } else {
            stringResource(R.string.stage_done_many, name, sentCount)
        }
    }
}

@Composable
private fun PeerBadge(
    mode: BadgeMode,
    progress: Float,
    size: Dp,
    isWatch: Boolean,
    isTv: Boolean,
    isDesktop: Boolean = false,
    clickable: Boolean = mode == BadgeMode.Idle,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val greenContainer = if (dark) Color(0xFF0B5128) else Color(0xFFBDF0C4)
    val onGreen = if (dark) Color(0xFFB7F5C0) else Color(0xFF00210B)
    val done = mode == BadgeMode.Done

    val colorSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val container by animateColorAsState(
        if (done) greenContainer else scheme.primaryContainer, colorSpec, label = "badgeBg",
    )
    val onContainer by animateColorAsState(
        if (done) onGreen else scheme.onPrimaryContainer, colorSpec, label = "badgeFg",
    )
    val p by animateFloatAsState(progress, tween(300), label = "badgeProgress")

    val pop = remember { Animatable(1f) }
    LaunchedEffect(done) {
        if (done) {
            pop.animateTo(1.15f, spring(dampingRatio = 0.4f, stiffness = 600f))
            pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 600f))
        }
    }

    val spinTransition = rememberInfiniteTransition(label = "badgeSpin")
    val spin by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 20_000, easing = LinearEasing)),
        label = "spin",
    )
    val cookie = MaterialShapes.Cookie9Sided.toShape()

    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        AnimatedVisibility(
            visible = mode == BadgeMode.Connecting || mode == BadgeMode.Sending,
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 1.1f),
        ) {
            if (mode == BadgeMode.Sending) {
                CircularWavyProgressIndicator(progress = { p }, modifier = Modifier.requiredSize(size * 1.35f))
            } else {
                CircularWavyProgressIndicator(modifier = Modifier.requiredSize(size * 1.35f))
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = clickable,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = spin }
                    .clip(cookie)
                    .background(container),
            )
            AnimatedContent(
                targetState = done,
                transitionSpec = {
                    (fadeIn() + scaleIn(animationSpec = spatial, initialScale = 0.3f)) togetherWith
                        (fadeOut() + scaleOut(targetScale = 0.3f))
                },
                label = "badgeGlyph",
            ) { d ->
                when {
                    d -> Icon(Icons.Filled.Check, contentDescription = null, tint = onContainer, modifier = Modifier.size(size * 0.5f))
                    isWatch -> WatchGlyph(size * 0.78f, onContainer, container)
                    isTv -> TvGlyph(size * 0.58f, onContainer, container)
                    isDesktop -> DesktopGlyph(size * 0.60f, onContainer, container)
                    else -> PhoneGlyph(size * 0.72f, onContainer, container)
                }
            }
        }
    }
}

@Composable
private fun ErrorBadge() {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(BadgeSize)
            .clip(MaterialShapes.Cookie9Sided.toShape())
            .background(scheme.errorContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Close, contentDescription = null, tint = scheme.onErrorContainer, modifier = Modifier.size(81.dp))
    }
}

@Composable
private fun WatchGlyph(glyphSize: Dp, color: Color, bg: Color) {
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
internal fun PhoneGlyph(glyphSize: Dp, color: Color, bg: Color) {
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
internal fun TvGlyph(glyphSize: Dp, color: Color, bg: Color) {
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
internal fun DesktopGlyph(glyphSize: Dp, color: Color, bg: Color) {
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

        // Monitör ayağı (orta boyun)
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

        // Monitör tabanı
        drawRoundRect(
            color = color.copy(alpha = 0.88f),
            topLeft = Offset(cx - baseW / 2f, top + screenH + neckH),
            size = Size(baseW, baseH),
            cornerRadius = CornerRadius(baseH / 2f),
        )

        // Ekran çerçevesi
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

        // Alt çerçevede küçük güç/çene noktası
        drawCircle(
            color = panelBg,
            radius = s * 0.022f,
            center = Offset(cx, top + screenH - chin * 0.5f),
        )
    }
}

@Composable
private fun Pop(
    visible: Boolean,
    enter: EnterTransition,
    exit: ExitTransition,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(visible = visible, enter = enter, exit = exit) { content() }
}
