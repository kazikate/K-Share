package com.kshare.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Üst çubuğun arkasını [color] ile boyar ve çubuğun alt kenarından aşağı doğru yumuşakça solduran
 * bir geçiş ekler: içerik çubuğun altında "çat" diye kesilmek yerine renge karışarak kaybolur.
 * [fraction] 0..1 arası (0 = görünmez). Çubuğun kendi container rengi şeffaf olmalı.
 */
fun Modifier.topBarFade(
    color: Color,
    fadeHeight: Dp = 28.dp,
    fraction: () -> Float,
): Modifier = this.drawBehind {
    val a = fraction().coerceIn(0f, 1f) * 0.97f
    if (a > 0.001f) {
        drawRect(color.copy(alpha = a))
        val fadePx = fadeHeight.toPx()
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(color.copy(alpha = a), Color.Transparent),
                startY = size.height,
                endY = size.height + fadePx,
            ),
            topLeft = Offset(0f, size.height),
            size = Size(size.width, fadePx),
        )
    }
}

/** Sabit (kaydırmadan bağımsız) üst solma: listenin üst kenarına yerleştirilir. */
@Composable
fun TopFadeScrim(color: Color, modifier: Modifier = Modifier, height: Dp = 28.dp) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(Brush.verticalGradient(listOf(color, Color.Transparent))),
    )
}
