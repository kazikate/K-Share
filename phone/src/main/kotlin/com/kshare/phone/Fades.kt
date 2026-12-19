package com.kshare.phone

import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.roundToInt

/**
 * Gerçek buzlu cam (frosted glass) efekti.
 * [progressive] true ise yukarıda tam bulanıktan aşağıya doğru şeffaflaşarak erir (sert kesilme olmaz).
 */
fun Modifier.frostedBar(
    hazeState: HazeState,
    color: Color,
    strength: Float = 1f,
    tintAlpha: Float = 0.54f,
    blurRadius: Dp = 22.dp,
    progressive: Boolean = false,
): Modifier {
    val s = strength.coerceIn(0f, 1f)
    if (s <= 0.01f) return this
    val radius = (blurRadius.value * s).coerceAtLeast(1f).dp
    val style = HazeStyle(
        backgroundColor = color,
        tints = listOf(HazeTint(color.copy(alpha = tintAlpha * s))),
        blurRadius = radius,
        noiseFactor = 0.08f * s,
    )
    return this.hazeEffect(state = hazeState, style = style) {
        if (progressive) {
            this.progressive = HazeProgressive.verticalGradient(
                startIntensity = 1f,
                endIntensity = 0f,
            )
        }
    }
}

/**
 * Çizgisiz (dithered) dikey solma katmanı:
 * - 16 adımlı smoothstep eğrisiyle ani geçiş kırılması (Mach band) oluşmaz.
 * - Donanım dithering (isDither = true) sayesinde AMOLED siyah ekranda şeritlenme yapmaz.
 */
@Composable
fun SmoothVerticalScrim(
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 120.dp,
    topToBottom: Boolean = false,
    maxAlpha: Float = 0.95f,
) {
    val baseArgb = color.toArgb()
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val h = size.height
        if (h <= 0f) return@Canvas
        val steps = 16
        val colors = IntArray(steps + 1)
        val positions = FloatArray(steps + 1)
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            positions[i] = t
            val progress = if (topToBottom) 1f - t else t
            val eased = progress * progress * (3f - 2f * progress)
            val alphaInt = (eased * maxAlpha * 255f).roundToInt().coerceIn(0, 255)
            colors[i] = (baseArgb and 0x00FFFFFF) or (alphaInt shl 24)
        }
        drawIntoCanvas { canvas ->
            val paint = Paint().apply {
                isDither = true
                isAntiAlias = true
                shader = LinearGradient(
                    0f, 0f, 0f, h,
                    colors,
                    positions,
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.nativeCanvas.drawRect(0f, 0f, size.width, h, paint)
        }
    }
}
