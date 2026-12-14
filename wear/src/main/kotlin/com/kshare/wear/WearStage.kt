package com.kshare.wear

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

enum class WPhase { Searching, NotFound, Found, Connecting, Sending, Done }

// ---------- M3'te olmayan parçalar: kendi çizimimiz ----------

internal val badgePolygon: RoundedPolygon by lazy {
    RoundedPolygon.star(numVerticesPerRadius = 9, innerRadius = 0.86f, rounding = CornerRounding(0.5f))
}

/** Material "cookie" benzeri çokgen şekil. */
internal class PolygonShape(private val polygon: RoundedPolygon) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        val r = size.minDimension / 2f
        val cx = size.width / 2f
        val cy = size.height / 2f
        Morph(polygon, polygon).asCubics(0f).forEachIndexed { i, c ->
            if (i == 0) path.moveTo(cx + c.anchor0X * r, cy + c.anchor0Y * r)
            path.cubicTo(
                cx + c.control0X * r, cy + c.control0Y * r,
                cx + c.control1X * r, cy + c.control1Y * r,
                cx + c.anchor1X * r, cy + c.anchor1Y * r,
            )
        }
        path.close()
        return Outline.Generic(path)
    }
}

/** Ekran çerçevesi boyunca ilerleme çubuğu (her zaman çizilir, Wear'ın bileşenine bağlı değil). */
@Composable
fun BezelProgress(progress: Float, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val track = scheme.onSurface.copy(alpha = 0.16f)
    val color = scheme.primary
    Canvas(modifier) {
        val stroke = 5.dp.toPx()
        val inset = stroke / 2f + 2.dp.toPx()
        val d = size.minDimension - inset * 2f
        val topLeft = Offset((size.width - d) / 2f, (size.height - d) / 2f)
        val arcSize = Size(d, d)
        drawArc(
            color = track, startAngle = 0f, sweepAngle = 360f, useCenter = false,
            topLeft = topLeft, size = arcSize, style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        val p = progress.coerceIn(0f, 1f)
        if (p > 0.004f) {
            drawArc(
                color = color, startAngle = -90f, sweepAngle = 360f * p, useCenter = false,
                topLeft = topLeft, size = arcSize, style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}

/** Dalgalı yuvarlak ilerleme göstergesi. progress == null ise dönen belirsiz ilerleme. */
@Composable
fun WavyRing(progress: Float?, color: Color, trackColor: Color, modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "ring")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing)),
        label = "phase",
    )
    Canvas(modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val amp = 2.5.dp.toPx()
        val base = size.minDimension / 2f - amp - 4.dp.toPx()
        val waves = 12
        val full = 2f * PI.toFloat()
        fun point(a: Float): Offset {
            val r = base + amp * sin(waves * a + phase)
            return Offset(cx + r * cos(a), cy + r * sin(a))
        }

        val steps = 240
        val track = Path()
        for (i in 0..steps) {
            val p = point(i * full / steps)
            if (i == 0) track.moveTo(p.x, p.y) else track.lineTo(p.x, p.y)
        }
        track.close()
        drawPath(track, trackColor, style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round))

        val frac = (progress ?: 0.28f).coerceIn(0f, 1f)
        val start = -PI.toFloat() / 2f + if (progress == null) phase else 0f
        val sweep = frac * full
        val n = maxOf(2, (steps * frac).toInt())
        val arc = Path()
        for (i in 0..n) {
            val p = point(start + sweep * i / n)
            if (i == 0) arc.moveTo(p.x, p.y) else arc.lineTo(p.x, p.y)
        }
        drawPath(arc, color, style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** S25 Ultra esinli akıllı telefon simgesi. */
@Composable
internal fun PhoneGlyph(glyphSize: Dp, color: Color) {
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

/** Uygulama simgesindeki iki yay + orta nokta (ok ucu yok). */
@Composable
internal fun AppGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val stroke = w * 0.14f
        val inset = stroke / 2f + w * 0.1f
        val d = w - inset * 2f
        val tl = Offset(inset, inset)
        val sz = Size(d, d)
        drawArc(color, 200f, 100f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
        drawArc(color, 20f, 100f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
        drawCircle(color, radius = w * 0.09f, center = Offset(w / 2f, size.height / 2f))
    }
}

/** Liste sonunda beliren "Wi-Fi ayarları" edge butonu. */
internal fun wifiEdge(ctx: android.content.Context): @Composable BoxScope.() -> Unit = {
    EdgeButton(onClick = { openWifi(ctx) }) { Text("Wi-Fi ayarları") }
}

/**
 * Üstte duran "hero": ikon + yazı.
 * Kaydırma miktarıyla orantılı olarak İKON küçülür ve yukarı çıkar, geri kaydırınca büyür.
 * Yazı küçülmez; ikonun hemen altında kalır, bu yüzden alttaki edge butonun üstüne binmez.
 * Liste sonuna gelince (edge buton tam görününce) ikon en küçük boyutunda durur.
 */
@Composable
internal fun StickyHeroScreen(
    edgeButton: (@Composable BoxScope.() -> Unit)?,
    icon: @Composable () -> Unit,
    text: @Composable () -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val density = LocalDensity.current
    val screenH = LocalConfiguration.current.screenHeightDp.dp
    val trackH = screenH * 1.6f
    val estMax = with(density) { (screenH * 0.6f).toPx() }

    var base by remember { mutableFloatStateOf(0f) }
    var maxScroll by remember { mutableFloatStateOf(estMax) }
    var scrolled by remember { mutableFloatStateOf(0f) }
    var atEnd by remember { mutableStateOf(false) }

    LaunchedEffect(listState) {
        var first = true
        snapshotFlow {
            Triple(listState.anchorItemScrollOffset, listState.canScrollBackward, listState.canScrollForward)
        }.collect { (off, back, fwd) ->
            if (first || !back) {
                // en üstteyken ölçü sıfırlanır (kalibrasyon)
                base = off.toFloat()
                scrolled = 0f
                first = false
            } else {
                scrolled = abs(off - base)
            }
            atEnd = back && !fwd
            if (atEnd) maxScroll = scrolled.coerceAtLeast(1f) // listenin sonu = küçülmenin bittiği nokta
        }
    }
    val target = if (atEnd) 1f else (scrolled / maxScroll).coerceIn(0f, 1f)
    val progress by animateFloatAsState(
        targetValue = target,
        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
        label = "heroShrink",
    )

    val body: @Composable (PaddingValues) -> Unit = { padding ->
        Box(Modifier.fillMaxSize()) {
            // Görünmez kaydırma yolu: tek uzun öğe, böylece kaydırma piksel piksel ölçülür
            TransformingLazyColumn(state = listState, contentPadding = padding) {
                item { Spacer(Modifier.fillMaxWidth().height(trackH)) }
            }
            val p = progress
            val iconBox = 140.dp
            val centerDp = (lerp(0.36f, 0.20f, p) * screenH.value).dp
            val scale = 1f - 0.58f * p
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .size(iconBox)
                    .graphicsLayer {
                        translationY = (centerDp - iconBox / 2).toPx()
                        scaleX = scale
                        scaleY = scale
                    },
                contentAlignment = Alignment.Center,
            ) { icon() }
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .offset(y = centerDp + iconBox / 2 * scale + 2.dp),
                contentAlignment = Alignment.TopCenter,
            ) { text() }
        }
    }
    if (edgeButton != null) {
        ScreenScaffold(scrollState = listState, scrollIndicator = {}, edgeButton = edgeButton) { body(it) }
    } else {
        ScreenScaffold(scrollState = listState, scrollIndicator = {}) { body(it) }
    }
}

// ---------- cihaz tarama / gönderim sahnesi ----------

@Composable
fun WearPeerStage(
    phase: WPhase,
    peerName: String?,
    progress: Float,
    slow: Boolean,
    error: String?,
    onTap: () -> Unit,
    onRetry: () -> Unit,
    onDone: () -> Unit,
) {
    val ctx = LocalContext.current
    when (phase) {
        // Bulunamadı / Bitti: içerik biraz yukarıda ve ortalı, alttaki edge butonla orantılı
        WPhase.NotFound, WPhase.Done -> Box(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().padding(bottom = 54.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                PeerIcon(phase, progress, onTap)
                PeerText(phase, peerName, progress, slow, error)
            }
            EdgeButton(
                onClick = if (phase == WPhase.NotFound) onRetry else onDone,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) { Text(if (phase == WPhase.NotFound) "Yeniden dene" else "Bitti") }
        }
        else -> StickyHeroScreen(
            edgeButton = wifiEdge(ctx),
            icon = { PeerIcon(phase, progress, onTap) },
            text = { PeerText(phase, peerName, progress, slow, error) },
        )
    }
}

@Composable
private fun PeerText(phase: WPhase, peerName: String?, progress: Float, slow: Boolean, error: String?) {
    val name = peerName ?: ""
    val label = when (phase) {
        WPhase.Searching -> "Cihaz aranıyor…"
        WPhase.NotFound -> "Cihaz bulunamadı"
        WPhase.Found -> name
        WPhase.Connecting -> "$name\nBağlanıyor…"
        WPhase.Sending -> "$name\n%${(progress * 100).toInt()}"
        WPhase.Done -> "$name\nGönderildi"
    }
    Column(
        Modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (slow) {
            Text("Bluetooth, yavaş", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 2) }
    }
}

@Composable
private fun PeerIcon(phase: WPhase, progress: Float, onTap: () -> Unit) {
    val spatial = spring<Float>(dampingRatio = 0.45f, stiffness = 280f)

    // Yükleme animasyonu küçülür, sonra cihaz ikonu zıplayarak gelir
    val badgesNeeded = phase == WPhase.Found || phase == WPhase.Connecting ||
        phase == WPhase.Sending || phase == WPhase.Done
    var showBadge by remember { mutableStateOf(false) }
    LaunchedEffect(badgesNeeded) {
        if (badgesNeeded) {
            delay(260)
            showBadge = true
        } else {
            showBadge = false
        }
    }
    val notFound = phase == WPhase.NotFound
    var showX by remember { mutableStateOf(false) }
    LaunchedEffect(notFound) {
        if (notFound) {
            delay(260)
            showX = true
        } else {
            showX = false
        }
    }

    Box(Modifier.size(140.dp), contentAlignment = Alignment.Center) {
        Pop(
            visible = phase == WPhase.Searching,
            enter = fadeIn() + scaleIn(animationSpec = spatial, initialScale = 0.4f),
            exit = fadeOut() + scaleOut(animationSpec = tween(350), targetScale = 0.1f),
        ) { ExpressiveLoader(Modifier.size(120.dp)) }

        Pop(
            visible = showX,
            enter = fadeIn() + scaleIn(animationSpec = spatial, initialScale = 0.2f),
            exit = fadeOut() + scaleOut(animationSpec = tween(250), targetScale = 0.1f),
        ) { WearErrorBadge() }

        Pop(
            visible = showBadge,
            enter = fadeIn() + scaleIn(animationSpec = spatial, initialScale = 0.15f),
            exit = fadeOut() + scaleOut(animationSpec = tween(250), targetScale = 0.6f),
        ) { WearBadge(phase, progress, onTap) }
    }
}

@Composable
private fun WearBadge(phase: WPhase, progress: Float, onTap: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val done = phase == WPhase.Done
    val container by animateColorAsState(
        if (done) Color(0xFF0B5128) else scheme.primaryContainer, tween(350), label = "bg",
    )
    val content by animateColorAsState(
        if (done) Color(0xFFB7F5C0) else scheme.onPrimaryContainer, tween(350), label = "fg",
    )
    val p by animateFloatAsState(progress, tween(300), label = "p")

    val pop = remember { Animatable(1f) }
    LaunchedEffect(done) {
        if (done) {
            pop.animateTo(1.15f, spring(dampingRatio = 0.4f, stiffness = 600f))
            pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 600f))
        }
    }

    // Şekil yavaşça döner; ikon dik kalır
    val spinTransition = rememberInfiniteTransition(label = "badgeSpin")
    val spin by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 20_000, easing = LinearEasing)),
        label = "spin",
    )
    val shape = remember { PolygonShape(badgePolygon) }

    Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
        AnimatedVisibility(
            visible = phase == WPhase.Connecting || phase == WPhase.Sending,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            WavyRing(
                progress = if (phase == WPhase.Sending) p else null,
                color = scheme.primary,
                trackColor = scheme.onSurface.copy(alpha = 0.15f),
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier
                .size(84.dp)
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = phase == WPhase.Found,
                    onClick = onTap,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = spin }
                    .clip(shape)
                    .background(container),
            )
            AnimatedContent(
                targetState = done,
                transitionSpec = {
                    (fadeIn() + scaleIn(initialScale = 0.3f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.3f))
                },
                label = "glyph",
            ) { d ->
                if (d) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = content, modifier = Modifier.size(40.dp))
                } else {
                    PhoneGlyph(46.dp, content)
                }
            }
        }
    }
}

@Composable
private fun WearErrorBadge() {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(90.dp)
            .clip(PolygonShape(badgePolygon))
            .background(scheme.errorContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Close, contentDescription = null, tint = scheme.onErrorContainer, modifier = Modifier.size(42.dp))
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
