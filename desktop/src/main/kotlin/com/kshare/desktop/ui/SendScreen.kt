package com.kshare.desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kshare.desktop.Cookie9SidedShape
import com.kshare.desktop.ExpressiveLoader
import com.kshare.desktop.LinearWavyProgressBar
import com.kshare.desktop.PauseGlyph
import com.kshare.desktop.QrCodeGlyph
import com.kshare.desktop.dt
import com.kshare.desktop.net.DesktopStatsStore
import com.kshare.desktop.net.LanPeer
import com.kshare.desktop.net.PeerDeviceType
import com.kshare.desktop.net.ShareStage
import com.kshare.desktop.net.ShareState
import com.kshare.desktop.net.TransferItem
import java.io.File

private enum class SendViewMode { Empty, Selected, Scanning, Connecting, Transferring, Done }

@Composable
internal fun SendScreen(
    state: ShareState,
    selectedFiles: List<File>,
    selectedPeerId: String?,
    scanningOverlay: Boolean,
    badgeSpin: Float,
    wavePhase: Float,
    @Suppress("UNUSED_PARAMETER") ringRotation: Float,
    onPickFiles: () -> Unit,
    onPasteClipboard: () -> Unit,
    onOpenWebQr: () -> Unit,
    onRemoveFile: (File) -> Unit,
    onClearFiles: () -> Unit,
    onSelectPeer: (LanPeer) -> Unit,
    onSendToPeer: (LanPeer) -> Unit,
    onScanToggle: () -> Unit,
    onTogglePause: () -> Unit,
    onCancelTransfer: () -> Unit,
    onCancelItem: (Long) -> Unit,
    onDoneDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val targetPeer = state.peers.firstOrNull { it.deviceId == selectedPeerId } ?: state.peers.firstOrNull()
    val fallbackPeerName = dt("Cihaz", "Device")

    val mode = when {
        state.stage == ShareStage.Transferring -> SendViewMode.Transferring
        state.stage == ShareStage.Done -> SendViewMode.Done
        state.stage == ShareStage.Connecting -> SendViewMode.Connecting
        scanningOverlay -> SendViewMode.Scanning
        selectedFiles.isNotEmpty() -> SendViewMode.Selected
        else -> SendViewMode.Empty
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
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
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerLow,
        ) {
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(spring(dampingRatio = 0.78f, stiffness = 360f), initialScale = 0.94f)) togetherWith
                        (fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.96f))
                },
                label = "sendStageSwitch",
            ) { viewMode ->
                when (viewMode) {
                    SendViewMode.Empty -> SendEmptyDropZone(
                        badgeSpin = badgeSpin,
                        onPickFiles = onPickFiles,
                        onPasteClipboard = onPasteClipboard,
                        onOpenWebQr = onOpenWebQr,
                    )
                    SendViewMode.Selected -> SendFilesSelectedPane(
                        files = selectedFiles,
                        targetPeer = targetPeer,
                        onAddMore = onPickFiles,
                        onRemoveFile = onRemoveFile,
                        onClear = onClearFiles,
                        onSend = { targetPeer?.let(onSendToPeer) },
                    )
                    SendViewMode.Scanning -> SendScanningPane(onStop = onScanToggle)
                    SendViewMode.Connecting -> SendConnectingPane(
                        peerName = targetPeer?.name ?: fallbackPeerName,
                        peerType = targetPeer?.type ?: PeerDeviceType.Phone,
                        verificationCode = state.outgoingCode,
                        badgeSpin = badgeSpin,
                        onCancel = onCancelTransfer,
                    )
                    SendViewMode.Transferring,
                    SendViewMode.Done,
                    -> SendTransferringPane(
                        peerName = targetPeer?.name ?: fallbackPeerName,
                        peerType = targetPeer?.type ?: PeerDeviceType.Phone,
                        state = state,
                        isDone = viewMode == SendViewMode.Done,
                        badgeSpin = badgeSpin,
                        wavePhase = wavePhase,
                        onTogglePause = onTogglePause,
                        onCancelTransfer = onCancelTransfer,
                        onCancelItem = onCancelItem,
                        onDoneDismiss = onDoneDismiss,
                    )
                }
            }
        }

        NearbyDevicesBottomBar(
            peers = state.peers,
            selectedPeerId = targetPeer?.deviceId,
            scanning = scanningOverlay,
            badgeSpin = badgeSpin,
            onScanToggle = onScanToggle,
            onSelectPeer = onSelectPeer,
        )
    }
}

