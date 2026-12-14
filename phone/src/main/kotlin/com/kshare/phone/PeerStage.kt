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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kshare.core.Peer
import kotlinx.coroutines.delay

enum class Phase { Searching, NotFound, Found, Connecting, Sending, Done }

private enum class BadgeMode { Idle, Connecting, Sending, Done }

// Rozet boyutları: yükleme animasyonuyla (230 dp) aynı oranda büyütüldü
private val BadgeSize = 176.dp
private val MultiBadgeSize = 124.dp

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
            Phase.Searching -> 250.dp
            Phase.NotFound -> 190.dp
            else -> 250.dp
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
                        size = BadgeSize,
                        isWatch = chosen?.isWatch == true,
                        onClick = {},
                    )
                } else if (peers.size <= 1) {
                    peers.firstOrNull()?.let { p ->
                        PeerBadge(BadgeMode.Idle, 0f, BadgeSize, p.isWatch) { onPeer(p) }
                    }
                } else {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        peers.forEach { p ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                PeerBadge(BadgeMode.Idle, 0f, MultiBadgeSize, p.isWatch) { onPeer(p) }
                                Text(
                                    p.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 140.dp),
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

/**
 * Referans mavi saatin birebir şekli, tek renkli (monochrome): kordonlar tema renginde (alta doğru solar),
 * kasa zemin rengiyle oyuk gibi durur, altta parıltı, akrep/yelkovan ve kasaya yapışık tuş.
 */
@Composable
private fun WatchGlyph(glyphSize: Dp, color: Color, bg: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val s = size.minDimension
        fun x(v: Float) = v / 512f * s
        fun o(a: Float, b: Float) = Offset(x(a), x(b))

        // tuş (kasanın arkasında, sağ kenara bağlı)
        drawRoundRect(
            color.copy(alpha = 0.85f),
            topLeft = o(378f, 226f),
            size = Size(x(28f), x(60f)),
            cornerRadius = CornerRadius(x(10f)),
        )

        // kordonlar: üstte tam renk, altta soluk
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

        // kasa: ortası zemin rengi, kenara doğru hafifçe aydınlanır
        val c = o(256f, 256f)
        val r = x(131f)
        val edge = color.copy(alpha = 0.30f).compositeOver(bg)
        drawCircle(
            Brush.radialGradient(0f to bg, 0.6f to bg, 1f to edge, center = c, radius = r),
            radius = r,
            center = c,
        )
        // alttaki parıltı (kasanın içine kırpılır)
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

        // yelkovan ve akrep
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

/**
 * Galaxy Ultra esinli telefon, tek renkli (monochrome): dar çerçeve, delik kamera, sağda ses ve güç
 * tuşu, ekranda dalga ve uygulama kareleri. Ekran, zemin rengiyle oyuk gibi görünür.
 */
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

        // yan tuşlar
        val bw = bodyW * 0.05f
        val bx = left + bodyW - bw * 0.45f
        val br = CornerRadius(bw / 2f)
        drawRoundRect(color.copy(alpha = 0.85f), Offset(bx, top + bodyH * 0.19f), Size(bw, bodyH * 0.13f), br)
        drawRoundRect(color.copy(alpha = 0.85f), Offset(bx, top + bodyH * 0.37f), Size(bw, bodyH * 0.07f), br)

        // çerçeve
        drawRoundRect(color, Offset(left, top), Size(bodyW, bodyH), CornerRadius(r))

        // ekran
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
        // delik kamera
        drawCircle(color, radius = bodyW * 0.032f, center = Offset(left + bodyW / 2f, st + bodyW * 0.07f))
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
