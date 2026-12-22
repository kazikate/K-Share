package com.kshare.phone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

@Composable
internal fun PauseGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val barW = w * 0.26f
        val r = CornerRadius(barW / 2f, barW / 2f)
        drawRoundRect(color, Offset(w * 0.16f, h * 0.14f), Size(barW, h * 0.72f), r)
        drawRoundRect(color, Offset(w * 0.58f, h * 0.14f), Size(barW, h * 0.72f), r)
    }
}

@Composable
internal fun PlayGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.24f, h * 0.14f)
            lineTo(w * 0.84f, h * 0.50f)
            lineTo(w * 0.24f, h * 0.86f)
            close()
        }
        drawPath(p, color)
    }
}

@Composable
internal fun HistoryGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.105f
        val inset = w * 0.14f
        drawArc(
            color = color,
            startAngle = -140f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(w - inset * 2f, h - inset * 2f),
            style = Stroke(width = sw, cap = StrokeCap.Round),
        )
        val arrow = Path().apply {
            moveTo(w * 0.12f, h * 0.20f)
            lineTo(w * 0.14f, h * 0.38f)
            lineTo(w * 0.32f, h * 0.34f)
        }
        drawPath(arrow, color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(color, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.50f, h * 0.30f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.66f, h * 0.58f), sw, StrokeCap.Round)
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
internal fun TextNoteGlyph(size: Dp, color: Color) {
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
internal fun SendDockGlyph(size: Dp, color: Color) {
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
internal fun ReceiveDockGlyph(size: Dp, color: Color) {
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
internal fun FolderMenuGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val r = CornerRadius(w * 0.1f, w * 0.1f)
        drawRoundRect(color, Offset(w * 0.08f, h * 0.20f), Size(w * 0.40f, h * 0.26f), r)
        drawRoundRect(color, Offset(w * 0.08f, h * 0.32f), Size(w * 0.84f, h * 0.50f), r)
    }
}

@Composable
internal fun ImageGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.095f
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.12f, h * 0.16f),
            size = Size(w * 0.76f, h * 0.68f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = Stroke(width = sw),
        )
        drawCircle(color, radius = w * 0.07f, center = Offset(w * 0.34f, h * 0.36f))
        val m = Path().apply {
            moveTo(w * 0.18f, h * 0.74f)
            lineTo(w * 0.44f, h * 0.48f)
            lineTo(w * 0.62f, h * 0.64f)
            lineTo(w * 0.74f, h * 0.54f)
            lineTo(w * 0.84f, h * 0.74f)
            close()
        }
        drawPath(m, color)
    }
}

@Composable
internal fun MusicNoteGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.10f
        drawCircle(color, radius = w * 0.14f, center = Offset(w * 0.36f, h * 0.74f))
        drawLine(color, Offset(w * 0.48f, h * 0.74f), Offset(w * 0.48f, h * 0.20f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.48f, h * 0.20f), Offset(w * 0.78f, h * 0.28f), sw, StrokeCap.Round)
    }
}

@Composable
internal fun AppsGridGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cell = w * 0.34f
        val r = CornerRadius(w * 0.09f, w * 0.09f)
        drawRoundRect(color, Offset(w * 0.12f, h * 0.12f), Size(cell, cell), r)
        drawRoundRect(color, Offset(w * 0.54f, h * 0.12f), Size(cell, cell), r)
        drawRoundRect(color, Offset(w * 0.12f, h * 0.54f), Size(cell, cell), r)
        drawRoundRect(color, Offset(w * 0.54f, h * 0.54f), Size(cell, cell), r)
    }
}