@Composable
private fun SendEmptyDropZone(
    badgeSpin: Float,
    onPickFiles: () -> Unit,
    onPasteClipboard: () -> Unit,
    onOpenWebQr: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dashColor = scheme.primary.copy(alpha = 0.42f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRoundRect(
                color = dashColor,
                cornerRadius = CornerRadius(26.dp.toPx(), 26.dp.toPx()),
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f), 0f),
                ),
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(94.dp), contentAlignment = Alignment.Center) {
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
                Icon(
                    imageVector = Icons.Rounded.CloudUpload,
                    contentDescription = null,
                    tint = scheme.onPrimaryContainer,
                    modifier = Modifier.size(38.dp),
                )
            }

            Text(
                text = dt("Dosyaları buraya sürükleyip bırak", "Drag & Drop files here"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Text(
                text = dt(
                    "Dosya seç, panodan yapıştır veya bu pencereye herhangi bir dosya bırak",
                    "Pick files, paste from clipboard, or drop files anywhere in this window",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(6.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onPickFiles,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(dt("Dosya Seç", "Pick Files"))
                }
                FilledTonalButton(
                    onClick = onPasteClipboard,
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.tertiaryContainer,
                        contentColor = scheme.onTertiaryContainer,
                    ),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(dt("Panodan Yapıştır (Ctrl+V)", "Paste Clipboard (Ctrl+V)"))
                }
                FilledTonalButton(
                    onClick = onOpenWebQr,
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                    ),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
                ) {
                    QrCodeGlyph(18.dp, scheme.onSecondaryContainer)
                    Spacer(Modifier.width(8.dp))
                    Text("Web QR")
                }
            }
        }
    }
}

