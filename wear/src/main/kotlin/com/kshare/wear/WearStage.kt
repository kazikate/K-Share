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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import kotlin.math.PI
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
        // Çubuğun arkası opak siyah: kaydırılan içerik çubuğun arkasından görünmesin
        val r = d / 2f
        val innerEdge = r - stroke / 2f - 3.dp.toPx()
        val outerEdge = size.minDimension / 2f + 2.dp.toPx()
        val ringR = (innerEdge + outerEdge) / 2f
        drawArc(
            color = Color.Black, startAngle = 0f, sweepAngle = 360f, useCenter = false,
            topLeft = Offset(size.width / 2f - ringR, size.height / 2f - ringR),
            size = Size(ringR * 2f, ringR * 2f),
            style = Stroke(width = outerEdge - innerEdge),
        )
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

/**
 * ScreenScaffold'un edge butonu olarak kullanılır (M3 Expressive giriş animasyonu scaffold'dan gelir).
 * [visible] false ise buton görünmez ve tıklanamaz; true olunca yumuşakça belirir.
 */
internal fun wifiEdge(ctx: android.content.Context, visible: Boolean = true): @Composable BoxScope.() -> Unit = {
    val a by animateFloatAsState(if (visible) 1f else 0f, tween(250), label = "wifiEdgeAlpha")
    EdgeButton(
        onClick = { openWifi(ctx) },
        enabled = visible,
        modifier = Modifier.graphicsLayer { alpha = a },
    ) { Text("Wi-Fi ayarları") }
}

/** Aktarım sırasında altta beliren yuvarlak "iptal" düğmesi (gönder okuyla aynı boyut ve yaylı giriş). */
@Composable
internal fun CancelFab(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 500f),
        label = "cancelPress",
    )
    Box(
        modifier
            .size(52.dp)
            .graphicsLayer {
                val sc = 1f - 0.12f * press
                scaleX = sc
                scaleY = sc
            }
            .clip(CircleShape)
            .background(scheme.errorContainer)
            .clickable(interactionSource = interaction, indication = null) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Close,
            contentDescription = "İptal",
            tint = scheme.onErrorContainer,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer { rotationZ = 90f * press },
        )
    }
}

// ---------- Hero ekranı yerleşimi ----------
// Tüm değerler ekran yüksekliğinin oranıdır (0 = en üst, 1 = en alt).
// Rakamları değiştirerek konumları buradan ince ayarlayabilirsin.

/** Ikon merkezi: bekleme hali (Wi-Fi butonu yok). */
private const val ICON_Y_REST = 0.360f
/** Ikon merkezi: Wi-Fi butonu tam çıkmışken (ya da aktarım sırasında). */
private const val ICON_Y_END = 0.271f
/** Ikon ölçeği: Wi-Fi butonu tam çıkmışken (bekleme halinde 1). */
private const val ICON_SCALE_END = 0.85f
/** Yazının ÜST kenarı: bekleme hali. */
private const val TEXT_Y_REST = 0.677f
/** Yazının ÜST kenarı: Wi-Fi butonu tam çıkmışken (ya da aktarım sırasında). */
private const val TEXT_Y_END = 0.494f
/** Butonun tam çıkması için gereken parmak kaydırması (ekran yüksekliği oranı). */
private const val REVEAL_RANGE = 0.20f

/** Gelen istek (dock) hali: ikon küçülüp yukarı oturur, yazı altına gelir, ✕/✓ butonları en altta. */
private const val ICON_Y_DOCK = 0.175f
private const val ICON_SCALE_DOCK = 0.58f
private const val TEXT_Y_DOCK = 0.325f

private fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/**
 * İkon + yazı + (kaydırınca çıkan) Wi-Fi edge butonu.
 *
 * Parmak hareketi [scrolled] değerini (px) değiştirir; ikon ve yazı bu değere göre çizim aşamasında
 * (graphicsLayer) konumlanır, yani kaydırırken yeniden kompozisyon olmaz. Arkadaki görünmez
 * TransformingLazyColumn aynı miktarda kaydırılır; böylece ScreenScaffold'un edge butonu kendi
 * M3 Expressive giriş animasyonuyla (liste sonuna gelince) belirir.
 *
 *  - [wifiEnabled]: parmakla kaydırıp Wi-Fi butonunu çıkarmaya izin verir.
 *  - [compact]: ikon/yazı, buton çıkmış haldeki yukarı konuma yaylanarak oturur (aktarım sırasında,
 *    altta [onCancel] düğmesi için yer açar).
 *  - [autoReveal]: Wi-Fi butonu kendiliğinden çıkar (Bluetooth'a düşünce).
 *  - [dock]: gelen istek hali; kaydırma kapanır, ikon %58'e küçülür.
 *  - [onCancel]: verilirse altta yuvarlak iptal düğmesi gösterilir (Wi-Fi butonu çıkınca gizlenir).
 *  - [actionLabel]/[onAction]: verilirse edge butonu Wi-Fi yerine bu eylemi (ör. "Yeniden dene", "Bitti")
 *    gösterir; ikon yukarı oturur ve buton M3 Expressive animasyonuyla kendiliğinden çıkar (kaydırma kapanır).
 *  - [endScale]/[endCenterY]: yukarı oturmuş (buton çıkmış / compact) halin ikon ölçeği ve merkezi.
 *    Halkalı ikon (bağlanma/gönderme) daha büyük göründüğü için yazıya binmesin diye daha küçük verilir.
 */
