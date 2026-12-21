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
import androidx.compose.foundation.layout.Row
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

// Rozet ve ızgara ölçüleri
private val BadgeSize = 176.dp
private val MultiBadgeSize = 100.dp
private val PeerLabelHeight = 28.dp
private val MaxTileWidth = 140.dp
private val TileGapX = 16.dp
private val TileGapY = 8.dp

private fun peerTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

/** Tarama → cihaz bulundu → gönderiliyor → tamamlandı akışını tek bir sahnede gösterir. */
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
    onConfirmOutgoing: () -> Unit = {},
    onDeclineOutgoing: () -> Unit = {},
    onPeer: (Peer) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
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

    // Aktarım sırasında motor peers listesini boşaltır; diğer cihazların yumuşakça sönmesi için son listeyi koruyoruz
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

    // Önce yükleme animasyonu ortaya küçülür, sonra cihaz ikonu zıplayarak gelir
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

    // Hedef sahne yüksekliği: odaklı/tek cihazda 250dp, çoklu ızgarada satır sayısına göre uzar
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
                    onPeer = onPeer,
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
            visible = phase == Phase.Connecting && !verificationCode.isNullOrBlank(),
            enter = fadeIn(effectsFloat) + expandVertically(expandFrom = Alignment.Top),
            exit = fadeOut(effectsFloat) + shrinkVertically(shrinkTowards = Alignment.Top),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 12.dp, start = 16.dp, end = 16.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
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
                        "Karşı cihazdaki kodla eşleştiğini doğrula. Onaylamadan bağlantı kurulmaz.",
                        "Confirm that this code matches the other device. The connection will not start until you confirm.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(onClick = onDeclineOutgoing) {
                        Text(peerTr("Reddet", "Decline"))
                    }
                    FilledTonalButton(onClick = onConfirmOutgoing) {
                        Text(peerTr("Kod eşleşiyor", "Codes match"))
                    }
                }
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

/**
 * Tek cihaz, çoklu ızgara ve seçili cihaz (bağlanma/aktarım/hata) durumlarını tek bir sahnede yönetir.
 * Bir cihaz seçildiğinde bulunduğu konumdan M3 Expressive yaylı animasyonla merkeze büyürken diğerleri
 * yumuşakça sönüp küçülür; odak kalktığında tam tersi animasyonla yerine oturur.
 */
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
    clickable: Boolean = mode == BadgeMode.Idle,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    // M3 tonal paletine uyumlu yeşil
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

    // Şekil yavaşça döner; içindeki ikon dik kalır
    val spinTransition = rememberInfiniteTransition(label = "badgeSpin")
    val spin by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 20_000, easing = LinearEasing)),
        label = "spin",
    )
    val cookie = MaterialShapes.Cookie9Sided.toShape()

    // Dış kutu her zaman rozet boyutundadır; dalgalı halka requiredSize ile taşarak ortalanır (zıplama yapmaz)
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
                if (d) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = onContainer, modifier = Modifier.size(size * 0.5f))
                } else if (isWatch) {
                    WatchGlyph(size * 0.78f, onContainer, container)
                } else {
                    PhoneGlyph(size * 0.62f, onContainer, container)
                }
            }
        }
    }
}

/** Cihaz bulunamadı: kırmızı çarpı (rozet ve çarpı, yükleme animasyonuyla aynı oranda büyük). */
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
private fun PhoneGlyph(glyphSize: Dp, color: Color, bg: Color) {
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
private fun Pop(
    visible: Boolean,
    enter: EnterTransition,
    exit: ExitTransition,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(visible = visible, enter = enter, exit = exit) { content() }
}
