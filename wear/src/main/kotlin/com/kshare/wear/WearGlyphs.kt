package com.kshare.wear

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.LocalContentColor
import androidx.wear.compose.material3.MaterialTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun CurvedPageIndicator(
    count: Int,
    currentPosition: () -> Float,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val activeColor = scheme.primary
    val inactiveColor = scheme.onSurface.copy(alpha = 0.28f)

    Canvas(modifier.fillMaxSize()) {
        if (count <= 1) return@Canvas
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension / 2f - 7.dp.toPx()
        val pos = currentPosition().coerceIn(0f, (count - 1).toFloat())

        if (count <= 6) {
            val stepDeg = 10f
            val startDeg = -((count - 1) * stepDeg) / 2f
            val dotRadius = 2.4.dp.toPx()
            val activeRadius = 3.2.dp.toPx()

            for (i in 0 until count) {
                val rad = (startDeg + i * stepDeg) * (PI / 180.0)
                val x = cx + (r * cos(rad)).toFloat()
                val y = cy + (r * sin(rad)).toFloat()
                drawCircle(color = inactiveColor, radius = dotRadius, center = Offset(x, y))
            }

            val activeRad = (startDeg + pos * stepDeg) * (PI / 180.0)
            val ax = cx + (r * cos(activeRad)).toFloat()
            val ay = cy + (r * sin(activeRad)).toFloat()
            drawCircle(color = activeColor, radius = activeRadius, center = Offset(ax, ay))
        } else {
            val trackSpan = 56f
            val startDeg = -trackSpan / 2f
            val strokeW = 4.dp.toPx()
            val tl = Offset(cx - r, cy - r)
            val sz = Size(r * 2f, r * 2f)
            drawArc(
                color = inactiveColor,
                startAngle = startDeg,
                sweepAngle = trackSpan,
                useCenter = false,
                topLeft = tl,
                size = sz,
                style = Stroke(width = strokeW, cap = StrokeCap.Round),
            )
            val thumbSpan = (trackSpan / count).coerceAtLeast(10f)
            val thumbStart = startDeg + (pos / (count - 1)) * (trackSpan - thumbSpan)
            drawArc(
                color = activeColor,
                startAngle = thumbStart,
                sweepAngle = thumbSpan,
                useCenter = false,
                topLeft = tl,
                size = sz,
                style = Stroke(width = strokeW, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
internal fun PeerWatchGlyph(glyphSize: Dp, color: Color, bg: Color) {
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
internal fun PeerPhoneGlyph(glyphSize: Dp, color: Color, bg: Color) {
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
internal fun NoteGlyph(size: Dp = 20.dp, color: Color = LocalContentColor.current) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.095f
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.16f, h * 0.12f),
            size = Size(w * 0.68f, h * 0.76f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = Stroke(sw),
        )
        drawLine(color, Offset(w * 0.30f, h * 0.36f), Offset(w * 0.70f, h * 0.36f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.30f, h * 0.52f), Offset(w * 0.70f, h * 0.52f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.30f, h * 0.68f), Offset(w * 0.54f, h * 0.68f), sw, StrokeCap.Round)
    }
}

@Composable
internal fun CopyGlyph(size: Dp = 20.dp, color: Color = LocalContentColor.current) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.10f
        val r = CornerRadius(w * 0.12f, w * 0.12f)
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.30f, h * 0.26f),
            size = Size(w * 0.56f, h * 0.62f),
            cornerRadius = r,
            style = Stroke(width = sw),
        )
        val back = Path().apply {
            moveTo(w * 0.64f, h * 0.22f)
            lineTo(w * 0.64f, h * 0.18f)
            quadraticTo(w * 0.64f, h * 0.12f, w * 0.56f, h * 0.12f)
            lineTo(w * 0.22f, h * 0.12f)
            quadraticTo(w * 0.14f, h * 0.12f, w * 0.14f, h * 0.20f)
            lineTo(w * 0.14f, h * 0.66f)
            quadraticTo(w * 0.14f, h * 0.74f, w * 0.22f, h * 0.74f)
            lineTo(w * 0.26f, h * 0.74f)
        }
        drawPath(back, color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun LinkGlyph(size: Dp = 20.dp, color: Color = LocalContentColor.current) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.105f
        val st = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val leftLoop = Path().apply {
            moveTo(w * 0.44f, h * 0.34f)
            lineTo(w * 0.30f, h * 0.34f)
            cubicTo(w * 0.14f, h * 0.34f, w * 0.14f, h * 0.66f, w * 0.30f, h * 0.66f)
            lineTo(w * 0.44f, h * 0.66f)
        }
        val rightLoop = Path().apply {
            moveTo(w * 0.56f, h * 0.34f)
            lineTo(w * 0.70f, h * 0.34f)
            cubicTo(w * 0.86f, h * 0.34f, w * 0.86f, h * 0.66f, w * 0.70f, h * 0.66f)
            lineTo(w * 0.56f, h * 0.66f)
        }
        drawPath(leftLoop, color, style = st)
        drawPath(rightLoop, color, style = st)
        drawLine(color, Offset(w * 0.36f, h * 0.50f), Offset(w * 0.64f, h * 0.50f), sw, StrokeCap.Round)
    }
}

@Composable
internal fun SendGlyph(size: Dp = 22.dp, color: Color = LocalContentColor.current) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.105f
        val st = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.64f), Offset(w * 0.5f, h * 0.16f), strokeWidth = stroke, cap = StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.27f, h * 0.39f)
            lineTo(w * 0.50f, h * 0.16f)
            lineTo(w * 0.73f, h * 0.39f)
        }
        drawPath(head, color, style = st)
        val tray = Path().apply {
            moveTo(w * 0.18f, h * 0.64f)
            lineTo(w * 0.18f, h * 0.78f)
            quadraticTo(w * 0.18f, h * 0.84f, w * 0.25f, h * 0.84f)
            lineTo(w * 0.75f, h * 0.84f)
            quadraticTo(w * 0.82f, h * 0.84f, w * 0.82f, h * 0.78f)
            lineTo(w * 0.82f, h * 0.64f)
        }
        drawPath(tray, color, style = st)
    }
}

