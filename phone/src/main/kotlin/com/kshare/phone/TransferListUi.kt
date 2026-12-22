@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.kshare.phone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kshare.core.FileActions
import com.kshare.core.FileStore
import com.kshare.core.ShareState
import com.kshare.core.Stage
import com.kshare.core.TransferItem
import com.kshare.core.WifiHelper
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class TransferSegPos { Single, Top, Middle, Bottom }

private val UrlPattern = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)

internal fun LazyListScope.sendingQueueItems(
    transfers: List<TransferItem>,
    paused: Boolean,
    onTogglePause: () -> Unit,
    onCancelItem: (Long) -> Unit,
) {
    val doneCount = transfers.count { it.finished }
    val hasActive = transfers.any { !it.finished }
    item(key = "sending_queue_header") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = homeTr("Aktarım Kuyruğu", "Transfer Queue"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "$doneCount / ${transfers.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (hasActive) {
                ExpressivePausePill(paused = paused, onClick = onTogglePause)
            }
        }
    }
    item(key = "sending_queue_group") {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            transfers.forEachIndexed { idx, t ->
                val pos = when {
                    transfers.size == 1 -> TransferSegPos.Single
                    idx == 0 -> TransferSegPos.Top
                    idx == transfers.lastIndex -> TransferSegPos.Bottom
                    else -> TransferSegPos.Middle
                }
                key(t.id) {
                    SendingQueueRow(
                        t = t,
                        pos = pos,
                        paused = paused,
                        onCancel = { onCancelItem(t.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SendingQueueRow(
    t: TransferItem,
    pos: TransferSegPos,
    paused: Boolean,
    onCancel: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val p by animateFloatAsState(targetValue = t.fraction, animationSpec = tween(260), label = "qProg")

    var lastBytes by remember(t.id) { mutableLongStateOf(0L) }
    var lastTime by remember(t.id) { mutableLongStateOf(0L) }
    var smoothedBps by remember(t.id) { mutableDoubleStateOf(0.0) }

    LaunchedEffect(t.done, t.finished, paused) {
        if (t.finished || t.done <= 0L || paused) {
            smoothedBps = 0.0
            lastBytes = t.done
            lastTime = System.currentTimeMillis()
            return@LaunchedEffect
        }
        val now = System.currentTimeMillis()
        if (lastTime > 0L && t.done >= lastBytes) {
            val dt = now - lastTime
            if (dt >= 350L) {
                val inst = ((t.done - lastBytes) * 1000.0) / dt.toDouble()
                smoothedBps = if (smoothedBps <= 0.0) inst else (smoothedBps * 0.6 + inst * 0.4)
                lastBytes = t.done
                lastTime = now
            }
        } else {
            lastBytes = t.done
            lastTime = now
        }
    }

    val speedMeta = remember(smoothedBps, t.done, t.total, t.finished, paused) {
        if (t.finished || paused || smoothedBps < 1024.0) {
            ""
        } else {
            val speedStr = "${FileStore.sizeText(smoothedBps.toLong())}/s"
            val rem = (t.total - t.done).coerceAtLeast(0L)
            val etaSec = if (rem > 0L) (rem / smoothedBps).toLong() else 0L
            val etaStr = when {
                etaSec <= 0L -> ""
                etaSec < 60L -> " · ~${etaSec}${homeTr(" sn", "s")}"
                else -> " · ~${etaSec / 60}${homeTr(" dk ", "m ")}${etaSec % 60}${homeTr(" sn", "s")}"
            }
            " · $speedStr$etaStr"
        }
    }

    val topR = when (pos) {
        TransferSegPos.Single, TransferSegPos.Top -> 24.dp
        TransferSegPos.Middle, TransferSegPos.Bottom -> 6.dp
    }
    val bottomR = when (pos) {
        TransferSegPos.Single, TransferSegPos.Bottom -> 24.dp
        TransferSegPos.Top, TransferSegPos.Middle -> 6.dp
    }
    val shape = RoundedCornerShape(
        topStart = topR,
        topEnd = topR,
        bottomStart = bottomR,
        bottomEnd = bottomR,
    )
    val ext = remember(t.name) {
        t.name.substringAfterLast('.', "").take(4).uppercase().ifBlank { "FILE" }
    }
    val isQueued = !t.finished && t.done <= 0L

    Surface(
        shape = shape,
        color = scheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            when {
                                t.finished -> scheme.primaryContainer
                                isQueued -> scheme.surfaceContainerHighest
                                else -> scheme.secondaryContainer
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (t.finished) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = scheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Text(
                            text = ext,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isQueued) scheme.onSurfaceVariant else scheme.onSecondaryContainer,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = t.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when {
                            t.finished -> "${homeTr("Gönderildi", "Sent")} · ${FileStore.sizeText(t.total)}"
                            isQueued -> "${homeTr("Sırada", "Queued")} · ${FileStore.sizeText(t.total)}"
                            paused -> "${homeTr("Duraklatıldı", "Paused")} · %${(t.fraction * 100).toInt()}"
                            else -> "${FileStore.sizeText(t.done)} / ${FileStore.sizeText(t.total)} · %${(t.fraction * 100).toInt()}$speedMeta"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (paused && !t.finished && !isQueued) scheme.primary else scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!t.finished) {
                    Spacer(Modifier.width(10.dp))
                    ExpressiveItemCancelButton(onClick = onCancel)
                }
            }

            AnimatedVisibility(
                visible = !t.finished && t.done > 0L,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut(tween(200)) + shrinkVertically(tween(240)),
            ) {
                LinearWavyProgressIndicator(
                    progress = { p },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

internal fun LazyListScope.receiveItems(
    state: ShareState,
    deviceName: String,
    onTogglePause: () -> Unit,
    onCancelItem: (Long) -> Unit,
) {
    item {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(Modifier.padding(20.dp)) {
                Searching(stringResource(R.string.visible_as, deviceName))
            }
        }
    }
    if (state.isSlow && state.transfers.any { !it.finished }) item { SlowHint() }
    if (state.transfers.isNotEmpty()) {
        val hasActive = state.stage == Stage.Transferring && state.transfers.any { !it.finished }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.section_received),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (hasActive) {
                    ExpressivePausePill(paused = state.paused, onClick = onTogglePause)
                }
            }
        }
        item(key = "received_group") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                state.transfers.forEachIndexed { idx, t ->
                    val pos = when {
                        state.transfers.size == 1 -> TransferSegPos.Single
                        idx == 0 -> TransferSegPos.Top
                        idx == state.transfers.lastIndex -> TransferSegPos.Bottom
                        else -> TransferSegPos.Middle
                    }
                    key(t.id) {
                        TransferRow(
                            t = t,
                            pos = pos,
                            paused = state.paused,
                            onCancel = { onCancelItem(t.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferRow(
    t: TransferItem,
    pos: TransferSegPos,
    paused: Boolean,
    onCancel: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val p by animateFloatAsState(targetValue = t.fraction, animationSpec = tween(300), label = "progress")
    val canOpen = t.finished && !t.sending && t.uri != null

    val isTextNote = canOpen && isPhoneTextFile(t.name) && t.total in 1L..65_536L
    val noteText by produceState<String?>(initialValue = null, t.uri, isTextNote) {
        if (!isTextNote) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            runCatching {
                val u = Uri.parse(t.uri ?: return@runCatching null)
                val ins = if (u.scheme == "file") File(u.path ?: "").inputStream()
                else ctx.contentResolver.openInputStream(u)
                ins?.bufferedReader()?.use { it.readText() }?.trim()?.ifEmpty { null }
            }.getOrNull()
        }
    }
    val detectedUrl = remember(noteText) { noteText?.let { UrlPattern.find(it)?.value } }

    var lastBytes by remember(t.id) { mutableLongStateOf(0L) }
    var lastTime by remember(t.id) { mutableLongStateOf(0L) }
    var smoothedBps by remember(t.id) { mutableDoubleStateOf(0.0) }

    LaunchedEffect(t.done, t.finished, paused) {
        if (t.finished || t.done <= 0L || paused) {
            smoothedBps = 0.0
            lastBytes = t.done
            lastTime = System.currentTimeMillis()
            return@LaunchedEffect
        }
        val now = System.currentTimeMillis()
        if (lastTime > 0L && t.done >= lastBytes) {
            val dt = now - lastTime
            if (dt >= 350L) {
                val inst = ((t.done - lastBytes) * 1000.0) / dt.toDouble()
                smoothedBps = if (smoothedBps <= 0.0) inst else (smoothedBps * 0.6 + inst * 0.4)
                lastBytes = t.done
                lastTime = now
            }
        } else {
            lastBytes = t.done
            lastTime = now
        }
    }

    val speedMeta = remember(smoothedBps, t.done, t.total, t.finished, paused) {
        if (t.finished || paused || smoothedBps < 1024.0) {
            ""
        } else {
            val speedStr = "${FileStore.sizeText(smoothedBps.toLong())}/s"
            val rem = (t.total - t.done).coerceAtLeast(0L)
            val etaSec = if (rem > 0L) (rem / smoothedBps).toLong() else 0L
            val etaStr = when {
                etaSec <= 0L -> ""
                etaSec < 60L -> " · ~${etaSec}${homeTr(" sn", "s")}"
                else -> " · ~${etaSec / 60}${homeTr(" dk ", "m ")}${etaSec % 60}${homeTr(" sn", "s")}"
            }
            " · $speedStr$etaStr"
        }
    }

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val morphSpring = spring<Dp>(dampingRatio = 0.52f, stiffness = 420f)

    val topTarget = when (pos) {
        TransferSegPos.Single, TransferSegPos.Top -> 24.dp
        TransferSegPos.Middle, TransferSegPos.Bottom -> if (pressed && canOpen) 16.dp else 6.dp
    }
    val bottomTarget = when (pos) {
        TransferSegPos.Single, TransferSegPos.Bottom -> 24.dp
        TransferSegPos.Top, TransferSegPos.Middle -> if (pressed && canOpen) 16.dp else 6.dp
    }
    val topR by animateDpAsState(topTarget, morphSpring, label = "trTopR")
    val bottomR by animateDpAsState(bottomTarget, morphSpring, label = "trBotR")
    val shape = RoundedCornerShape(
        topStart = topR.coerceAtLeast(0.dp),
        topEnd = topR.coerceAtLeast(0.dp),
        bottomStart = bottomR.coerceAtLeast(0.dp),
        bottomEnd = bottomR.coerceAtLeast(0.dp),
    )
    val bg by animateColorAsState(
        targetValue = if (pressed && canOpen) scheme.surfaceContainerHighest else scheme.surfaceContainer,
        animationSpec = tween(140),
        label = "trBg",
    )

    val ext = remember(t.name) {
        t.name.substringAfterLast('.', "").take(4).uppercase().ifBlank { "FILE" }
    }

    Surface(
        shape = shape,
        color = bg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = canOpen,
            ) {
                val u = t.uri
                if (canOpen && u != null) {
                    val parsed = Uri.parse(u)
                    when {
                        ApkBundleInstaller.isPackage(t.name) -> {
                            scope.launch {
                                ApkBundleInstaller.installUri(ctx, parsed, t.name)?.let { err ->
                                    Toast.makeText(ctx, err, Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                        isPhoneTextFile(t.name) -> {
                            PhoneTextViewerBus.open(PhoneTextSource(name = t.name, uri = parsed))
                        }
                        else -> {
                            FileActions.openUri(ctx, parsed, t.name)?.let {
                                Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (t.finished) scheme.primaryContainer else scheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    if (t.finished) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = scheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Text(
                            text = ext,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSecondaryContainer,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = t.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when {
                            t.total <= 0 -> stringResource(R.string.transfer_waiting)
                            canOpen -> stringResource(R.string.transfer_done_open, FileStore.sizeText(t.total))
                            paused && !t.finished -> "${homeTr("Duraklatıldı", "Paused")} · %${(t.fraction * 100).toInt()}"
                            else -> stringResource(
                                R.string.transfer_progress,
                                FileStore.sizeText(if (t.finished) t.total else t.done),
                                FileStore.sizeText(t.total),
                                (t.fraction * 100).toInt(),
                            ) + speedMeta
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (paused && !t.finished) scheme.primary else scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!t.finished) {
                    Spacer(Modifier.width(10.dp))
                    ExpressiveItemCancelButton(onClick = onCancel)
                }
            }

            if (noteText != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = noteText.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AssistChip(
                                onClick = {
                                    t.uri?.let {
                                        PhoneTextViewerBus.open(PhoneTextSource(name = t.name, uri = Uri.parse(it)))
                                    }
                                },
                                label = { Text(homeTr("Oku", "Read")) },
                            )
                            AssistChip(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("K-Share", noteText))
                                    Toast.makeText(ctx, homeTr("Panoya kopyalandı", "Copied to clipboard"), Toast.LENGTH_SHORT).show()
                                },
                                label = { Text(homeTr("Kopyala", "Copy")) },
                            )
                            if (detectedUrl != null) {
                                AssistChip(
                                    onClick = {
                                        runCatching {
                                            ctx.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(detectedUrl))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                            )
                                        }
                                    },
                                    label = { Text(homeTr("Linki Aç", "Open Link")) },
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = !t.finished,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut(tween(220)) + shrinkVertically(tween(260)),
            ) {
                LinearWavyProgressIndicator(
                    progress = { p },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ExpressivePausePill(
    paused: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.46f, stiffness = 460f),
        label = "pausePillScale",
    )
    val bg by animateColorAsState(
        targetValue = if (paused) scheme.primary else scheme.secondaryContainer,
        animationSpec = tween(180),
        label = "pausePillBg",
    )
    val fg by animateColorAsState(
        targetValue = if (paused) scheme.onPrimary else scheme.onSecondaryContainer,
        animationSpec = tween(180),
        label = "pausePillFg",
    )

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = CircleShape,
        color = bg,
        contentColor = fg,
        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (paused) {
                PlayGlyph(14.dp, fg)
            } else {
                PauseGlyph(14.dp, fg)
            }
            Text(
                text = if (paused) homeTr("Devam Et", "Resume") else homeTr("Duraklat", "Pause"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun ExpressiveItemCancelButton(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.44f, stiffness = 480f),
        label = "itemCancelScale",
    )
    val corner by animateDpAsState(
        targetValue = if (pressed) 10.dp else 18.dp,
        animationSpec = spring(dampingRatio = 0.50f, stiffness = 460f),
        label = "itemCancelCorner",
    )
    val bg by animateColorAsState(
        targetValue = if (pressed) scheme.errorContainer else scheme.errorContainer.copy(alpha = 0.65f),
        animationSpec = tween(140),
        label = "itemCancelBg",
    )

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = bg,
        contentColor = scheme.onErrorContainer,
        modifier = Modifier
            .size(36.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.action_cancel),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun Searching(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        LoadingIndicator(Modifier.size(48.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
internal fun SlowHint() {
    val ctx = LocalContext.current
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.slow_transfer_hint), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = { WifiHelper.openSettings(ctx) }) {
                Text(stringResource(R.string.action_open_wifi_settings))
            }
        }
    }
}
