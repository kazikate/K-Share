package com.kshare.phone

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import kotlinx.coroutines.launch

// Videodaki splash: yedi çıkıntılı "cookie" rozet, içindeki glif ile birlikte döner,
// arkasında solan yankı izleri bırakır; çıkışta küçülerek solar.

private const val TRAIL_COUNT = 7
private const val TRAIL_STEP_DEG = 3.4f
private const val TRAIL_ALPHA = 0.5f

private val splashPolygon: RoundedPolygon by lazy {
    RoundedPolygon.star(numVerticesPerRadius = 7, innerRadius = 0.82f, rounding = CornerRounding(0.55f))
}

/** Birim yarıçaplı (merkez 0,0) rozet yolu. */
private val splashUnitPath: Path by lazy {
    val path = Path()
    Morph(splashPolygon, splashPolygon).asCubics(0f).forEachIndexed { i, c ->
        if (i == 0) path.moveTo(c.anchor0X, c.anchor0Y)
        path.cubicTo(c.control0X, c.control0Y, c.control1X, c.control1Y, c.anchor1X, c.anchor1Y)
    }
    path.close()
    path
}

private fun DrawScope.drawBadge(center: Offset, radius: Float, degrees: Float, color: Color) {
    withTransform({
        translate(center.x, center.y)
        rotate(degrees, Offset.Zero)
        scale(radius, radius, Offset.Zero)
    }) { drawPath(splashUnitPath, color) }
}

/**
 * Sistem splash'inin yerine geçen, uygulamanın ilk karesinden itibaren görünen splash.
 * [androidx.compose.animation.AnimatedVisibility] içinde kullanılır; çıkışta rozet küçülür, zemin solar.
 */
@Composable
internal fun AnimatedVisibilityScope.KShareSplash(
    badgeSize: Dp = 136.dp,
    brandSize: Dp = 28.dp,
    brandBottom: Dp = 32.dp,
) {
    val scheme = MaterialTheme.colorScheme

    val exitScale = transition.animateFloat(
        transitionSpec = { tween(320, easing = FastOutSlowInEasing) },
        label = "splashExit",
    ) { if (it == EnterExitState.Visible) 1f else 0.78f }

    val enterScale = remember { Animatable(0.55f) }
    val enterSpin = remember { Animatable(-150f) }
    LaunchedEffect(Unit) {
        launch { enterScale.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 260f)) }
        enterSpin.animateTo(0f, tween(1000, easing = FastOutSlowInEasing))
    }
    val drift = rememberInfiniteTransition(label = "splashDrift").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "drift",
    )

    Box(Modifier.fillMaxSize().background(scheme.background)) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(badgeSize)
                .graphicsLayer {
                    val s = enterScale.value * exitScale.value
                    scaleX = s
                    scaleY = s
                },
            contentAlignment = Alignment.Center,
        ) {
            val badgeColor = scheme.primary
            Canvas(Modifier.fillMaxSize()) {
                val angle = enterSpin.value + drift.value
                val r = size.minDimension / 2f
                for (i in TRAIL_COUNT downTo 1) {
                    val a = TRAIL_ALPHA * (1f - (i - 1f) / TRAIL_COUNT)
                    drawBadge(center, r, angle - i * TRAIL_STEP_DEG, badgeColor.copy(alpha = a))
                }
                drawBadge(center, r, angle, badgeColor)
            }
            val glyphSize = badgeSize * 0.52f
            Box(Modifier.graphicsLayer { rotationZ = enterSpin.value + drift.value }) {
                SplashGlyph(glyphSize, scheme.onPrimary)
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = brandBottom)
                .size(brandSize)
                .clip(CircleShape)
                .background(scheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            SplashGlyph(brandSize * 0.64f, scheme.onPrimaryContainer)
        }
    }
}

@Composable
private fun SplashGlyph(glyphSize: Dp, color: Color) {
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
