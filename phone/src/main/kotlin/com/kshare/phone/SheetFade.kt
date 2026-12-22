package com.kshare.phone

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * LazyColumn için üst/alt kenarları kaydırma mesafesine göre kesintisiz
 * ve kademesiz yumuşatan sarmalayıcı (kaydırırken recomposition üretmez).
 */
@Composable
fun SheetScrollFadeBox(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    fadeColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    fadeHeight: Dp = 36.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    SheetScrollFadeBoxImpl(
        topFraction = { rampPx ->
            if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                (listState.firstVisibleItemScrollOffset / rampPx).coerceIn(0f, 1f)
            }
        },
        bottomFraction = { rampPx ->
            if (!listState.canScrollForward) {
                0f
            } else {
                val info = listState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()
                when {
                    last == null -> 0f
                    last.index < info.totalItemsCount - 1 -> 1f
                    else -> {
                        val remaining = (last.offset + last.size + info.afterContentPadding) - info.viewportEndOffset
                        (remaining / rampPx).coerceIn(0f, 1f)
                    }
                }
            }
        },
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
    fadeHeight: Dp = 36.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    SheetScrollFadeBoxImpl(
        topFraction = { rampPx ->
            (scrollState.value / rampPx).coerceIn(0f, 1f)
        },
        bottomFraction = { rampPx ->
            val max = scrollState.maxValue
            if (max <= 0 || max == Int.MAX_VALUE) {
                0f
            } else {
                ((max - scrollState.value) / rampPx).coerceIn(0f, 1f)
            }
        },
        fadeColor = fadeColor,
        fadeHeight = fadeHeight,
        modifier = modifier,
        content = content,
    )
}

@Composable
private fun SheetScrollFadeBoxImpl(
    topFraction: (rampPx: Float) -> Float,
    bottomFraction: (rampPx: Float) -> Float,
    fadeColor: Color,
    fadeHeight: Dp,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.drawWithContent {
            drawContent()
            val h = fadeHeight.toPx().coerceAtMost(size.height * 0.45f)
            if (h <= 1f) return@drawWithContent
            val rampPx = (h * 1.25f).coerceAtLeast(1f)

            val topAlpha = topFraction(rampPx)
            if (topAlpha > 0.005f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.00f to fadeColor.copy(alpha = topAlpha),
                        0.14f to fadeColor.copy(alpha = topAlpha * 0.84f),
                        0.28f to fadeColor.copy(alpha = topAlpha * 0.62f),
                        0.44f to fadeColor.copy(alpha = topAlpha * 0.40f),
                        0.60f to fadeColor.copy(alpha = topAlpha * 0.22f),
                        0.76f to fadeColor.copy(alpha = topAlpha * 0.09f),
                        0.90f to fadeColor.copy(alpha = topAlpha * 0.02f),
                        1.00f to Color.Transparent,
                        startY = 0f,
                        endY = h,
                    ),
                    topLeft = Offset.Zero,
                    size = Size(size.width, h),
                )
            }

            val bottomAlpha = bottomFraction(rampPx)
            if (bottomAlpha > 0.005f) {
                val topY = size.height - h
                drawRect(
                    brush = Brush.verticalGradient(
                        0.00f to Color.Transparent,
                        0.10f to fadeColor.copy(alpha = bottomAlpha * 0.02f),
                        0.24f to fadeColor.copy(alpha = bottomAlpha * 0.09f),
                        0.40f to fadeColor.copy(alpha = bottomAlpha * 0.22f),
                        0.56f to fadeColor.copy(alpha = bottomAlpha * 0.40f),
                        0.72f to fadeColor.copy(alpha = bottomAlpha * 0.62f),
                        0.86f to fadeColor.copy(alpha = bottomAlpha * 0.84f),
                        1.00f to fadeColor.copy(alpha = bottomAlpha),
                        startY = topY,
                        endY = size.height,
                    ),
                    topLeft = Offset(0f, topY),
                    size = Size(size.width, h),
                )
            }
        },
        content = content,
    )
}