@Composable
private fun SendScanningPane(onStop: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ExpressiveLoader(modifier = Modifier.size(144.dp), color = scheme.primary)
            Text(
                text = dt("Cihazlar aranıyor…", "Searching devices…"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Text(
                text = dt(
                    "Yerel ağda (LAN / Ethernet) K-Share cihazları dinleniyor",
                    "Listening for K-Share peers on local network (LAN / Ethernet)",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            FilledTonalButton(
                onClick = onStop,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.secondaryContainer,
                    contentColor = scheme.onSecondaryContainer,
                ),
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(dt("Taramayı Durdur", "Stop Scanning"))
            }
        }
    }
}

@Composable
private fun SendFilesSelectedPane(
    files: List<File>,
    targetPeer: LanPeer?,
    onAddMore: () -> Unit,
    onRemoveFile: (File) -> Unit,
    onClear: () -> Unit,
    onSend: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val targetLabel = targetPeer?.let {
        val typeText = it.type.displayLabel()
        dt("Hedef: ${it.name} ($typeText)", "Target: ${it.name} ($typeText)")
    } ?: dt("Göndermek için alttaki çubuktan bir cihaz seç", "Select a device in the bar below to send")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dt("Seçilen Dosyalar (${files.size})", "Selected Files (${files.size})"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Text(
                    text = targetLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            FilledTonalButton(onClick = onAddMore, shape = CircleShape) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(dt("Ekle", "Add"))
            }

            FilledTonalButton(
                onClick = onClear,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.errorContainer,
                    contentColor = scheme.onErrorContainer,
                ),
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(dt("Temizle", "Clear"))
            }

            Button(
                onClick = onSend,
                enabled = targetPeer != null,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(dt("Şimdi Gönder", "Send Now"))
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(
                items = files,
                key = { _, file -> file.absolutePath },
                span = { index, _ ->
                    val isOddLast = files.size % 2 == 1 && index == files.lastIndex
                    GridItemSpan(if (isOddLast) 2 else 1)
                },
            ) { _, file ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.animateItem(
                        fadeInSpec = tween(200),
                        fadeOutSpec = tween(150),
                        placementSpec = null,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FileTypeBadge(
                            fileName = file.name,
                            containerColor = scheme.primaryContainer,
                            iconTint = scheme.onPrimaryContainer,
                            size = 42.dp,
                            file = file,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = file.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = DesktopStatsStore.formatBytes(file.length()),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        MaterialCancelIconButton(onClick = { onRemoveFile(file) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SendConnectingPane(
    peerName: String,
    peerType: PeerDeviceType,
    verificationCode: String?,
    badgeSpin: Float,
    onCancel: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(modifier = Modifier.size(204.dp), contentAlignment = Alignment.Center) {
                ExpressiveIndeterminateWavyRing(
                    activeColor = scheme.primary,
                    trackColor = scheme.secondaryContainer,
                    strokeWidth = 6.dp,
                    modifier = Modifier.size(200.dp),
                )
                PeerCookieBadge(
                    type = peerType,
                    size = 132.dp,
                    badgeSpin = badgeSpin,
                    badgeBg = scheme.primaryContainer,
                    glyphTint = scheme.onPrimaryContainer,
                )
            }

            Spacer(Modifier.height(16.dp))
            Text(text = peerName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = scheme.onSurface)
            Spacer(Modifier.height(2.dp))
            Text(text = dt("Bağlanılıyor…", "Connecting…"), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)

            if (!verificationCode.isNullOrBlank()) {
                Spacer(Modifier.height(14.dp))
                Surface(shape = CircleShape, color = scheme.secondaryContainer) {
                    Text(
                        text = verificationCode.chunked(3).joinToString(" "),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 3.sp,
                        ),
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = dt("Bu kodun diğer cihazla eşleştiğini doğrula", "Verify this code matches the other device"),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(18.dp))
            FilledTonalButton(
                onClick = onCancel,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.errorContainer,
                    contentColor = scheme.onErrorContainer,
                ),
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(dt("İptal", "Cancel"))
            }
        }
    }
}

@Composable
private fun SendTransferringPane(
    peerName: String,
    peerType: PeerDeviceType,
    state: ShareState,
    isDone: Boolean,
    badgeSpin: Float,
    wavePhase: Float,
    onTogglePause: () -> Unit,
    onCancelTransfer: () -> Unit,
    onCancelItem: (Long) -> Unit,
    onDoneDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val overall = if (isDone) 1f else state.overall
    val overallPct = (overall * 100).toInt()

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(22.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier
                .width(310.dp)
                .fillMaxHeight(),
            shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (isDone) {
                    ExpressiveCheckBadge(badgeSpin = badgeSpin, size = 136.dp)
                } else {
                    Box(modifier = Modifier.size(176.dp), contentAlignment = Alignment.Center) {
                        ExpressiveDeterminateWavyRing(
                            progress = overall,
                            wavePhase = wavePhase,
                            activeColor = scheme.primary,
                            trackColor = scheme.secondaryContainer,
                            strokeWidth = 6.dp,
                            modifier = Modifier.size(172.dp),
                        )
                        PeerCookieBadge(
                            type = peerType,
                            size = 114.dp,
                            badgeSpin = badgeSpin,
                            badgeBg = scheme.primaryContainer,
                            glyphTint = scheme.onPrimaryContainer,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isDone) {
                        dt("Aktarım Tamamlandı", "Transfer Complete")
                    } else {
                        dt("Genel İlerleme · %$overallPct", "Overall Progress · $overallPct%")
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDone) ExpressiveOnGreen else scheme.primary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isDone) {
                        dt("${state.sentCount} dosya V3E ile gönderildi", "${state.sentCount} files sent via V3E")
                    } else {
                        dt("Şifreli LAN · V3E", "Encrypted LAN · V3E")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(18.dp))

                if (isDone) {
                    Button(onClick = onDoneDismiss, shape = CircleShape) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(dt("Tamam", "Done"))
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(
                            onClick = onTogglePause,
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = scheme.primaryContainer,
                                contentColor = scheme.onPrimaryContainer,
                            ),
                        ) {
                            if (state.paused) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            } else {
                                PauseGlyph(16.dp, scheme.onPrimaryContainer)
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.paused) dt("Devam Et", "Resume") else dt("Duraklat", "Pause"))
                        }
                        FilledTonalButton(
                            onClick = onCancelTransfer,
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = scheme.errorContainer,
                                contentColor = scheme.onErrorContainer,
                            ),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(dt("İptal", "Cancel"))
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val doneCount = state.transfers.count { it.finished }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when {
                        isDone -> dt("Gönderilen Dosyalar", "Sent Files")
                        state.paused -> dt("Aktarım Duraklatıldı", "Transfer Paused")
                        else -> dt("Dosyalar Gönderiliyor", "Sending Files")
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Text(
                    text = "$doneCount / ${state.transfers.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.primary,
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.transfers, key = { it.id }) { item ->
                    SendFileProgressCard(
                        item = item,
                        badgeSpin = badgeSpin,
                        wavePhase = wavePhase,
                        onCancel = { onCancelItem(item.id) },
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

@Composable
private fun SendFileProgressCard(
    item: TransferItem,
    badgeSpin: Float,
    wavePhase: Float,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val pct = (item.fraction * 100).toInt()
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerHigh,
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
                                "${DesktopStatsStore.formatBytes(item.total)} · Tamamlandı",
                                "${DesktopStatsStore.formatBytes(item.total)} · Completed",
                            )
                        } else {
                            dt(
                                "${DesktopStatsStore.formatBytes(item.total)} · %$pct",
                                "${DesktopStatsStore.formatBytes(item.total)} · $pct%",
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.finished) ExpressiveOnGreen.copy(alpha = 0.88f) else scheme.onSurfaceVariant,
                    )
                }
                if (item.finished) {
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
private fun NearbyDevicesBottomBar(
    peers: List<LanPeer>,
    selectedPeerId: String?,
    scanning: Boolean,
    badgeSpin: Float,
    onScanToggle: () -> Unit,
    onSelectPeer: (LanPeer) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(102.dp),
        shape = RoundedCornerShape(26.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalButton(
                onClick = onScanToggle,
                modifier = Modifier.fillMaxHeight(),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (scanning) scheme.primaryContainer else scheme.secondaryContainer,
                    contentColor = if (scanning) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                ),
                contentPadding = PaddingValues(horizontal = 18.dp),
            ) {
                if (scanning) {
                    ExpressiveLoader(modifier = Modifier.size(24.dp), color = scheme.onPrimaryContainer)
                } else {
                    Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(if (scanning) dt("Taranıyor…", "Scanning…") else dt("Tara", "Scan"))
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.CenterStart,
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = peers.isEmpty(),
                    enter = fadeIn(tween(220)),
                    exit = fadeOut(tween(150)),
                ) {
                    Text(
                        text = dt("Yerel ağda K-Share cihazları dinleniyor…", "Listening for K-Share devices on LAN…"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }

                LazyRow(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(peers, key = { it.deviceId }) { peer ->
                        DesktopPeerCard(
                            peer = peer,
                            selected = peer.deviceId == selectedPeerId,
                            badgeSpin = badgeSpin,
                            onClick = { onSelectPeer(peer) },
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(200),
                                fadeOutSpec = tween(180),
                                placementSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopPeerCard(
    peer: LanPeer,
    selected: Boolean,
    badgeSpin: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    val highlighted = selected || hovered

    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entrance.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.72f,
                stiffness = 380f,
            ),
        )
    }

    val cardBg by animateColorAsState(
        targetValue = if (highlighted) scheme.primaryContainer else scheme.surfaceContainerHigh,
        label = "peerCardBg",
    )
    val badgeBg by animateColorAsState(
        targetValue = if (highlighted) scheme.primary else scheme.primaryContainer,
        label = "peerBadgeBg",
    )
    val glyphTint by animateColorAsState(
        targetValue = if (highlighted) scheme.onPrimary else scheme.onPrimaryContainer,
        label = "peerGlyphTint",
    )
    val textTint = if (highlighted) scheme.onPrimaryContainer else scheme.onSurface
    val cardShape = RoundedCornerShape(22.dp)

    Surface(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer {
                val p = entrance.value
                alpha = p.coerceIn(0f, 1f)
                val s = 0.86f + 0.14f * p
                scaleX = s
                scaleY = s
                translationX = (1f - p) * 28f
            }
            .clip(cardShape)
            .hoverable(hoverSource)
            .clickable(onClick = onClick),
        shape = cardShape,
        color = cardBg,
        border = if (selected) BorderStroke(1.5.dp, scheme.primary) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PeerCookieBadge(
                type = peer.type,
                size = 50.dp,
                badgeSpin = badgeSpin,
                badgeBg = badgeBg,
                glyphTint = glyphTint,
            )
            Column {
                Text(
                    text = peer.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = textTint,
                )
                Text(
                    text = peer.type.displayLabel(),
                    style = MaterialTheme.typography.bodySmall,
                    color = textTint.copy(alpha = 0.78f),
                )
            }
        }
    }
}
