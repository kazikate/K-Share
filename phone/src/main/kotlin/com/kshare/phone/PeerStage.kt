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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kshare.core.Peer
import kotlinx.coroutines.delay

enum class Phase { Searching, NotFound, Found, Connecting, Sending, Done }

private enum class BadgeMode { Idle, Connecting, Sending, Done }

/** Tarama → cihaz bulundu → gönderiliyor → tamamlandı akışını tek bir sahnede gösterir. */
@Composable
fun PeerStage(
    phase: Phase,
    peers: List<Peer>,
    chosen: Peer?,
    progress: Float,
    sentCount: Int,
    needsFiles: Boolean,
    onPeer: (Peer) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val spatialOffset = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()

    // Önce yükleme animasyonu ortaya küçülür, sonra cihaz ikonu zıplayarak gelir
    val badgesNeeded = phase == Phase.Found || phase == Phase.Connecting ||
        phase == Phase.Sending || phase == Phase.Done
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

    // Alan yüksekliği aşamaya göre değişir: yazı animasyonun hemen altında kalır
    val boxHeight by animateDpAsState(
        targetValue = when (phase) {
            Phase.Searching -> 240.dp
            Phase.NotFound -> 150.dp
            else -> 190.dp
        },
        animationSpec = tween(350),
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
                enter = fadeIn() + scaleIn(animationSpec = spatial, initialScale = 0.4f),
                exit = fadeOut() + scaleOut(animationSpec = spatial, targetScale = 0.1f),
            ) { LoadingIndicator(Modifier.size(230.dp)) }

            Pop(
                visible = showX,
                enter = fadeIn() + scaleIn(animationSpec = spatial, initialScale = 0.2f),
                exit = fadeOut() + scaleOut(animationSpec = spatial, targetScale = 0.1f),
            ) { ErrorBadge() }

            Pop(
                visible = showBadges,
                enter = fadeIn() + scaleIn(animationSpec = spatial, initialScale = 0.15f) +
                    slideInVertically(animationSpec = spatialOffset) { it / 3 },
                exit = fadeOut() + scaleOut(animationSpec = spatial, targetScale = 0.6f),
            ) {
                val inTransfer = phase == Phase.Connecting || phase == Phase.Sending || phase == Phase.Done
                if (inTransfer) {
                    PeerBadge(
                        mode = when (phase) {
                            Phase.Connecting -> BadgeMode.Connecting
                            Phase.Sending -> BadgeMode.Sending
                            else -> BadgeMode.Done
                        },
                        progress = progress,
                        size = 130.dp,
                        isWatch = chosen?.isWatch == true,
                        onClick = {},
                    )
                } else if (peers.size <= 1) {
                    peers.firstOrNull()?.let { p ->
                        PeerBadge(BadgeMode.Idle, 0f, 130.dp, p.isWatch) { onPeer(p) }
                    }
                } else {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        peers.forEach { p ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                PeerBadge(BadgeMode.Idle, 0f, 92.dp, p.isWatch) { onPeer(p) }
                                Text(
                                    p.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 110.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        AnimatedContent(
            targetState = phase,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "stageText",
        ) { p ->
            Text(
                stageLabel(p, peers, chosen, progress, sentCount),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
        }
        if (notFound) {
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(onClick = onRetry) { Text("Yeniden dene") }
        }
    }
}

private fun stageLabel(
    phase: Phase,
    peers: List<Peer>,
    chosen: Peer?,
    progress: Float,
    sentCount: Int,
): String {
    val name = chosen?.name ?: peers.firstOrNull()?.name ?: ""
    return when (phase) {
        Phase.Searching -> "Cihaz aranıyor…"
        Phase.NotFound -> "Cihaz bulunamadı"
        Phase.Found -> if (peers.size > 1) "Bir cihaz seç" else name
        Phase.Connecting -> "$name\nBağlanıyor…"
        Phase.Sending -> "$name\nGönderiliyor %${(progress * 100).toInt()}"
        Phase.Done -> "$name\nGönderildi ($sentCount dosya)"
    }
}

@Composable
private fun PeerBadge(
    mode: BadgeMode,
    progress: Float,
    size: Dp,
    isWatch: Boolean,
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
    val cookie = remember { MaterialShapes.Cookie9Sided.toShape() }

    Box(Modifier.size(size * 1.35f), contentAlignment = Alignment.Center) {
        // Gönderim sırasında ikonun etrafında dalgalı yuvarlak ilerleme
        AnimatedVisibility(
            visible = mode == BadgeMode.Connecting || mode == BadgeMode.Sending,
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 1.1f),
        ) {
            if (mode == BadgeMode.Sending) {
                CircularWavyProgressIndicator(progress = { p }, modifier = Modifier.size(size * 1.35f))
            } else {
                CircularWavyProgressIndicator(modifier = Modifier.size(size * 1.35f))
            }
        }
        Box(
            Modifier
                .size(size)
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = mode == BadgeMode.Idle,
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
                    WatchGlyph(size * 0.56f, onContainer)
                } else {
                    PhoneGlyph(size * 0.52f, onContainer)
                }
            }
        }
    }
}

/** Cihaz bulunamadı: kırmızı çarpı. */
@Composable
private fun ErrorBadge() {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(130.dp)
            .clip(MaterialShapes.Cookie9Sided.toShape())
            .background(scheme.errorContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Close, contentDescription = null, tint = scheme.onErrorContainer, modifier = Modifier.size(60.dp))
    }
}

