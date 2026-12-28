package com.kshare.desktop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kshare.desktop.Cookie9SidedShape
import com.kshare.desktop.DesktopGlyph
import com.kshare.desktop.LinearWavyProgressBar
import com.kshare.desktop.PauseGlyph
import com.kshare.desktop.QrCodeGlyph
import com.kshare.desktop.dt
import com.kshare.desktop.net.DesktopListenEndpoint
import com.kshare.desktop.net.DesktopStatsStore
import com.kshare.desktop.net.ReceivedFile
import com.kshare.desktop.net.ShareStage
import com.kshare.desktop.net.ShareState
import com.kshare.desktop.net.TransferItem
import java.io.File
import kotlin.math.roundToInt

@Composable
internal fun ReceiveScreen(
    state: ShareState,
    deviceName: String,
    endpoint: DesktopListenEndpoint?,
    downloadDir: File,
    savedFiles: List<ReceivedFile>,
    badgeSpin: Float,
    wavePhase: Float,
    onRefresh: () -> Unit,
    onOpenWebQr: () -> Unit,
    onOpenFolder: () -> Unit,
    onOpenFile: (File) -> Unit,
    onTogglePause: () -> Unit,
    onCancelTransfer: () -> Unit,
    onCancelItem: (Long) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isTransferring = state.stage == ShareStage.Transferring

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerLow,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
            ) {
                val threshold = if (isTransferring) 740.dp else 920.dp
                val stacked = maxWidth < threshold
                val progress by animateFloatAsState(
                    targetValue = if (stacked) 1f else 0f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                    label = "receiveHeaderFlow",
                )

                ReceiveHeaderAnimatedLayout(
                    progress = progress,
                    info = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            Box(Modifier.size(90.dp), contentAlignment = Alignment.Center) {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            rotationZ = badgeSpin
                                            shape = Cookie9SidedShape
                                            clip = true
                                        }
                                        .background(scheme.primaryContainer),
                                )
                                DesktopGlyph(
                                    glyphSize = 42.dp,
                                    color = scheme.onPrimaryContainer,
                                    bg = scheme.primaryContainer,
                                )
                            }

                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = when {
                                        isTransferring && state.paused -> dt("Aktarım Duraklatıldı", "Transfer Paused")
                                        isTransferring -> dt("Dosyalar Alınıyor…", "Receiving Files…")
                                        else -> dt("Alıma Hazır", "Ready to Receive")
                                    },
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                                )
                                val lanText = endpoint?.let { "LAN ${it.ip}" } ?: dt("LAN bekleniyor…", "Waiting for LAN…")
                                Text(
                                    text = dt(
                                        "Görünür ad: $deviceName  •  $lanText",
                                        "Visible as: $deviceName  •  $lanText",
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                                )
                            }
                        }
                    },
                    actions = {
                        ReceiveHeaderActions(
                            isTransferring = isTransferring,
                            paused = state.paused,
                            onTogglePause = onTogglePause,
                            onCancelTransfer = onCancelTransfer,
                            onRefresh = onRefresh,
                            onOpenWebQr = onOpenWebQr,
                            onOpenFolder = onOpenFolder,
                        )
                    },
                )
            }
        }

        state.error?.let { err ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = scheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                )
            }
        }

        if (state.transfers.isNotEmpty()) {
            val doneCount = state.transfers.count { it.finished }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dt("Gelen Kuyruğu", "Incoming Queue"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.primary,
                )
                Text(
                    text = "$doneCount / ${state.transfers.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                )
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(
                    items = state.transfers,
                    key = { _, item -> item.id },
                    span = { index, _ ->
                        val isOddLast = state.transfers.size % 2 == 1 && index == state.transfers.lastIndex
                        GridItemSpan(if (isOddLast) 2 else 1)
                    },
                ) { _, item ->
                    IncomingTransferRow(
                        item = item,
                        badgeSpin = badgeSpin,
                        wavePhase = wavePhase,
                        onOpen = { item.file?.let(onOpenFile) },
                        onCancel = { onCancelItem(item.id) },
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(200),
                            fadeOutSpec = tween(150),
                            placementSpec = null,
                        ),
                    )
                }
            }
        } else {
            val folderLabel = "${downloadDir.parentFile?.name ?: ""}/${downloadDir.name}".trimStart('/')
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dt("Son Alınanlar", "Recently Received"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.primary,
                )
                Text(
                    text = dt(
                        "$folderLabel içinde ${savedFiles.size} dosya",
                        "${savedFiles.size} files in $folderLabel",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            if (savedFiles.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = scheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(24.dp)) {
                        Text(
                            text = dt(
                                "Henüz alınan dosya yok.\nAynı Wi-Fi / LAN üzerindeki Telefon, Saat veya TV'den dosya gönder.",
                                "No received files yet.\nSend files from your Phone, Watch or TV on the same Wi-Fi / LAN.",
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(
                        items = savedFiles,
                        key = { _, file -> file.file.absolutePath },
                        span = { index, _ ->
                            val isOddLast = savedFiles.size % 2 == 1 && index == savedFiles.lastIndex
                            GridItemSpan(if (isOddLast) 2 else 1)
                        },
                    ) { _, file ->
                        ReceivedFileCard(
                            file = file,
                            onOpen = { onOpenFile(file.file) },
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(200),
                                fadeOutSpec = tween(150),
                                placementSpec = null,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiveHeaderAnimatedLayout(
    progress: Float,
    info: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        content = {
            Box { info() }
            Box { actions() }
        },
        modifier = modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val p = progress.coerceIn(0f, 1f)
        val pY = 1f - (1f - p) * (1f - p)
        val pX = p * p

        val hGap = 20.dp.roundToPx()
        val vGap = 14.dp.roundToPx()
        val maxW = constraints.maxWidth

        val actionsPlaceable = measurables[1].measure(
            constraints.copy(minWidth = 0, minHeight = 0),
        )

        val wideInfoMaxW = (maxW - actionsPlaceable.width - hGap).coerceAtLeast(180)
        val infoMaxW = (wideInfoMaxW + ((maxW - wideInfoMaxW) * p).roundToInt())
            .coerceIn(180, maxW)

        val infoPlaceable = measurables[0].measure(
            constraints.copy(minWidth = 0, maxWidth = infoMaxW, minHeight = 0),
        )

        val wideHeight = maxOf(infoPlaceable.height, actionsPlaceable.height)
        val stackedHeight = infoPlaceable.height + vGap + actionsPlaceable.height
        val totalHeight = (wideHeight + ((stackedHeight - wideHeight) * p).roundToInt())
            .coerceAtLeast(wideHeight)

        val infoYWide = (wideHeight - infoPlaceable.height) / 2
        val infoY = infoYWide + ((0 - infoYWide) * p).roundToInt()

        val actionsXWide = (maxW - actionsPlaceable.width).coerceAtLeast(0)
        val actionsX = actionsXWide + ((0 - actionsXWide) * pX).roundToInt()

        val actionsYWide = (wideHeight - actionsPlaceable.height) / 2
        val actionsYStacked = infoPlaceable.height + vGap
        val actionsY = actionsYWide + ((actionsYStacked - actionsYWide) * pY).roundToInt()

        layout(maxW, totalHeight) {
            infoPlaceable.placeRelative(0, infoY)
            actionsPlaceable.placeRelative(actionsX, actionsY)
        }
    }
}

@Composable
private fun ReceiveHeaderActions(
    isTransferring: Boolean,
    paused: Boolean,
    onTogglePause: () -> Unit,
    onCancelTransfer: () -> Unit,
    onRefresh: () -> Unit,
    onOpenWebQr: () -> Unit,
    onOpenFolder: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val pad = PaddingValues(horizontal = 18.dp, vertical = 12.dp)

    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isTransferring) {
            FilledTonalButton(
                onClick = onTogglePause,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                ),
                contentPadding = pad,
            ) {
                if (paused) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                } else {
                    PauseGlyph(16.dp, scheme.onPrimaryContainer)
                }
                Spacer(Modifier.width(8.dp))
                Text(if (paused) dt("Devam Et", "Resume") else dt("Duraklat", "Pause"), maxLines = 1, softWrap = false)
            }
            FilledTonalButton(
                onClick = onCancelTransfer,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.errorContainer,
                    contentColor = scheme.onErrorContainer,
                ),
                contentPadding = pad,
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(dt("İptal", "Cancel"), maxLines = 1, softWrap = false)
            }
        } else {
            FilledTonalButton(
                onClick = onRefresh,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.secondaryContainer,
                    contentColor = scheme.onSecondaryContainer,
                ),
                contentPadding = pad,
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(dt("Yenile", "Refresh"), maxLines = 1, softWrap = false)
            }
            FilledTonalButton(
                onClick = onOpenWebQr,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                ),
                contentPadding = pad,
            ) {
                QrCodeGlyph(18.dp, scheme.onPrimaryContainer)
                Spacer(Modifier.width(8.dp))
                Text(dt("Web / Tarayıcı QR", "Web / Browser QR"), maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = onOpenFolder,
                shape = CircleShape,
                contentPadding = pad,
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(dt("Klasörü Aç", "Open Folder"), maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun IncomingTransferRow(
    item: TransferItem,
    badgeSpin: Float,
    wavePhase: Float,
    onOpen: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val pct = (item.fraction * 100).toInt()
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                FileTypeBadge(
                    fileName = item.name,
                    containerColor = if (item.finished) ExpressiveGreenContainer.copy(alpha = 0.45f) else scheme.primaryContainer,
                    iconTint = if (item.finished) ExpressiveOnGreen else scheme.onPrimaryContainer,
                    size = 42.dp,
                    file = item.file,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (item.finished) {
                            dt(
                                "${DesktopStatsStore.formatBytes(item.total.coerceAtLeast(item.done))} · Tamamlandı",
                                "${DesktopStatsStore.formatBytes(item.total.coerceAtLeast(item.done))} · Completed",
                            )
                        } else {
                            dt(
                                "${DesktopStatsStore.formatBytes(item.done)} / ${DesktopStatsStore.formatBytes(item.total)} · %$pct",
                                "${DesktopStatsStore.formatBytes(item.done)} / ${DesktopStatsStore.formatBytes(item.total)} · $pct%",
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.finished) ExpressiveOnGreen.copy(alpha = 0.88f) else scheme.onSurfaceVariant,
                    )
                }

                if (item.finished) {
                    if (item.file != null) {
                        FilledTonalButton(onClick = onOpen, shape = CircleShape) { Text(dt("Aç", "Open")) }
                    }
                    ExpressiveCheckBadge(badgeSpin = badgeSpin)
                } else {
                    MaterialCancelIconButton(onClick = onCancel)
                }
            }
            if (!item.finished) {
                LinearWavyProgressBar(
                    progress = item.fraction,
                    wavePhase = wavePhase,
                    activeColor = scheme.primary,
                    trackColor = scheme.secondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun ReceivedFileCard(
    file: ReceivedFile,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()

    val cardBg by animateColorAsState(
        targetValue = if (hovered) scheme.primaryContainer else scheme.surfaceContainerLow,
        label = "recvCardBg",
    )
    val tint = if (hovered) scheme.onPrimaryContainer else scheme.onSurface
    val cardShape = RoundedCornerShape(22.dp)

    Surface(
        shape = cardShape,
        color = cardBg,
        modifier = modifier
            .clip(cardShape)
            .hoverable(hoverSource)
            .clickable(onClick = onOpen),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FileTypeBadge(
                fileName = file.name,
                containerColor = if (hovered) scheme.primary else scheme.surfaceContainerHigh,
                iconTint = if (hovered) scheme.onPrimary else scheme.primary,
                file = file.file,
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = DesktopStatsStore.formatBytes(file.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = tint.copy(alpha = 0.75f),
                )
            }

            Surface(
                shape = CircleShape,
                color = if (hovered) scheme.primary else scheme.secondaryContainer,
            ) {
                Text(
                    text = dt("Aç", "Open"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (hovered) scheme.onPrimary else scheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
    }
}
