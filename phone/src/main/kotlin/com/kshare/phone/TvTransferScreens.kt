@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kshare.core.FileStore
import com.kshare.core.LanListenEndpoint
import com.kshare.core.LocalWebServer
import com.kshare.core.Peer
import com.kshare.core.SavedFile
import com.kshare.core.ShareState
import com.kshare.core.Stage
import com.kshare.core.TransferItem
import java.util.Locale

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
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Orta Sütun: Durum + Aktarım Kuyruğu veya Son Alınanlar
        Column(
            modifier = Modifier
                .weight(1.25f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = scheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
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
                            customGlyph = { c -> QrCodeGlyph(18.dp, c) },
                            containerColor = scheme.primaryContainer,
                            contentColor = scheme.onPrimaryContainer,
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
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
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

            val listState = rememberLazyListState()
            if (state.transfers.isNotEmpty()) {
                Text(
                    text = tvUiTr("Aktarım Kuyruğu", "Transfer Queue"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.primary,
                    modifier = Modifier.padding(start = 4.dp),
                )
                SheetScrollFadeBox(
                    listState = listState,
                    fadeColor = scheme.background,
                    modifier = Modifier.weight(1f),
                ) {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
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
                    SheetScrollFadeBox(
                        listState = listState,
                        fadeColor = scheme.background,
                        modifier = Modifier.weight(1f),
                    ) {
                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(recentFiles, key = { it.uri.toString() }) { file ->
                                val isApk = isInstallablePackage(file.name)
                                TvFocusableCard(
                                    onClick = { onOpenFile(file.uri, file.name) },
                                    shape = RoundedCornerShape(18.dp),
                                    containerColor = scheme.surfaceContainerLow,
                                    focusedContainerColor = scheme.primaryContainer.copy(alpha = 0.55f),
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
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = tvUiTr("Hızlı Eşleşme (QR)", "Quick Pair (QR)"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = tvUiTr(
                        "Telefon kamerasıyla okutup doğrudan LAN bağlantısı kur",
                        "Scan with your phone camera for direct LAN pairing",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))

                if (pairUri != null) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = Color.White,
                        shadowElevation = 6.dp,
                        modifier = Modifier.size(216.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TvQrCode(
                                content = pairUri,
                                size = 192.dp,
                                dotColor = Color(0xFF141218),
                                finderColor = Color(0xFF1E1B26),
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier.size(200.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            LoadingIndicator(Modifier.size(56.dp))
                            Text(
                                text = tvUiTr("Yerel ağ bekleniyor…", "Waiting for local Wi-Fi…"),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                if (lanEndpoint != null) {
                    Surface(shape = CircleShape, color = scheme.secondaryContainer) {
                        Text(
                            text = "${lanEndpoint.ip}:${lanEndpoint.port}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * TV Gönder Ekranı: Sol menünün yanında dikey seçenekler barı + sağda telefondaki gibi M3 Expressive keşif sahnesi.
 */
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
    val motion = MaterialTheme.motionScheme
    val cookieShape = MaterialShapes.Cookie9Sided.toShape()

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Sol Dikey Dosya & Aksiyon Paneli (NavRail ile uyumlu)
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerLow,
            modifier = Modifier
                .width(230.dp)
                .fillMaxHeight(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                    Text(
                        text = tvUiTr("Gönder", "Send Files"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (selectedUris.isEmpty()) {
                            tvUiTr("Dosya seçilmedi", "No files selected")
                        } else {
                            tvUiTr("${selectedUris.size} dosya hazır", "${selectedUris.size} file(s) ready")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selectedUris.isEmpty()) scheme.onSurfaceVariant else scheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }

                TvActionPill(
                    label = tvUiTr("Dosya Seç", "Pick Files"),
                    icon = Icons.Filled.Add,
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                    onClick = onPickFromExplorer,
                    modifier = Modifier.fillMaxWidth(),
                )

                TvActionPill(
                    label = tvUiTr("Yeniden Tara", "Scan Devices"),
                    icon = Icons.Filled.Refresh,
                    containerColor = scheme.secondaryContainer,
                    contentColor = scheme.onSecondaryContainer,
                    onClick = onRefreshPeers,
                    modifier = Modifier.fillMaxWidth(),
                )

                TvActionPill(
                    label = tvUiTr("Web / QR Paylaş", "Web / QR Share"),
                    customGlyph = { c -> QrCodeGlyph(18.dp, c) },
                    containerColor = scheme.tertiaryContainer,
                    contentColor = scheme.onTertiaryContainer,
                    onClick = onOpenWebShare,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (selectedUris.isNotEmpty()) {
                    TvActionPill(
                        label = tvUiTr("Seçimi Temizle", "Clear Selection"),
                        icon = Icons.Filled.Close,
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                        onClick = onClearSelected,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(Modifier.weight(1f))

                if (state.stage == Stage.Transferring || state.stage == Stage.Connecting) {
                    if (state.stage == Stage.Transferring) {
                        TvActionPill(
                            label = if (state.paused) tvUiTr("Devam Et", "Resume") else tvUiTr("Duraklat", "Pause"),
                            icon = Icons.Filled.PlayArrow,
                            containerColor = scheme.primaryContainer,
                            contentColor = scheme.onPrimaryContainer,
                            onClick = onTogglePause,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    TvActionPill(
                        label = tvUiTr("İptal Et", "Cancel"),
                        icon = Icons.Filled.Close,
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                        onClick = onCancelTransfer,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Sağ Ana Keşif & Aktarım Sahnesi (Telefondaki PeerStage ile aynı M3 Expressive dil)
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerLow,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.error != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = scheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = state.error.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }

                AnimatedContent(
                    targetState = when {
                        state.stage == Stage.Transferring || state.stage == Stage.Connecting -> "transfer"
                        state.peers.isNotEmpty() -> "peers"
                        else -> "searching"
                    },
                    transitionSpec = {
                        (fadeIn(motion.defaultEffectsSpec()) + scaleIn(spring(dampingRatio = 0.78f, stiffness = 360f), initialScale = 0.94f)) togetherWith
                            (fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), targetScale = 0.96f))
                    },
                    modifier = Modifier.weight(1f),
                    label = "tvSendStage",
                ) { mode ->
                    when (mode) {
                        "searching" -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                LoadingIndicator(
                                    modifier = Modifier.size(96.dp),
                                    color = scheme.primary,
                                )
                                Spacer(Modifier.height(18.dp))
                                Text(
                                    text = tvUiTr("Yakındaki cihazlar aranıyor…", "Searching for nearby devices…"),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = tvUiTr(
                                        "Karşı cihazda K-Share Al sekmesinin açık olduğundan emin ol",
                                        "Make sure the Receive tab is open on the target device",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }

                        "transfer" -> {
                            val listState = rememberLazyListState()
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = if (state.stage == Stage.Connecting) {
                                            tvUiTr("Bağlanılıyor…", "Connecting…")
                                        } else {
                                            tvUiTr("Gönderiliyor…", "Sending…")
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.onSurface,
                                    )
                                    if (state.outgoingCode != null) {
                                        Surface(shape = CircleShape, color = scheme.primaryContainer) {
                                            Text(
                                                text = state.outgoingCode.orEmpty(),
                                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                                                fontWeight = FontWeight.Bold,
                                                color = scheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                            )
                                        }
                                    }
                                }
                                SheetScrollFadeBox(
                                    listState = listState,
                                    fadeColor = scheme.surfaceContainerLow,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    LazyColumn(
                                        state = listState,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(state.transfers, key = { it.id }) { item ->
                                            TvTransferCard(item = item, onOpen = {})
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            val listState = rememberLazyListState()
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = tvUiTr("Yakındaki Cihazlar", "Nearby Devices"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.primary,
                                )
                                SheetScrollFadeBox(
                                    listState = listState,
                                    fadeColor = scheme.surfaceContainerLow,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    LazyColumn(
                                        state = listState,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(state.peers, key = { it.id }) { peer ->
                                            TvFocusableCard(
                                                onClick = {
                                                    if (selectedUris.isEmpty()) onPickFromExplorer() else onSendToPeer(peer)
                                                },
                                                shape = RoundedCornerShape(24.dp),
                                                containerColor = scheme.surfaceContainerHigh,
                                                focusedContainerColor = scheme.primaryContainer,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) { focused ->
                                                val tint = if (focused) scheme.onPrimaryContainer else scheme.onSurface
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 18.dp, vertical = 14.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .clip(cookieShape)
                                                            .background(
                                                                if (focused) scheme.primary else scheme.primaryContainer,
                                                            ),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        val glyphColor = if (focused) scheme.onPrimary else scheme.onPrimaryContainer
                                                        if (peer.isWatch) {
                                                            TvWatchGlyph(24.dp, glyphColor)
                                                        } else {
                                                            TvPhoneGlyph(24.dp, glyphColor)
                                                        }
                                                    }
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
                                                    TvSendGlyph(20.dp, tint)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tam Ekran 3 Sütunlu TV Web / QR Ekranı (BottomSheet yerine):
 * Sol: QR Kodu + Adres + Durdur | Orta: Web QR Ayarları | Sağ: Gelen Erişim İstekleri (tekse dikey kart, çoksa liste -> detay)
 */
@Composable
internal fun TvWebQrScreen(
    server: LocalWebServer,
    uris: List<Uri>,
    onBack: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val state by server.state.collectAsStateWithLifecycle()
    var selectedRequestId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (!server.state.value.running) {
            server.start(uris, allowUploads = true, durationSeconds = 600)
        } else {
            server.updateSharedUris(uris)
        }
    }

    LaunchedEffect(state.pendingRequests) {
        if (selectedRequestId != null && state.pendingRequests.none { it.id == selectedRequestId }) {
            selectedRequestId = null
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Sütun: Web QR + Adres + Durdur / Geri
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerLow,
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TvActionPill(
                        label = tvUiTr("Geri", "Back"),
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        containerColor = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                        onClick = onBack,
                    )
                    if (state.running && state.remainingSeconds > 0) {
                        val timeText = String.format(Locale.US, "%02d:%02d", state.remainingSeconds / 60, state.remainingSeconds % 60)
                        Surface(shape = CircleShape, color = scheme.primaryContainer) {
                            Text(
                                text = timeText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val qrContent = state.qrUrl ?: state.url
                    if (qrContent != null) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = Color.White,
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(196.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                TvQrCode(
                                    content = qrContent,
                                    size = 176.dp,
                                    dotColor = Color(0xFF141218),
                                    finderColor = Color(0xFF1E1B26),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Surface(shape = CircleShape, color = scheme.secondaryContainer) {
                            Text(
                                text = state.url.orEmpty(),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                color = scheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    } else {
                        LoadingIndicator(Modifier.size(56.dp))
                    }
                }

                TvActionPill(
                    label = tvUiTr("Sunucuyu Durdur", "Stop Server"),
                    icon = Icons.Filled.Close,
                    containerColor = scheme.errorContainer,
                    contentColor = scheme.onErrorContainer,
                    onClick = {
                        server.stop()
                        onBack()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // 2. Sütun (Orta): Web QR Ayarları
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerLow,
            modifier = Modifier
                .weight(1.05f)
                .fillMaxHeight(),
        ) {
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = tvUiTr("Web QR Ayarları", "Web QR Settings"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                SheetScrollFadeBox(
                    scrollState = scrollState,
                    fadeColor = scheme.surfaceContainerLow,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(
                        modifier = Modifier.verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TvToggleRow(
                            title = tvUiTr("Erişim onayı iste", "Require approval"),
                            subtitle = tvUiTr("Kabul etmedikçe dosyalar görünmez", "Files stay hidden until accepted"),
                            checked = state.requireApproval,
                            onToggle = { server.setRequireApproval(!state.requireApproval) },
                        )
                        TvToggleRow(
                            title = tvUiTr("Tarayıcıdan yüklemeye izin ver", "Allow browser uploads"),
                            subtitle = "Download/K-Share",
                            checked = state.allowUpload,
                            onToggle = { server.setAllowUpload(!state.allowUpload) },
                        )
                        TvToggleRow(
                            title = tvUiTr("PIN koruması", "PIN protection"),
                            subtitle = if (state.pinEnabled && state.pinCode != null) {
                                "PIN: ${state.pinCode}"
                            } else {
                                tvUiTr("6 haneli şifre", "6-digit code")
                            },
                            checked = state.pinEnabled,
                            onToggle = { server.setPinEnabled(!state.pinEnabled) },
                        )
                        TvToggleRow(
                            title = tvUiTr("Tek seferlik paylaşım", "One-time share"),
                            subtitle = tvUiTr("İlk indirmeden sonra kapanır", "Auto-stop after first download"),
                            checked = state.oneTime,
                            onToggle = { server.setOneTime(!state.oneTime) },
                        )
                        TvToggleRow(
                            title = tvUiTr("HTTPS şifreleme", "HTTPS encryption"),
                            subtitle = tvUiTr("Yerel Wi-Fi trafiğini TLS ile şifreler", "Encrypts local Wi-Fi with TLS"),
                            checked = state.httpsEnabled,
                            onToggle = { server.setHttpsEnabled(!state.httpsEnabled) },
                        )
                    }
                }
            }
        }

        // 3. Sütun (Sağ): Gelen İstekler (Tekse dikey sayfa, birden fazlaysa liste -> tıklayınca dikey sayfa)
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerLow,
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight(),
        ) {
            val activeReq = when {
                state.pendingRequests.size == 1 -> state.pendingRequests.first()
                selectedRequestId != null -> state.pendingRequests.firstOrNull { it.id == selectedRequestId }
                else -> null
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = tvUiTr("Erişim İstekleri (${state.pendingRequests.size})", "Access Requests (${state.pendingRequests.size})"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )

                AnimatedContent(
                    targetState = activeReq?.id ?: if (state.pendingRequests.isEmpty()) "empty" else "list",
                    transitionSpec = {
                        (fadeIn(motion.defaultEffectsSpec()) + scaleIn(spring(dampingRatio = 0.78f, stiffness = 360f), initialScale = 0.94f)) togetherWith
                            (fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), targetScale = 0.96f))
                    },
                    modifier = Modifier.weight(1f),
                    label = "tvWebReqStage",
                ) { _ ->
                    when {
                        activeReq != null -> {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = scheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    if (state.pendingRequests.size > 1) {
                                        Row(Modifier.fillMaxWidth()) {
                                            TvActionPill(
                                                label = tvUiTr("Liste", "List"),
                                                icon = Icons.AutoMirrored.Filled.ArrowBack,
                                                containerColor = scheme.secondaryContainer,
                                                contentColor = scheme.onSecondaryContainer,
                                                onClick = { selectedRequestId = null },
                                            )
                                        }
                                    } else {
                                        Spacer(Modifier.height(1.dp))
                                    }

                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            imageVector = Icons.Filled.Lock,
                                            contentDescription = null,
                                            tint = scheme.primary,
                                            modifier = Modifier.size(34.dp),
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            text = activeReq.clientLabel,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = scheme.onSurface,
                                            textAlign = TextAlign.Center,
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = activeReq.ip,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        TvActionPill(
                                            label = tvUiTr("Kabul Et", "Accept"),
                                            icon = Icons.Filled.Check,
                                            containerColor = scheme.primary,
                                            contentColor = scheme.onPrimary,
                                            onClick = {
                                                server.approveRequest(activeReq.id)
                                                selectedRequestId = null
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        TvActionPill(
                                            label = tvUiTr("Reddet", "Decline"),
                                            icon = Icons.Filled.Close,
                                            containerColor = scheme.errorContainer,
                                            contentColor = scheme.onErrorContainer,
                                            onClick = {
                                                server.denyRequest(activeReq.id)
                                                selectedRequestId = null
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }

                        state.pendingRequests.isNotEmpty() -> {
                            val reqListState = rememberLazyListState()
                            SheetScrollFadeBox(
                                listState = reqListState,
                                fadeColor = scheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                LazyColumn(
                                    state = reqListState,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(state.pendingRequests, key = { it.id }) { req ->
                                        TvFocusableCard(
                                            onClick = { selectedRequestId = req.id },
                                            shape = RoundedCornerShape(18.dp),
                                            containerColor = scheme.surfaceContainerHigh,
                                            focusedContainerColor = scheme.primaryContainer,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) { focused ->
                                            val tint = if (focused) scheme.onPrimaryContainer else scheme.onSurface
                                            Column(Modifier.padding(14.dp)) {
                                                Text(
                                                    text = req.clientLabel,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = tint,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = req.ip,
                                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                    color = tint.copy(alpha = 0.78f),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = tvUiTr(
                                        "Bekleyen erişim isteği yok.\nTarayıcıdan bağlanan cihazlar burada görünecek.",
                                        "No pending access requests.\nConnected browsers will appear here.",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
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
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
                        modifier = Modifier.size(22.dp),
                    )
                }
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
