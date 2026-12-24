@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kshare.core.FileStore
import com.kshare.core.LanListenEndpoint
import com.kshare.core.Peer
import com.kshare.core.SavedFile
import com.kshare.core.ShareState
import com.kshare.core.Stage
import com.kshare.core.TransferItem

@Composable
internal fun TvReceiveScreen(
    state: ShareState,
    recentFiles: List<SavedFile>,
    deviceName: String,
    lanEndpoint: LanListenEndpoint?,
    pairUri: String?,
    onRestartReceive: () -> Unit,
    onOpenWebShare: () -> Unit,
    onTogglePause: () -> Unit,
    onCancelTransfer: () -> Unit,
    onOpenFile: (Uri, String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // Sol Sütun: Durum + Canlı Aktarım veya Son Alınanlar
        Column(
            modifier = Modifier
                .weight(1.25f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = scheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = when (state.stage) {
                                    Stage.Transferring -> if (state.paused) {
                                        tvUiTr("Aktarım Duraklatıldı", "Transfer Paused")
                                    } else {
                                        tvUiTr("Dosya Alınıyor…", "Receiving Files…")
                                    }
                                    Stage.Advertising -> tvUiTr("Almaya Hazır (LAN + Nearby)", "Ready to Receive (LAN + Nearby)")
                                    Stage.Connecting -> tvUiTr("Bağlanılıyor…", "Connecting…")
                                    Stage.Done -> tvUiTr("Aktarım Tamamlandı", "Transfer Complete")
                                    else -> tvUiTr("Alıcı Başlatılıyor…", "Starting Receiver…")
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = if (lanEndpoint != null) {
                                    "$deviceName · ${lanEndpoint.ip}:${lanEndpoint.port}"
                                } else {
                                    tvUiTr("$deviceName · Nearby aktif, Wi-Fi bekleniyor", "$deviceName · Nearby active, waiting for Wi-Fi")
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvActionPill(
                            label = tvUiTr("Yenile", "Refresh"),
                            icon = Icons.Filled.Refresh,
                            containerColor = scheme.secondaryContainer,
                            contentColor = scheme.onSecondaryContainer,
                            onClick = onRestartReceive,
                        )
                        TvActionPill(
                            label = tvUiTr("Web / Tarayıcı QR", "Web / Browser QR"),
                            icon = Icons.Filled.Share,
                            containerColor = scheme.tertiaryContainer,
                            contentColor = scheme.onTertiaryContainer,
                            onClick = onOpenWebShare,
                        )
                    }
                }
            }

            if (state.error != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = scheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = state.error.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }

            if (state.stage == Stage.Transferring) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvActionPill(
                        label = if (state.paused) tvUiTr("Devam Et", "Resume") else tvUiTr("Duraklat", "Pause"),
                        icon = Icons.Filled.PlayArrow,
                        containerColor = scheme.primaryContainer,
                        contentColor = scheme.onPrimaryContainer,
                        onClick = onTogglePause,
                    )
                    TvActionPill(
                        label = tvUiTr("İptal Et", "Cancel"),
                        icon = Icons.Filled.Close,
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                        onClick = onCancelTransfer,
                    )
                }
            }

            if (state.transfers.isNotEmpty()) {
                Text(
                    text = tvUiTr("Aktarım Kuyruğu", "Transfer Queue"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.primary,
                    modifier = Modifier.padding(start = 4.dp),
                )
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.transfers, key = { it.id }) { item ->
                        TvTransferCard(
                            item = item,
                            onOpen = {
                                val u = item.uri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                                if (u != null) onOpenFile(u, item.name)
                            },
                        )
                    }
                }
            } else {
                Text(
                    text = tvUiTr("Son Alınan Dosyalar", "Recently Received"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.primary,
                    modifier = Modifier.padding(start = 4.dp),
                )
                if (recentFiles.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = scheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(24.dp)) {
                            Text(
                                text = tvUiTr(
                                    "Henüz alınan dosya yok. Telefonundan Nearby/LAN ile gönder veya sağdaki QR kodu okut.",
                                    "No received files yet. Send via Nearby/LAN from your phone or scan the QR code on the right.",
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(recentFiles, key = { it.uri.toString() }) { file ->
                            val isApk = isInstallablePackage(file.name)
                            TvFocusableCard(
                                onClick = { onOpenFile(file.uri, file.name) },
                                shape = RoundedCornerShape(18.dp),
                                containerColor = scheme.surfaceContainerLow,
                                focusedContainerColor = scheme.primaryContainer.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = scheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = FileStore.sizeText(file.size),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isApk) scheme.primary else scheme.secondaryContainer,
                                    ) {
                                        Text(
                                            text = if (isApk) tvUiTr("Kur", "Install") else tvUiTr("Aç", "Open"),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isApk) scheme.onPrimary else scheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sağ Sütun: Hızlı Eşleşme QR Kartı (kshare://pair)
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerLow,
            modifier = Modifier
                .weight(0.85f)
                .fillMaxHeight(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = tvUiTr("Hızlı Eşleşme (QR)", "Quick Pair (QR)"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = tvUiTr(
                        "İstersen telefon kamerasıyla okutup doğrudan LAN bağlantısı kur",
                        "Optionally scan with your phone camera for direct LAN pairing",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))

                if (pairUri != null) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = Color.White,
                        shadowElevation = 6.dp,
                        modifier = Modifier.size(224.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TvQrCode(
                                content = pairUri,
                                size = 196.dp,
                                dotColor = Color(0xFF141218),
                                finderColor = Color(0xFF1E1B26),
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier.size(210.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            LoadingIndicator(Modifier.size(44.dp))
                            Text(
                                text = tvUiTr("Yerel ağ bekleniyor…", "Waiting for local Wi-Fi…"),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                if (lanEndpoint != null) {
                    Surface(shape = CircleShape, color = scheme.secondaryContainer) {
                        Text(
                            text = "${lanEndpoint.ip}:${lanEndpoint.port}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TvSendScreen(
    state: ShareState,
    selectedUris: List<Uri>,
    onRefreshPeers: () -> Unit,
    onPickFromExplorer: () -> Unit,
    onClearSelected: () -> Unit,
    onSendToPeer: (Peer) -> Unit,
    onOpenWebShare: () -> Unit,
    onTogglePause: () -> Unit,
    onCancelTransfer: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Üst Seçili Dosyalar & Aksiyon Çubuğu
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = tvUiTr("TV'den Dosya Gönder", "Send Files from TV"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = if (selectedUris.isEmpty()) {
                            tvUiTr("Önce Dosya Gezgini'nden dosya seç", "Select files from File Explorer first")
                        } else {
                            tvUiTr("${selectedUris.size} dosya seçildi · Aşağıdan hedef cihazı seç", "${selectedUris.size} file(s) selected · Pick a target device below")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }

                TvActionPill(
                    label = tvUiTr("Dosya Seç", "Pick Files"),
                    icon = Icons.Filled.Add,
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                    onClick = onPickFromExplorer,
                )

                if (selectedUris.isNotEmpty()) {
                    TvActionPill(
                        label = tvUiTr("Web QR", "Web QR"),
                        icon = Icons.Filled.Share,
                        containerColor = scheme.tertiaryContainer,
                        contentColor = scheme.onTertiaryContainer,
                        onClick = onOpenWebShare,
                    )
                    TvActionPill(
                        label = tvUiTr("Temizle", "Clear"),
                        icon = Icons.Filled.Close,
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                        onClick = onClearSelected,
                    )
                }

                TvActionPill(
                    label = tvUiTr("Tara", "Scan"),
                    icon = Icons.Filled.Refresh,
                    containerColor = scheme.secondaryContainer,
                    contentColor = scheme.onSecondaryContainer,
                    onClick = onRefreshPeers,
                )
            }
        }

        if (state.error != null) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = scheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = state.error.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }

        if (state.stage == Stage.Transferring || state.stage == Stage.Connecting) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.outgoingCode != null) {
                    Surface(shape = CircleShape, color = scheme.primaryContainer) {
                        Text(
                            text = tvUiTr("Doğrulama Kodu: ${state.outgoingCode}", "Code: ${state.outgoingCode}"),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                            fontWeight = FontWeight.Bold,
                            color = scheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        )
                    }
                }
                if (state.stage == Stage.Transferring) {
                    TvActionPill(
                        label = if (state.paused) tvUiTr("Devam Et", "Resume") else tvUiTr("Duraklat", "Pause"),
                        icon = Icons.Filled.PlayArrow,
                        containerColor = scheme.primaryContainer,
                        contentColor = scheme.onPrimaryContainer,
                        onClick = onTogglePause,
                    )
                }
                TvActionPill(
                    label = tvUiTr("İptal Et", "Cancel"),
                    icon = Icons.Filled.Close,
                    containerColor = scheme.errorContainer,
                    contentColor = scheme.onErrorContainer,
                    onClick = onCancelTransfer,
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.transfers, key = { it.id }) { item ->
                    TvTransferCard(item = item, onOpen = {})
                }
            }
        } else {
            Text(
                text = tvUiTr("Yakındaki Cihazlar (LAN + Nearby)", "Nearby Devices (LAN + Nearby)"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.primary,
                modifier = Modifier.padding(start = 4.dp),
            )

            if (state.peers.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = scheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LoadingIndicator(Modifier.size(48.dp))
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = tvUiTr("Yakındaki K-Share cihazları aranıyor…", "Searching for nearby K-Share devices…"),
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = tvUiTr("Karşı cihazda K-Share Al sekmesinin açık olduğundan emin ol", "Make sure the Receive tab is open on the target device"),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.peers, key = { it.id }) { peer ->
                        TvFocusableCard(
                            onClick = {
                                if (selectedUris.isEmpty()) onPickFromExplorer() else onSendToPeer(peer)
                            },
                            shape = RoundedCornerShape(22.dp),
                            containerColor = scheme.surfaceContainerLow,
                            focusedContainerColor = scheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) { focused ->
                            val tint = if (focused) scheme.onPrimaryContainer else scheme.onSurface
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Icon(Icons.Filled.Phone, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = peer.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tint,
                                    )
                                    Text(
                                        text = if (peer.isWatch) "Wear OS" else tvUiTr("K-Share Cihazı", "K-Share Device"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tint.copy(alpha = 0.78f),
                                    )
                                }
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = tint)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TvTransferCard(
    item: TransferItem,
    onOpen: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val progress = if (item.total > 0L) (item.done.toFloat() / item.total.toFloat()).coerceIn(0f, 1f) else 0f
    val isApk = isInstallablePackage(item.name)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (item.finished) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (item.finished) {
                            "${FileStore.sizeText(item.total.coerceAtLeast(item.done))} · ${tvUiTr("Tamamlandı", "Completed")}"
                        } else if (item.total > 0L) {
                            "${FileStore.sizeText(item.done)} / ${FileStore.sizeText(item.total)} (%${(progress * 100).toInt()})"
                        } else {
                            tvUiTr("Aktarılıyor…", "Transferring…")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }

                if (item.finished && !item.sending && item.uri != null) {
                    TvActionPill(
                        label = if (isApk) tvUiTr("Kur", "Install") else tvUiTr("Aç", "Open"),
                        icon = Icons.Filled.PlayArrow,
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                        onClick = onOpen,
                    )
                }
            }

            if (!item.finished) {
                LinearWavyProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