/**
 * Galaxy Watch 7 esinli saat: yuvarlak kasa, kasaya bağlı iki kordon, sağ kenara yapışık iki tuş.
 * Kordonlar ve tuşlar kasa halkasıyla aynı renkte ve halkaya bindirildiği için kopukluk olmaz.
 */
@Composable
private fun WatchGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val s = size.minDimension
        fun rr(l: Float, t: Float, r: Float, b: Float, tl: Float, tr: Float, br: Float, bl: Float) =
            RoundRect(
                l * s, t * s, r * s, b * s,
                CornerRadius(tl * s), CornerRadius(tr * s), CornerRadius(br * s), CornerRadius(bl * s),
            )
        translate(left = -0.03f * s) {
            drawPath(Path().apply { addRoundRect(rr(0.32f, 0f, 0.68f, 0.265f, 0.10f, 0.10f, 0f, 0f)) }, color)
            drawPath(Path().apply { addRoundRect(rr(0.32f, 0.735f, 0.68f, 1f, 0f, 0f, 0.10f, 0.10f)) }, color)
            drawPath(Path().apply { addRoundRect(rr(0.74f, 0.355f, 0.86f, 0.465f, 0f, 0.045f, 0.045f, 0f)) }, color)
            drawPath(Path().apply { addRoundRect(rr(0.74f, 0.535f, 0.86f, 0.645f, 0f, 0.045f, 0.045f, 0f)) }, color)
            val c = Offset(0.5f * s, 0.5f * s)
            drawCircle(color, radius = 0.265f * s, center = c, style = Stroke(width = 0.07f * s))
            drawCircle(color.copy(alpha = 0.28f), radius = 0.23f * s, center = c)
            drawLine(color, c, Offset(0.5f * s, 0.355f * s), strokeWidth = 0.045f * s, cap = StrokeCap.Round)
            drawLine(color, c, Offset(0.595f * s, 0.55f * s), strokeWidth = 0.045f * s, cap = StrokeCap.Round)
        }
    }
}

/** S25 Ultra esinli akıllı telefon: ince çerçeve, delik kamera, yan tuşlar. */
@Composable
private fun PhoneGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val h = size.height
        val bodyW = w * 0.46f
        val bodyH = h * 0.92f
        val left = (w - bodyW) / 2f
        val top = (h - bodyH) / 2f
        drawRoundRect(
            color, Offset(left, top), Size(bodyW, bodyH), CornerRadius(w * 0.07f, w * 0.07f),
            style = Stroke(width = w * 0.065f),
        )
        drawRoundRect(
            color.copy(alpha = 0.22f),
            Offset(left + w * 0.06f, top + w * 0.06f),
            Size(bodyW - w * 0.12f, bodyH - w * 0.12f),
            CornerRadius(w * 0.035f, w * 0.035f),
        )
        drawCircle(color, radius = w * 0.022f, center = Offset(w / 2f, top + w * 0.115f))
        val bw = w * 0.035f
        val br = CornerRadius(bw / 2f, bw / 2f)
        drawRoundRect(color, Offset(left + bodyW + w * 0.012f, top + bodyH * 0.22f), Size(bw, bodyH * 0.10f), br)
        drawRoundRect(color, Offset(left + bodyW + w * 0.012f, top + bodyH * 0.38f), Size(bw, bodyH * 0.20f), br)
    }
}

/**
 * AnimatedVisibility'yi, dıştaki Column/Box kapsamından bağımsız bir yerde çağırır.
 * (Doğrudan çağrılınca derleyici "implicit receiver" hatası veriyordu.)
 */
@Composable
private fun Pop(
    visible: Boolean,
    enter: EnterTransition,
    exit: ExitTransition,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(visible = visible, enter = enter, exit = exit) { content() }
}
