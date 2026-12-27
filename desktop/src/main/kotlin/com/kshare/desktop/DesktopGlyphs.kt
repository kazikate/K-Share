package com.kshare.desktop

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val cookie9Polygon: RoundedPolygon by lazy {
    RoundedPolygon.star(numVerticesPerRadius = 9, innerRadius = 0.86f, rounding = CornerRounding(0.5f))
}

private val cookie9Cubics by lazy {
    Morph(cookie9Polygon, cookie9Polygon).asCubics(0f)
}

internal val Cookie9SidedShape: Shape = object : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = Path()
        val r = size.minDimension / 2f
        val cx = size.width / 2f
        val cy = size.height / 2f
        cookie9Cubics.forEachIndexed { i, c ->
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

private val loaderShapes: List<RoundedPolygon> by lazy {
    listOf(
        RoundedPolygon.star(numVerticesPerRadius = 8, innerRadius = 0.8f, rounding = CornerRounding(0.4f)),
        RoundedPolygon(numVertices = 5, rounding = CornerRounding(0.35f)),
        RoundedPolygon.star(numVerticesPerRadius = 9, innerRadius = 0.85f, rounding = CornerRounding(0.5f)),
        RoundedPolygon(numVertices = 4, rounding = CornerRounding(0.4f)),
        RoundedPolygon.star(numVerticesPerRadius = 12, innerRadius = 0.75f, rounding = CornerRounding(0.3f)),
    )
}

private val loaderMorphs: List<Morph> by lazy {
    loaderShapes.indices.map { Morph(loaderShapes[it], loaderShapes[(it + 1) % loaderShapes.size]) }
}

@Composable
internal fun ExpressiveLoader(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val transition = rememberInfiniteTransition(label = "desktopLoader")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = loaderMorphs.size.toFloat(),
        animationSpec = infiniteRepeatable(tween(durationMillis = 1100 * loaderMorphs.size, easing = LinearEasing)),
        label = "morph",
    )
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 5000, easing = LinearEasing)),
        label = "rotation",
    )

    Canvas(modifier) {
        val index = t.toInt().coerceIn(0, loaderMorphs.size - 1)
        val frac = (t - index).coerceIn(0f, 1f)
        val p = FastOutSlowInEasing.transform(((frac - 0.3f) / 0.7f).coerceIn(0f, 1f))
        val cubics = loaderMorphs[index].asCubics(p)

        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension / 2f * 0.92f
        val path = Path()
        cubics.forEachIndexed { i, c ->
            if (i == 0) path.moveTo(cx + c.anchor0X * r, cy + c.anchor0Y * r)
            path.cubicTo(
                cx + c.control0X * r, cy + c.control0Y * r,
                cx + c.control1X * r, cy + c.control1Y * r,
                cx + c.anchor1X * r, cy + c.anchor1Y * r,
            )
        }
        path.close()
        rotate(angle, Offset(cx, cy)) { drawPath(path, color) }
    }
}

@Composable
internal fun KShareLogoGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val sw = s * 0.135f
        val arcInset = s * 0.12f
        val arcSize = Size(s - arcInset * 2f, s - arcInset * 2f)
        val topLeft = Offset(arcInset, arcInset)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round)

        drawArc(
            color = color,
            startAngle = 200f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke,
        )
        drawArc(
            color = color,
            startAngle = 20f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke,
        )
        drawCircle(
            color = color,
            radius = s * 0.115f,
            center = Offset(s / 2f, s / 2f),
        )
    }
}

