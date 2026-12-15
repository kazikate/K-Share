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
import androidx.compose.foundation.gestures.animateScrollBy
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
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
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

/**
 * Ekran çerçevesi boyunca ilerleme çubuğu. [progress] çizim aşamasında okunur:
 * değer değişince sadece bu çubuk yeniden çizilir, üstündeki liste yeniden kurulmaz (kasmaz).
 */
@Composable
fun BezelProgress(progress: () -> Float, modifier: Modifier = Modifier) {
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
        val p = progress().coerceIn(0f, 1f)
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

/**
 * Galaxy Ultra esinli telefon, tek renkli (monochrome): dar çerçeve, delik kamera, sağda ses ve güç
 * tuşu, ekranda dalga ve uygulama kareleri. Ekran, zemin rengiyle oyuk gibi görünür.
 */
@Composable
internal fun PhoneGlyph(glyphSize: Dp, color: Color, bg: Color) {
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

private class HeroCalib(var maxScroll: Float) {
    var base: Float = 0f
}

/** Kaydırılan piksel miktarı; en üstteyken ölçü sıfırlanır (kalibrasyon). */
private fun scrolledPx(state: TransformingLazyColumnState, calib: HeroCalib): Float {
    if (!state.canScrollBackward) {
        calib.base = state.anchorItemScrollOffset.toFloat()
        return 0f
    }
    val s = abs(state.anchorItemScrollOffset - calib.base)
    if (!state.canScrollForward) calib.maxScroll = max(s, 1f)
    return s
}

/**
 * GERÇEK bir liste: ikon + yazı listenin ilk öğesi, parmakla birebir kayar. Edge buton listenin
 * sonunda normal bir listedeki gibi belirir.
 *
 * Wi-Fi butonu görününce ekranın alacağı EN SON hâl: ikon %89'a küçülür, içerik 0,138 ekran yüksekliği
 * yukarı çıkar. Bu noktadan sonra kaydırmaya devam edilse de ikon ve yazı sabit kalır (daha fazla
 * küçülmez, yukarı kaymaz). Yazı hiç küçülmez.
 *
 * [dock] (gelen istek): liste kendiliğinden sona kayar, ikon %62'ye kadar küçülüp yukarı oturur.
 */
@Composable
internal fun HeroListScreen(
    edgeButton: (@Composable BoxScope.() -> Unit)?,
    icon: @Composable () -> Unit,
    text: @Composable () -> Unit,
    dock: Boolean = false,
    onIconTap: (() -> Unit)? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val listState = rememberTransformingLazyColumnState()
    val density = LocalDensity.current
    val screenH = LocalConfiguration.current.screenHeightDp.dp
    val extra = screenH * 0.26f
    val totalH = screenH + extra
    val iconBox = 150.dp
    val calib = remember { HeroCalib(with(density) { extra.toPx() }) }
    val restPx = with(density) { (screenH * 0.138f).toPx() }

    LaunchedEffect(dock) {
        val spec = spring<Float>(dampingRatio = 0.85f, stiffness = 260f)
        if (dock) listState.animateScrollBy(calib.maxScroll, spec) else listState.animateScrollBy(-calib.maxScroll * 2f, spec)
    }

    val body: @Composable (PaddingValues) -> Unit = { padding ->
        Box(Modifier.fillMaxSize()) {
            TransformingLazyColumn(state = listState, contentPadding = padding) {
                item {
                    Box(Modifier.fillMaxWidth().height(totalH)) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    // sınırı aşan kaydırmayı ters yönde telafi eder: içerik orada durur
                                    val s = scrolledPx(listState, calib)
                                    val limit = if (dock) calib.maxScroll else restPx
                                    translationY = max(0f, s - limit)
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Spacer(Modifier.height(screenH * 0.07f))
                            Box(
                                Modifier
                                    .size(iconBox)
                                    .graphicsLayer {
                                        val s = scrolledPx(listState, calib)
                                        val limit = if (dock) calib.maxScroll else restPx
                                        val f = (s / limit).coerceIn(0f, 1f)
                                        val minScale = if (dock) 0.62f else 0.89f
                                        val sc = 1f - (1f - minScale) * f
                                        scaleX = sc
                                        scaleY = sc
                                        transformOrigin = TransformOrigin(0.5f, 1f)
                                    }
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        enabled = onIconTap != null,
                                    ) { onIconTap?.invoke() },
                                contentAlignment = Alignment.Center,
                            ) { icon() }
                            Box(
                                Modifier.fillMaxWidth().offset(y = (-12).dp),
                                contentAlignment = Alignment.TopCenter,
                            ) { text() }
                        }
                    }
                }
            }
            overlay()
        }
    }
    // scrollIndicator = {} → sağdaki sayfa konumu çubuğu yok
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
                PeerIcon(phase, progress, 0.78f)
                PeerText(phase, peerName, progress, slow, error)
            }
            EdgeButton(
                onClick = if (phase == WPhase.NotFound) onRetry else onDone,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) { Text(if (phase == WPhase.NotFound) "Yeniden dene" else "Bitti") }
        }
        else -> HeroListScreen(
            edgeButton = wifiEdge(ctx),
            icon = { PeerIcon(phase, progress, 1f) },
            text = { PeerText(phase, peerName, progress, slow, error) },
            onIconTap = if (phase == WPhase.Found) onTap else null,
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

/** [k]: ölçek (1 = tam boy). Bulunan cihaz rozeti yükleme animasyonuyla aynı büyüklükte. */
@Composable
private fun PeerIcon(phase: WPhase, progress: Float, k: Float) {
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

    Box(Modifier.size(150.dp * k), contentAlignment = Alignment.Center) {
        Pop(
            visible = phase == WPhase.Searching,
            enter = fadeIn() + scaleIn(animationSpec = spatial, initialScale = 0.4f),
            exit = fadeOut() + scaleOut(animationSpec = tween(350), targetScale = 0.1f),
        ) { ExpressiveLoader(Modifier.size(120.dp * k)) }

        Pop(
            visible = showX,
            enter = fadeIn() + scaleIn(animationSpec = spatial, initialScale = 0.2f),
            exit = fadeOut() + scaleOut(animationSpec = tween(250), targetScale = 0.1f),
        ) { WearErrorBadge(k) }

        Pop(
            visible = showBadge,
            enter = fadeIn() + scaleIn(animationSpec = spatial, initialScale = 0.15f),
            exit = fadeOut() + scaleOut(animationSpec = tween(250), targetScale = 0.6f),
        ) { WearBadge(phase, progress, k) }
    }
}

@Composable
private fun WearBadge(phase: WPhase, progress: Float, k: Float) {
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

    Box(Modifier.size(148.dp * k), contentAlignment = Alignment.Center) {
        Pop(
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
                .size(106.dp * k)
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value },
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
                    Icon(Icons.Filled.Check, contentDescription = null, tint = content, modifier = Modifier.size(50.dp * k))
                } else {
                    PhoneGlyph(72.dp * k, content, container)
                }
            }
        }
    }
}

@Composable
private fun WearErrorBadge(k: Float) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(106.dp * k)
            .clip(PolygonShape(badgePolygon))
            .background(scheme.errorContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Close, contentDescription = null, tint = scheme.onErrorContainer, modifier = Modifier.size(50.dp * k))
    }
}

/**
 * AnimatedVisibility'yi, dıştaki Column/Box kapsamından bağımsız bir yerde çağırır.
 * (Doğrudan çağrılınca derleyici "implicit receiver" hatası veriyordu.)
 */
@Composable
internal fun Pop(
    visible: Boolean,
    enter: EnterTransition,
    exit: ExitTransition,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(visible = visible, enter = enter, exit = exit, modifier = modifier) { content() }
}
