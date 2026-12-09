package com.kshare.wear

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.wear.compose.material3.MaterialTheme

private val shapes: List<RoundedPolygon> by lazy {
    listOf(
        RoundedPolygon.star(numVerticesPerRadius = 8, innerRadius = 0.8f, rounding = CornerRounding(0.4f)),
        RoundedPolygon(numVertices = 5, rounding = CornerRounding(0.35f)),
        RoundedPolygon.star(numVerticesPerRadius = 9, innerRadius = 0.85f, rounding = CornerRounding(0.5f)),
        RoundedPolygon(numVertices = 4, rounding = CornerRounding(0.4f)),
        RoundedPolygon.star(numVerticesPerRadius = 12, innerRadius = 0.75f, rounding = CornerRounding(0.3f)),
    )
}

private val morphs: List<Morph> by lazy {
    shapes.indices.map { Morph(shapes[it], shapes[(it + 1) % shapes.size]) }
}

/** Material 3 Expressive tarzı: dönen ve şekil değiştiren yükleme göstergesi. */
@Composable
fun ExpressiveLoader(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val transition = rememberInfiniteTransition(label = "loader")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = morphs.size.toFloat(),
        animationSpec = infiniteRepeatable(tween(durationMillis = 1100 * morphs.size, easing = LinearEasing)),
        label = "morph",
    )
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 5000, easing = LinearEasing)),
        label = "rotation",
    )

    Canvas(modifier) {
        val index = t.toInt().coerceIn(0, morphs.size - 1)
        val frac = (t - index).coerceIn(0f, 1f)
        val p = FastOutSlowInEasing.transform(((frac - 0.3f) / 0.7f).coerceIn(0f, 1f))
        val cubics = morphs[index].asCubics(p)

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