@Composable
internal fun CircularWavyProgressRing(
    progress: Float?,
    wavePhase: Float,
    rotationDeg: Float,
    activeColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 6.dp,
) {
    Canvas(modifier) {
        val sw = strokeWidth.toPx()
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseR = (size.minDimension / 2f) - sw * 1.45f
        val amp = sw * 0.34f
        val waves = 11

        val startDeg = if (progress == null) rotationDeg else -90f
        val sweepDeg = if (progress == null) 245f else (360f * progress.coerceIn(0.03f, 1f))
        val gapDeg = 14f
        val trackSweep = (360f - sweepDeg - gapDeg * 2f).coerceAtLeast(0f)

        if (trackSweep > 2f) {
            drawArc(
                color = trackColor,
                startAngle = startDeg + sweepDeg + gapDeg,
                sweepAngle = trackSweep,
                useCenter = false,
                topLeft = Offset(cx - baseR, cy - baseR),
                size = Size(baseR * 2f, baseR * 2f),
                style = Stroke(width = sw, cap = StrokeCap.Round),
            )
        }

        val segments = (sweepDeg * 1.1f).toInt().coerceAtLeast(48)
        val path = Path()
        for (i in 0..segments) {
            val frac = i.toFloat() / segments.toFloat()
            val deg = startDeg + sweepDeg * frac
            val rad = deg * (PI / 180.0)
            val wave = sin(waves * rad + wavePhase.toDouble()).toFloat()
            val r = baseR + amp * wave
            val x = cx + r * cos(rad).toFloat()
            val y = cy + r * sin(rad).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            color = activeColor,
            style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
internal fun LinearWavyProgressBar(
    progress: Float,
    wavePhase: Float,
    activeColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier
            .fillMaxWidth()
            .height(12.dp),
    ) {
        val sw = 4.dp.toPx()
        val cy = size.height / 2f
        val clamped = progress.coerceIn(0f, 1f)
        val activeEnd = (size.width * clamped).coerceAtLeast(sw)
        val gap = 8.dp.toPx()
        val trackStart = (activeEnd + gap).coerceAtMost(size.width - sw / 2f)

        if (trackStart < size.width - sw) {
            drawLine(
                color = trackColor,
                start = Offset(trackStart, cy),
                end = Offset(size.width - sw / 2f, cy),
                strokeWidth = sw,
                cap = StrokeCap.Round,
            )
        }

        if (clamped < 0.98f) {
            drawCircle(
                color = activeColor,
                radius = sw * 0.5f,
                center = Offset(size.width - sw / 2f, cy),
            )
        }

        if (clamped > 0.005f) {
            val amp = 2.1.dp.toPx()
            val wavelength = 28.dp.toPx()
            val steps = (activeEnd / 2.2f).toInt().coerceAtLeast(16)
            val path = Path()
            for (i in 0..steps) {
                val x = (sw / 2f) + (activeEnd - sw / 2f) * (i.toFloat() / steps.toFloat())
                val y = cy + amp * sin((x / wavelength) * (2.0 * PI) + wavePhase.toDouble()).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = activeColor,
                style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

@Composable
internal fun DesktopReceiveGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.11f
        val st = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.14f), Offset(w * 0.5f, h * 0.62f), strokeWidth = sw, cap = StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(w * 0.28f, h * 0.44f)
            lineTo(w * 0.5f, h * 0.65f)
            lineTo(w * 0.72f, h * 0.44f)
        }
        drawPath(arrow, color, style = st)
        val tray = Path().apply {
            moveTo(w * 0.16f, h * 0.64f)
            lineTo(w * 0.16f, h * 0.80f)
            lineTo(w * 0.84f, h * 0.80f)
            lineTo(w * 0.84f, h * 0.64f)
        }
        drawPath(tray, color, style = st)
    }
}

@Composable
internal fun DesktopSendGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.11f
        val st = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.66f), Offset(w * 0.5f, h * 0.18f), strokeWidth = sw, cap = StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(w * 0.28f, h * 0.36f)
            lineTo(w * 0.5f, h * 0.15f)
            lineTo(w * 0.72f, h * 0.36f)
        }
        drawPath(arrow, color, style = st)
        val tray = Path().apply {
            moveTo(w * 0.16f, h * 0.64f)
            lineTo(w * 0.16f, h * 0.80f)
            lineTo(w * 0.84f, h * 0.80f)
            lineTo(w * 0.84f, h * 0.64f)
        }
        drawPath(tray, color, style = st)
    }
}

@Composable
internal fun StatsBarGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val barW = w * 0.19f
        val r = CornerRadius(barW * 0.45f)
        drawRoundRect(color, Offset(w * 0.14f, h * 0.50f), Size(barW, h * 0.34f), r)
        drawRoundRect(color, Offset(w * 0.405f, h * 0.22f), Size(barW, h * 0.62f), r)
        drawRoundRect(color, Offset(w * 0.67f, h * 0.38f), Size(barW, h * 0.46f), r)
    }
}

@Composable
internal fun QrCodeGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.10f
        val r = CornerRadius(w * 0.08f, w * 0.08f)
        val box = w * 0.30f
        drawRoundRect(color, Offset(w * 0.12f, h * 0.12f), Size(box, box), r, style = Stroke(sw))
        drawRoundRect(color, Offset(w * 0.58f, h * 0.12f), Size(box, box), r, style = Stroke(sw))
        drawRoundRect(color, Offset(w * 0.12f, h * 0.58f), Size(box, box), r, style = Stroke(sw))
        val dot = w * 0.13f
        drawRoundRect(color, Offset(w * 0.56f, h * 0.56f), Size(dot, dot), CornerRadius(dot * 0.3f))
        drawRoundRect(color, Offset(w * 0.76f, h * 0.56f), Size(dot, dot), CornerRadius(dot * 0.3f))
        drawRoundRect(color, Offset(w * 0.56f, h * 0.76f), Size(dot, dot), CornerRadius(dot * 0.3f))
        drawRoundRect(color, Offset(w * 0.76f, h * 0.76f), Size(dot, dot), CornerRadius(dot * 0.3f))
    }
}

@Composable
internal fun PauseGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val barW = w * 0.24f
        val barH = h * 0.68f
        val top = (h - barH) / 2f
        val r = CornerRadius(barW * 0.45f)
        drawRoundRect(color, Offset(w * 0.20f, top), Size(barW, barH), r)
        drawRoundRect(color, Offset(w * 0.56f, top), Size(barW, barH), r)
    }
}

@Composable
internal fun WatchGlyph(glyphSize: Dp, color: Color, bg: Color) {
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
        val screenW = s * 0.96f
        val screenH = s * 0.62f
        val standH = s * 0.14f
        val baseW = s * 0.44f
        val baseH = s * 0.075f
        val totalH = screenH + standH + baseH

        val left = (size.width - screenW) / 2f
        val top = (size.height - totalH) / 2f
        val outerR = CornerRadius(s * 0.11f)

        val standW = s * 0.13f
        drawRect(
            color = color.copy(alpha = 0.72f).compositeOver(bg),
            topLeft = Offset((size.width - standW) / 2f, top + screenH - s * 0.02f),
            size = Size(standW, standH + s * 0.04f),
        )
        drawRoundRect(
            color = color.copy(alpha = 0.88f).compositeOver(bg),
            topLeft = Offset((size.width - baseW) / 2f, top + screenH + standH),
            size = Size(baseW, baseH),
            cornerRadius = CornerRadius(baseH / 2f),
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

        val bezel = s * 0.08f
        val inL = left + bezel
        val inT = top + bezel
        val inW = screenW - bezel * 2f
        val inH = screenH - bezel * 2f
        val inR = CornerRadius(s * 0.04f)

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
