package com.kshare.phone

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeEffect

// Üst kısımda blur'u güçlü tutar, alt kenara inerken yatay teğetle sıfıra eritir (sınır çizgisi bırakmaz).
private val ProgressiveFadeEasing = CubicBezierEasing(0.55f, 0f, 0.75f, 1f)

internal fun Modifier.frostedBar(
    hazeState: HazeState,
    color: Color,
    strength: Float = 1f,
    tintAlpha: Float = 0.56f,
    blurRadius: Dp = 20.dp,
    progressive: Boolean = false,
): Modifier {
    val clampedStrength = strength.coerceIn(0f, 1f)
    if (clampedStrength <= 0.001f || color == Color.Unspecified) {
        return this
    }
    val effectiveAlpha = (tintAlpha * clampedStrength).coerceIn(0f, 0.92f)
    val style = HazeStyle(
        backgroundColor = color,
        tint = null,
        blurRadius = blurRadius * clampedStrength,
        noiseFactor = 0f,
    )
    return this
        .hazeEffect(state = hazeState, style = style) {
            if (progressive) {
                this.progressive = HazeProgressive.verticalGradient(
                    easing = ProgressiveFadeEasing,
                    startIntensity = 1f,
                    endIntensity = 0f,
                )
            }
        }
        .background(
            if (progressive) {
                Brush.verticalGradient(
                    0.00f to color.copy(alpha = effectiveAlpha),
                    0.45f to color.copy(alpha = effectiveAlpha * 0.92f),
                    0.68f to color.copy(alpha = effectiveAlpha * 0.62f),
                    0.84f to color.copy(alpha = effectiveAlpha * 0.24f),
                    0.94f to color.copy(alpha = effectiveAlpha * 0.05f),
                    1.00f to color.copy(alpha = 0f),
                )
            } else {
                Brush.verticalGradient(
                    listOf(
                        color.copy(alpha = effectiveAlpha),
                        color.copy(alpha = effectiveAlpha),
                    ),
                )
            },
        )
}

@Composable
internal fun SmoothVerticalScrim(
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 32.dp,
    topToBottom: Boolean = true,
    maxAlpha: Float = 0.92f,
) {
    val resolvedColor = if (color == Color.Unspecified) MaterialTheme.colorScheme.background else color
    val brush = if (topToBottom) {
        Brush.verticalGradient(
            0.00f to resolvedColor.copy(alpha = maxAlpha),
            0.35f to resolvedColor.copy(alpha = maxAlpha * 0.76f),
            0.64f to resolvedColor.copy(alpha = maxAlpha * 0.36f),
            0.84f to resolvedColor.copy(alpha = maxAlpha * 0.11f),
            0.94f to resolvedColor.copy(alpha = maxAlpha * 0.02f),
            1.00f to resolvedColor.copy(alpha = 0f),
        )
    } else {
        Brush.verticalGradient(
            0.00f to resolvedColor.copy(alpha = 0f),
            0.06f to resolvedColor.copy(alpha = maxAlpha * 0.02f),
            0.16f to resolvedColor.copy(alpha = maxAlpha * 0.11f),
            0.36f to resolvedColor.copy(alpha = maxAlpha * 0.36f),
            0.65f to resolvedColor.copy(alpha = maxAlpha * 0.76f),
            1.00f to resolvedColor.copy(alpha = maxAlpha),
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(brush),
    )
}