@Composable
internal fun HeroListScreen(
    icon: @Composable () -> Unit,
    text: @Composable () -> Unit,
    wifiEnabled: Boolean = true,
    dock: Boolean = false,
    compact: Boolean = false,
    autoReveal: Boolean = false,
    onCancel: (() -> Unit)? = null,
    onIconTap: (() -> Unit)? = null,
    endScale: Float = ICON_SCALE_END,
    endCenterY: Float = ICON_Y_END,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val ctx = LocalContext.current
    val listState = rememberTransformingLazyColumnState()
    val settle = spring<Float>(dampingRatio = 0.85f, stiffness = 260f)
    val dockAnim = animateFloatAsState(if (dock) 1f else 0f, settle, label = "heroDock")
    val compactAnim = animateFloatAsState(if (compact) 1f else 0f, settle, label = "heroCompact")
    val wifiAnim = animateFloatAsState(if (wifiEnabled && !dock) 1f else 0f, tween(220), label = "heroWifi")
    val endScaleAnim = animateFloatAsState(endScale, settle, label = "heroEndScale")
    val endYAnim = animateFloatAsState(endCenterY, settle, label = "heroEndY")

    // Kaydırma miktarı (px): 0 .. range. Tüm hareket bu değere bağlıdır.
    val scrolled = remember { mutableFloatStateOf(0f) }
    val range = remember { mutableFloatStateOf(1f) }
    val scrollState = rememberScrollableState { delta ->
        val old = scrolled.floatValue
        val new = (old - delta).coerceIn(0f, range.floatValue)
        scrolled.floatValue = new
        old - new // tüketilen miktar (delta ile aynı işaretli)
    }

    /** 0 = hiç kaydırılmadı, 1 = sonuna kadar kaydırıldı. */
    fun reveal(): Float = (scrolled.floatValue / range.floatValue).coerceIn(0f, 1f)
    val edgeEnabled by remember { derivedStateOf { reveal() > 0.3f } }
    val atEnd by remember { derivedStateOf { reveal() >= 0.5f } }

    // Gelen istek gelince ya da Wi-Fi butonu devre dışı kalınca kaydırma başa döner
    LaunchedEffect(dock, wifiEnabled) {
        if ((dock || !wifiEnabled) && scrolled.floatValue > 0f) {
            scrollState.animateScrollBy(scrolled.floatValue, settle)
        }
    }
    // Bluetooth'a düşünce buton kendiliğinden çıkar
    LaunchedEffect(autoReveal) {
        if (autoReveal) {
            delay(300)
            val remaining = range.floatValue - scrolled.floatValue
            if (remaining > 0f) scrollState.animateScrollBy(-remaining, settle)
        } else if (scrolled.floatValue > 0f) {
            // Otomatik çıkan buton işini bitirince (ör. "Yeniden dene" basıldı) yumuşakça geri çekilir
            scrollState.animateScrollBy(scrolled.floatValue, settle)
        }
    }

    ScreenScaffold(
        scrollState = listState,
        scrollIndicator = {},
        edgeButton = {
            EdgeButton(
                onClick = { if (onAction != null) onAction() else openWifi(ctx) },
                enabled = edgeEnabled && wifiAnim.value > 0.5f,
                modifier = Modifier.graphicsLayer {
                    // Beklerken kesinlikle görünmesin; kaydırdıkça belirsin
                    val gate = ((reveal() - 0.3f) / 0.25f).coerceIn(0f, 1f)
                    alpha = gate * wifiAnim.value
                },
            ) { Text(actionLabel ?: "Wi-Fi ayarları") }
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val hPx = constraints.maxHeight.toFloat()
            val rangePx = hPx * REVEAL_RANGE
            SideEffect { range.floatValue = rangePx }

            // Scaffold, edge butonu için listenin altında boşluk ayırır ve butonu bu boşluk görününce
            // açar. Bu yüzden sürücü liste scaffold'un padding'ini kullanmalı; liste toplam kaydırması
            // (tlcRange) butonun açılma bölgesinin son %60'ına denk gelecek şekilde ayarlanır.
            val padTopPx = with(density) { padding.calculateTopPadding().toPx() }
            val padBottomPx = with(density) { padding.calculateBottomPadding().toPx() }
            val tlcRange = maxOf(rangePx, padBottomPx / 0.6f)
            val itemH = with(density) { maxOf(hPx + tlcRange - padTopPx - padBottomPx, 1f).toDp() }

            /** Konum/ölçek ilerlemesi: kaydırmadan ya da compact modundan hangisi büyükse. */
            fun progress(): Float = maxOf(reveal(), compactAnim.value)

            // Görünmez sürücü liste: kaydırma miktarını aynen yansıtır (edge butonu bu belirletir)
            LaunchedEffect(rangePx, tlcRange) {
                var applied = 0f
                snapshotFlow { scrolled.floatValue }.collect { sc ->
                    val f = (sc / rangePx).coerceIn(0f, 1f)
                    val d = if (f >= 0.999f) 100_000f else f * tlcRange - applied
                    if (d != 0f) applied += listState.scrollBy(d)
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    // Dokunuşları listeye ulaştırma: kaydırmayı yalnızca aşağıdaki katman yönetir
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    },
            ) {
                TransformingLazyColumn(state = listState, contentPadding = padding) {
                    item { Spacer(Modifier.fillMaxWidth().height(itemH)) }
                }
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .scrollable(
                        state = scrollState,
                        orientation = Orientation.Vertical,
                        enabled = wifiEnabled && !dock && actionLabel == null,
                    ),
            ) {
                // ikon
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .size(150.dp)
                        .graphicsLayer {
                            val f = progress()
                            val d = dockAnim.value
                            val centerY = mix(mix(ICON_Y_REST, endYAnim.value, f), ICON_Y_DOCK, d) * hPx
                            val sc = mix(mix(1f, endScaleAnim.value, f), ICON_SCALE_DOCK, d)
                            translationY = centerY - size.height / 2f
                            scaleX = sc
                            scaleY = sc
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = onIconTap != null,
                        ) { onIconTap?.invoke() },
                    contentAlignment = Alignment.Center,
                ) { icon() }

                // yazı (üst kenarı hedef konuma oturur)
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .graphicsLayer {
                            val f = progress()
                            val d = dockAnim.value
                            translationY = mix(mix(TEXT_Y_REST, TEXT_Y_END, f), TEXT_Y_DOCK, d) * hPx
                        },
                    contentAlignment = Alignment.TopCenter,
                ) { text() }

                // iptal düğmesi: Bluetooth'a düşünce (Wi-Fi butonu çıkarken) geri çekilir
                Pop(
                    visible = onCancel != null && !autoReveal && !atEnd && !dock,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
                    enter = fadeIn() + scaleIn(animationSpec = spring(dampingRatio = 0.5f, stiffness = 400f), initialScale = 0.3f),
                    exit = fadeOut() + scaleOut(targetScale = 0.3f),
                ) { CancelFab(onClick = { onCancel?.invoke() }) }

                overlay()
            }
        }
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
    onCancel: () -> Unit,
) {
    val transferring = phase == WPhase.Connecting || phase == WPhase.Sending
    val finished = phase == WPhase.NotFound || phase == WPhase.Done
    // Tüm fazlar aynı hero içinde kalır: ikon, yazı ve alt buton birbirine yumuşakça dönüşür (sert geçiş yok)
    HeroListScreen(
        icon = { PeerIcon(phase, progress, 1f) },
        text = { PeerText(phase, peerName, progress, slow, error) },
        // Aktarım sırasında Wi-Fi butonu yalnızca Bluetooth'a düşünce (yavaşlayınca) çıkar
        wifiEnabled = !transferring || slow,
        compact = transferring || finished,
        autoReveal = slow || finished,
        onCancel = if (transferring) onCancel else null,
        onIconTap = if (phase == WPhase.Found) onTap else null,
        // Halka (ilerleme) ikonun dışına taştığı için aktarım sırasında ikon biraz küçük ve yukarıda durur;
        // bulunamadı/bitti hallerinde halka yok, ikon daha büyük durur
        endScale = when {
            transferring -> 0.70f
            finished -> 0.92f
            else -> ICON_SCALE_END
        },
        endCenterY = when {
            transferring -> 0.24f
            finished -> 0.255f
            else -> ICON_Y_END
        },
        actionLabel = when (phase) {
            WPhase.NotFound -> "Yeniden dene"
            WPhase.Done -> "Bitti"
            else -> null
        },
        onAction = when (phase) {
            WPhase.NotFound -> onRetry
            WPhase.Done -> onDone
            else -> null
        },
    )
}

