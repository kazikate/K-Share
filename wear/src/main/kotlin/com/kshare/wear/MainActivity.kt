package com.kshare.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.kshare.core.KShareViewModel
import com.kshare.core.ShareState
import com.kshare.core.Stage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val vm: KShareViewModel by viewModels()

    /** Saat kısık (AOD / ambient) moddayken true. */
    private var ambient by mutableStateOf(false)

    /** Ambient güncellemesi (dakikada bir) sayacı: yanma korumasında içeriği kaydırmak için. */
    private var ambientTick by mutableIntStateOf(0)

    private val ambientCallback = object : AmbientLifecycleObserver.AmbientLifecycleCallback {
        override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
            ambient = true
            ambientTick++
        }

        override fun onExitAmbient() {
            ambient = false
        }

        override fun onUpdateAmbient() {
            ambientTick++
        }
    }
    private val ambientObserver = AmbientLifecycleObserver(this, ambientCallback)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(ambientObserver)
        setContent {
            MaterialTheme {
                val state by vm.state.collectAsStateWithLifecycle()
                Box(Modifier.fillMaxSize()) {
                    WearApp(vm)
                    if (ambient) AmbientScreen(state = state, tick = ambientTick)
                }
            }
        }
    }
}

/**
 * AOD ekranı: AMOLED siyah zemin, sönük ikon + saat.
 * Aktarım varsa altında durum ve ince ilerleme çubuğu gösterilir; yoksa ikisi tek durur.
 */
@Composable
private fun AmbientScreen(state: ShareState, tick: Int) {
    val ctx = LocalContext.current
    val dx = ((tick % 5) - 2) * 3
    val dy = (((tick / 5) % 5) - 2) * 3

    val timeText = remember(tick) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }

    val activeTransfers = state.transfers.filter { !it.finished }
    val hasActiveTransfer = state.stage == Stage.Transferring && activeTransfers.isNotEmpty()
    val hasDoneTransfer = state.stage == Stage.Done ||
        (state.transfers.isNotEmpty() && activeTransfers.isEmpty())
    val showTransfer = hasActiveTransfer || hasDoneTransfer

    val isSending = state.transfers.firstOrNull()?.sending == true
    val pct = (state.overall * 100).toInt().coerceIn(0, 100)
    val statusText = when {
        hasActiveTransfer && isSending ->
            ctx.getString(R.string.stage_sending, "", pct).trim().ifEmpty { "%$pct" }
        hasActiveTransfer ->
            ctx.getString(R.string.receiving_progress, pct)
        else ->
            ctx.getString(R.string.done)
    }

    val dimFg = Color.White.copy(alpha = 0.62f)
    val dimSub = Color.White.copy(alpha = 0.45f)

    Box(
        Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .offset(dx.dp, dy.dp)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    AodLogoGlyph(glyphSize = 16.dp, color = dimFg)
                }
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Normal,
                    ),
                    color = dimFg,
                    maxLines = 1,
                )
            }

            if (showTransfer) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = dimSub,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (hasActiveTransfer) {
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier
                            .fillMaxWidth(0.55f)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(state.overall.coerceIn(0f, 1f))
                                .clip(CircleShape)
                                .background(dimFg),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AodLogoGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val stroke = w * 0.15f
        val inset = stroke / 2f + w * 0.1f
        val d = w - inset * 2f
        val tl = Offset(inset, inset)
        val sz = Size(d, d)
        drawArc(color, 200f, 100f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
        drawArc(color, 20f, 100f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
        drawCircle(color, radius = w * 0.095f, center = Offset(w / 2f, size.height / 2f))
    }
}
