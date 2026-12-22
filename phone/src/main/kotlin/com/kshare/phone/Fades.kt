package com.kshare.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeEffect

internal fun Modifier.frostedBar(
    hazeState: HazeState,
    color: Color,
    strength: Float = 1f,
    tintAlpha: Float = 0.56f,
    blurRadius: Dp = 20.dp,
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
        .hazeEffect(state = hazeState, style = style)
        .background(color.copy(alpha = effectiveAlpha))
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

@Composable
internal fun SheetScrollFadeBox(
    listState: LazyListState,
    fadeColor: Color,
    modifier: Modifier = Modifier,
    fadeHeight: Dp = 24.dp,
    content: @Composable () -> Unit,
) {
    val resolvedFadeColor = if (fadeColor == Color.Unspecified) {
        MaterialTheme.colorScheme.background
    } else {
        fadeColor
    }
    val showTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 4
        }
    }
    val showBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && lastVisible < total - 1
        }
    }

    Box(modifier = modifier) {
        content()
        if (showTop) {
            SmoothVerticalScrim(
                color = resolvedFadeColor,
                height = fadeHeight,
                topToBottom = true,
                maxAlpha = 0.92f,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
        if (showBottom) {
            SmoothVerticalScrim(
                color = resolvedFadeColor,
                height = fadeHeight,
                topToBottom = false,
                maxAlpha = 0.92f,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