@Composable
private fun PeerText(phase: WPhase, peerName: String?, progress: Float, slow: Boolean, error: String?) {
    val name = peerName ?: ""
    Column(
        Modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Faz değişince yazı yumuşakça değişir (yüzde her güncellendiğinde değil, sadece faz değişince)
        AnimatedContent(
            targetState = phase,
            transitionSpec = {
                fadeIn(tween(240, delayMillis = 100)) togetherWith fadeOut(tween(100))
            },
            label = "peerLabel",
        ) { ph ->
            val label = when (ph) {
                WPhase.Searching -> "Cihaz aranıyor…"
                WPhase.NotFound -> "Cihaz bulunamadı"
                WPhase.Found -> name
                WPhase.Connecting -> "$name\nBağlanıyor…"
                WPhase.Sending -> "$name\n%${(progress * 100).toInt()}"
                WPhase.Done -> "$name\nGönderildi"
            }
            Text(label, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (slow) {
            Text(
                "Bluetooth, yavaş. Wi-Fi'ye geç",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
        // Uyarılar (bağlantı koptu, reddedildi, iptal edildi...) telefondaki gibi kırmızı tonunda
        Pop(
            visible = error != null,
            enter = fadeIn(tween(300, delayMillis = 200)),
            exit = fadeOut(tween(120)),
        ) {
            Text(
                error.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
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
                .size(148.dp * k)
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
                    Icon(Icons.Filled.Check, contentDescription = null, tint = content, modifier = Modifier.size(70.dp * k))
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
            .size(148.dp * k) // kırmızı rozet (ilk değer 106)
            .clip(PolygonShape(badgePolygon))
            .background(scheme.errorContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Close, contentDescription = null, tint = scheme.onErrorContainer, modifier = Modifier.size(70.dp * k)) // çarpı (ilk değer 50)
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
