package com.kshare.phone

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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

/**
 * LazyColumn için üst/alt kenarları [fadeColor] rengine doğru yumuşatan sarmalayıcı.
 * Yalnızca ilgili yönde kaydırılacak içerik varken görünür.
 */
@Composable
fun SheetScrollFadeBox(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    fadeColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    fadeHeight: Dp = 28.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val showTop by remember(listState) { derivedStateOf { listState.canScrollBackward } }
    val showBottom by remember(listState) { derivedStateOf { listState.canScrollForward } }
    SheetScrollFadeBoxImpl(
        showTop = showTop,
        showBottom = showBottom,
        fadeColor = fadeColor,
        fadeHeight = fadeHeight,
        modifier = modifier,
        content = content,
    )
}

/**
 * verticalScroll(ScrollState) kullanan alanlar için aynı yumuşak kenar sarmalayıcısı.
 */
@Composable
fun SheetScrollFadeBox(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    fadeColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    fadeHeight: Dp = 28.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val showTop by remember(scrollState) { derivedStateOf { scrollState.canScrollBackward } }
    val showBottom by remember(scrollState) { derivedStateOf { scrollState.canScrollForward } }
    SheetScrollFadeBoxImpl(
        showTop = showTop,
        showBottom = showBottom,
        fadeColor = fadeColor,
        fadeHeight = fadeHeight,
        modifier = modifier,
        content = content,
    )
}

@Composable
private fun SheetScrollFadeBoxImpl(
    showTop: Boolean,
    showBottom: Boolean,
    fadeColor: Color,
    fadeHeight: Dp,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val topAlpha by animateFloatAsState(if (showTop) 1f else 0f, tween(180), label = "sheetTopFade")
    val bottomAlpha by animateFloatAsState(if (showBottom) 1f else 0f, tween(180), label = "sheetBotFade")

    Box(modifier = modifier) {
        content()

        if (topAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(fadeHeight)
                    .background(
                        Brush.verticalGradient(
                            0.0f to fadeColor.copy(alpha = topAlpha),
                            0.45f to fadeColor.copy(alpha = topAlpha * 0.65f),
                            1.0f to Color.Transparent,
                        ),
                    ),
            )
        }

        if (bottomAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(fadeHeight)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.55f to fadeColor.copy(alpha = bottomAlpha * 0.65f),
                            1.0f to fadeColor.copy(alpha = bottomAlpha),
                        ),
                    ),
            )
        }
    }
}
