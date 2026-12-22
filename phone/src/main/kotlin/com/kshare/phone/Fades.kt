package com.kshare.phone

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
                    startIntensity = 1f,
                    endIntensity = 0f,
                )
            }
        }
        .background(
            if (progressive) {
                Brush.verticalGradient(
                    0f to color.copy(alpha = effectiveAlpha),
                    1f to color.copy(alpha = 0f),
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
    val top = resolvedColor.copy(alpha = if (topToBottom) maxAlpha else 0f)
    val bottom = resolvedColor.copy(alpha = if (topToBottom) 0f else maxAlpha)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(Brush.verticalGradient(listOf(top, bottom))),
    )
}
