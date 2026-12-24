@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal data class TvMediaItem(
    val uri: Uri,
    val name: String,
    val isVideo: Boolean,
)

internal fun isImageFile(name: String): Boolean {
    val l = name.lowercase(Locale.ROOT)
    return l.endsWith(".jpg") || l.endsWith(".jpeg") || l.endsWith(".png") ||
        l.endsWith(".webp") || l.endsWith(".bmp") || l.endsWith(".heic") || l.endsWith(".gif")
}

internal fun isVideoFile(name: String): Boolean {
    val l = name.lowercase(Locale.ROOT)
    return l.endsWith(".mp4") || l.endsWith(".mkv") || l.endsWith(".webm") ||
        l.endsWith(".mov") || l.endsWith(".avi") || l.endsWith(".m4v") || l.endsWith(".3gp")
}

@Composable
internal fun TvMediaViewerOverlay(
    item: TvMediaItem,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme

    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (item.isVideo) {
            var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
            var playing by remember { mutableStateOf(true) }
            var durationMs by remember { mutableIntStateOf(0) }
            var positionMs by remember { mutableIntStateOf(0) }
            var controlsVisible by remember { mutableStateOf(true) }

            LaunchedEffect(playing, videoViewRef) {
                while (true) {
                    val vv = videoViewRef
                    if (vv != null) {
                        durationMs = vv.duration.coerceAtLeast(0)
                        positionMs = vv.currentPosition.coerceAtLeast(0)
                        playing = vv.isPlaying
                    }
                    delay(400)
                }
            }

            AndroidView(
                factory = { context ->
                    VideoView(context).apply {
                        setVideoURI(item.uri)
                        setOnPreparedListener { mp ->
                            mp.isLooping = false
                            durationMs = mp.duration.coerceAtLeast(0)
                            start()
                            playing = true
                        }
                        setOnCompletionListener {
                            playing = false
                            controlsVisible = true
                        }
                        videoViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            // Alt M3 Expressive Video Kontrol Çubuğu
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                            ),
                        )
                        .padding(horizontal = 28.dp, vertical = 22.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${formatMediaTime(positionMs)} / ${formatMediaTime(durationMs)}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                                color = Color.White.copy(alpha = 0.85f),
                            )
                        }

                        val progress = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                        LinearWavyProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TvActionPill(
                                label = if (playing) tvUiTr("Duraklat", "Pause") else tvUiTr("Oynat", "Play"),
                                icon = Icons.Filled.PlayArrow,
                                containerColor = scheme.primary,
                                contentColor = scheme.onPrimary,
                                onClick = {
                                    val vv = videoViewRef ?: return@TvActionPill
                                    if (vv.isPlaying) {
                                        vv.pause()
                                        playing = false
                                    } else {
                                        vv.start()
                                        playing = true
                                    }
                                },
                            )
                            TvActionPill(
                                label = "-10s",
                                containerColor = scheme.surfaceContainerHigh,
                                contentColor = scheme.onSurface,
                                onClick = {
                                    val vv = videoViewRef ?: return@TvActionPill
                                    vv.seekTo((vv.currentPosition - 10_000).coerceAtLeast(0))
                                },
                            )
                            TvActionPill(
                                label = "+10s",
                                containerColor = scheme.surfaceContainerHigh,
                                contentColor = scheme.onSurface,
                                onClick = {
                                    val vv = videoViewRef ?: return@TvActionPill
                                    vv.seekTo((vv.currentPosition + 10_000).coerceAtMost(durationMs))
                                },
                            )
                            TvActionPill(
                                label = tvUiTr("Başa Sar", "Restart"),
                                icon = Icons.Filled.Refresh,
                                containerColor = scheme.secondaryContainer,
                                contentColor = scheme.onSecondaryContainer,
                                onClick = {
                                    val vv = videoViewRef ?: return@TvActionPill
                                    vv.seekTo(0)
                                    vv.start()
                                    playing = true
                                },
                            )
                            Spacer(Modifier.weight(1f))
                            TvActionPill(
                                label = tvUiTr("Kapat", "Close"),
                                icon = Icons.Filled.Close,
                                containerColor = scheme.errorContainer,
                                contentColor = scheme.onErrorContainer,
                                onClick = onDismiss,
                            )
                        }
                    }
                }
            }
        } else {
            // Resim Görüntüleyici
            var bitmap by remember(item.uri) { mutableStateOf<ImageBitmap?>(null) }
            var failed by remember(item.uri) { mutableStateOf(false) }

            LaunchedEffect(item.uri) {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching {
                        ctx.contentResolver.openInputStream(item.uri)?.use { ins ->
                            val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
                            BitmapFactory.decodeStream(ins, null, opts)?.asImageBitmap()
                        }
                    }.getOrNull()
                }
                bitmap = loaded
                failed = loaded == null
            }

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    bitmap != null -> {
                        Image(
                            bitmap = bitmap!!,
                            contentDescription = item.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    failed -> {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = scheme.errorContainer,
                        ) {
                            Text(
                                text = tvUiTr("Görsel açılamadı.", "Could not load image."),
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onErrorContainer,
                                modifier = Modifier.padding(20.dp),
                            )
                        }
                    }
                    else -> {
                        LoadingIndicator(Modifier.size(64.dp))
                    }
                }

                // Alt bilgi şeridi
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 22.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TvActionPill(
                            label = tvUiTr("Kapat", "Close"),
                            icon = Icons.Filled.Close,
                            containerColor = scheme.surfaceContainerHigh,
                            contentColor = scheme.onSurface,
                            onClick = onDismiss,
                        )
                    }
                }
            }
        }
    }
}

private fun formatMediaTime(ms: Int): String {
    val sec = (ms / 1000).coerceAtLeast(0)
    val m = sec / 60
    val s = sec % 60
    return String.format(Locale.US, "%02d:%02d", m, s)
}
