package com.kshare.wear

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.kshare.core.LocalWebServer
import java.util.Locale

private fun wqrTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

@Composable
fun WearQrScreen(
    uris: List<Uri>,
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme
    val server = remember { LocalWebServer(ctx.applicationContext) }
    val state by server.state.collectAsStateWithLifecycle()

    LaunchedEffect(uris) {
        server.start(uris = uris, allowUploads = true, durationSeconds = 600)
    }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val wifiCb = object : ConnectivityManager.NetworkCallback() {}
        if (cm != null) {
            val req = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            runCatching { cm.requestNetwork(req, wifiCb) }
        }
        onDispose {
            view.keepScreenOn = false
            runCatching { cm?.unregisterNetworkCallback(wifiCb) }
            server.stop()
        }
    }

    BackHandler {
        server.stop()
        onClose()
    }

    val pending = state.pendingRequests.firstOrNull()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = pending,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "wearQrContent",
        ) { req ->
            if (req != null) {
                Box(Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 22.dp)
                            .padding(bottom = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = req.clientLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = wqrTr(
                                "${req.ip} erişim istiyor",
                                "${req.ip} requests access",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                    ) {
                        RoundIconButton(
                            icon = Icons.Filled.Close,
                            desc = stringResource(R.string.action_decline),
                            container = scheme.errorContainer,
                            content = scheme.onErrorContainer,
                            onClick = { server.denyRequest(req.id) },
                            size = 52.dp,
                        )
                        RoundIconButton(
                            icon = Icons.Filled.Check,
                            desc = stringResource(R.string.action_accept),
                            container = scheme.primary,
                            content = scheme.onPrimary,
                            onClick = { server.approveRequest(req.id) },
                            size = 52.dp,
                        )
                    }
                }
            } else {
                val qrContent = state.qrUrl ?: state.url
                when {
                    qrContent != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 10.dp, bottom = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val mins = state.remainingSeconds / 60
                            val secs = state.remainingSeconds % 60
                            val timeText = String.format(Locale.US, "%02d:%02d", mins, secs)
                            Text(
                                text = if (state.downloadCount > 0) {
                                    "$timeText · ${state.downloadCount}↓"
                                } else {
                                    timeText
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.primary,
                            )

                            BoxWithConstraints(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                val boxSide = minOf(maxWidth, maxHeight).coerceIn(84.dp, 128.dp)
                                val innerQr = (boxSide - 14.dp).coerceAtLeast(68.dp)
                                Box(
                                    modifier = Modifier
                                        .size(boxSide)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color.White),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    WearStyledQr(
                                        content = qrContent,
                                        size = innerQr,
                                    )
                                }
                            }

                            RoundIconButton(
                                icon = Icons.Filled.Close,
                                desc = stringResource(R.string.action_cancel),
                                container = scheme.errorContainer,
                                content = scheme.onErrorContainer,
                                onClick = {
                                    server.stop()
                                    onClose()
                                },
                                size = 42.dp,
                            )
                        }
                    }

                    state.error != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = state.error.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.error,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { openWifi(ctx) },
                                colors = ButtonDefaults.filledTonalButtonColors(),
                            ) {
                                Text(stringResource(R.string.wifi_settings))
                            }
                            Spacer(Modifier.height(8.dp))
                            RoundIconButton(
                                icon = Icons.Filled.Close,
                                desc = stringResource(R.string.action_cancel),
                                container = scheme.errorContainer,
                                content = scheme.onErrorContainer,
                                onClick = {
                                    server.stop()
                                    onClose()
                                },
                                size = 42.dp,
                            )
                        }
                    }

                    else -> {
                        ExpressiveLoader(Modifier.size(96.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WearStyledQr(
    content: String,
    size: Dp,
) {
    val matrix = remember(content) { encodeWearQr(content) }
    val dark = Color(0xFF111114)
    Canvas(Modifier.size(size)) {
        val m = matrix ?: return@Canvas
        val n = m.width
        val cell = this.size.minDimension / n.toFloat()

        fun isFinder(x: Int, y: Int): Boolean =
            (x < 7 && y < 7) || (x >= n - 7 && y < 7) || (x < 7 && y >= n - 7)

        val dotSize = cell * 0.88f
        val dotOffset = (cell - dotSize) / 2f
        val dotRadius = CornerRadius(cell * 0.28f, cell * 0.28f)

        for (y in 0 until n) {
            for (x in 0 until n) {
                if (isFinder(x, y)) continue
                if (m.get(x, y)) {
                    drawRoundRect(
                        color = dark,
                        topLeft = Offset(x * cell + dotOffset, y * cell + dotOffset),
                        size = Size(dotSize, dotSize),
                        cornerRadius = dotRadius,
                    )
                }
            }
        }

        fun drawFinder(fx: Int, fy: Int) {
            val left = fx * cell
            val top = fy * cell
            drawRoundRect(
                color = dark,
                topLeft = Offset(left + cell * 0.5f, top + cell * 0.5f),
                size = Size(cell * 6f, cell * 6f),
                cornerRadius = CornerRadius(cell * 1.6f, cell * 1.6f),
                style = Stroke(width = cell),
            )
            drawRoundRect(
                color = dark,
                topLeft = Offset(left + cell * 2f, top + cell * 2f),
                size = Size(cell * 3f, cell * 3f),
                cornerRadius = CornerRadius(cell * 0.8f, cell * 0.8f),
            )
        }

        drawFinder(0, 0)
        drawFinder(n - 7, 0)
        drawFinder(0, n - 7)
    }
}

private fun encodeWearQr(text: String): BitMatrix? = runCatching {
    val hints = mapOf(
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to 0,
        EncodeHintType.CHARACTER_SET to "UTF-8",
    )
    QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
}.getOrNull()