@Composable
internal fun ReceiveGlyph(size: Dp = 22.dp, color: Color = LocalContentColor.current) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.105f
        val st = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.16f), Offset(w * 0.5f, h * 0.62f), strokeWidth = stroke, cap = StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.27f, h * 0.40f)
            lineTo(w * 0.50f, h * 0.63f)
            lineTo(w * 0.73f, h * 0.40f)
        }
        drawPath(head, color, style = st)
        val tray = Path().apply {
            moveTo(w * 0.18f, h * 0.64f)
            lineTo(w * 0.18f, h * 0.78f)
            quadraticTo(w * 0.18f, h * 0.84f, w * 0.25f, h * 0.84f)
            lineTo(w * 0.75f, h * 0.84f)
            quadraticTo(w * 0.82f, h * 0.84f, w * 0.82f, h * 0.78f)
            lineTo(w * 0.82f, h * 0.64f)
        }
        drawPath(tray, color, style = st)
    }
}

@Composable
internal fun FolderGlyph(size: Dp = 22.dp, color: Color = LocalContentColor.current) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.12f, h * 0.26f)
            quadraticTo(w * 0.12f, h * 0.18f, w * 0.20f, h * 0.18f)
            lineTo(w * 0.40f, h * 0.18f)
            quadraticTo(w * 0.44f, h * 0.18f, w * 0.47f, h * 0.22f)
            lineTo(w * 0.52f, h * 0.28f)
            lineTo(w * 0.80f, h * 0.28f)
            quadraticTo(w * 0.88f, h * 0.28f, w * 0.88f, h * 0.36f)
            lineTo(w * 0.88f, h * 0.74f)
            quadraticTo(w * 0.88f, h * 0.82f, w * 0.80f, h * 0.82f)
            lineTo(w * 0.20f, h * 0.82f)
            quadraticTo(w * 0.12f, h * 0.82f, w * 0.12f, h * 0.74f)
            close()
        }
        drawPath(path, color)
    }
}
