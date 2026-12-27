@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalComposeUiApi::class)

package com.kshare.phone

import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun TvReceiveScreen(
    state: ShareState,
    recentFiles: List<SavedFile>,
    deviceName: String,
    lanEndpoint: LanListenEndpoint?,
    pairUri: String?,
    refreshFocusRequester: FocusRequester,
    onRestartReceive: () -> Unit,
    onOpenWebShare: () -> Unit,
    onTogglePause: () -> Unit,
    onCancelTransfer: () -> Unit,
    onCancelItem: (Long) -> Unit = {},
    onOpenFile: (Uri, String) -> Unit,
    onDeleteFile: (Uri) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val badgeShape = remember { SettingsPolygonShape(settingsBadgePolygon) }
    val spinTransition = rememberInfiniteTransition(label = "tvReceiveBadgeSpin")
    val spinState = spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 22_000, easing = LinearEasing)),
        label = "spin",
    )

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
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
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = when (state.stage) {
                            Stage.Transferring -> if (state.paused) {
                                tvUiTr("Aktarım Duraklatıldı", "Transfer Paused")
                            } else {
                                tvUiTr("Dosya Alınıyor…", "Receiving Files…")
                            }
                            Stage.Advertising -> tvUiTr("Almaya Hazır", "Ready to Receive")
                            Stage.Connecting -> tvUiTr("Bağlanılıyor…", "Connecting…")
                            Stage.Done -> tvUiTr("Aktarım Tamamlandı", "Transfer Complete")
                            else -> tvUiTr("Alıcı Başlatılıyor…", "Starting Receiver…")
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvActionPill(
                            label = tvUiTr("Yenile", "Refresh"),
                            icon = Icons.Filled.Refresh,
                            containerColor = scheme.secondaryContainer,
                            contentColor = scheme.onSecondaryContainer,
                            onClick = onRestartReceive,
                            modifier = Modifier.focusRequester(refreshFocusRequester),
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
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
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TvActionPill(
                        label = if (state.paused) tvUiTr("Devam Et", "Resume") else tvUiTr("Duraklat", "Pause"),
                        icon = if (state.paused) Icons.Filled.PlayArrow else null,
                        customGlyph = if (state.paused) null else { c -> TvPauseGlyph(18.dp, c) },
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = tvUiTr("Aktarım Kuyruğu", "Transfer Queue"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.primary,
                    )
                    val doneCount = state.transfers.count { it.finished }
                    Text(
                        text = "$doneCount / ${state.transfers.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
                SheetScrollFadeBox(
                    listState = listState,
                    fadeColor = scheme.background,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        itemsIndexed(state.transfers, key = { _, item -> item.id }) { _, item ->
                            Box(
                                modifier = Modifier
                                    .animateItem(
                                        fadeInSpec = motion.defaultEffectsSpec(),
                                        fadeOutSpec = motion.fastEffectsSpec(),
                                        placementSpec = motion.defaultSpatialSpec(),
                                    )
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                            ) {
                                TvTransferCard(
                                    item = item,
                                    onOpen = {
                                        val u = item.uri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                                        if (u != null) onOpenFile(u, item.name)
                                    },
                                    onDelete = {
                                        val u = item.uri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                                        if (u != null) onDeleteFile(u)
                                    },
                                    onCancel = { onCancelItem(item.id) },
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = tvUiTr("Son Alınan Dosyalar", "Recently Received"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.primary,
                    modifier = Modifier.padding(start = 8.dp),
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
                                    "Henüz alınan dosya yok. Telefonundan veya saatinden Nearby/LAN ile gönder.",
                                    "No received files yet. Send via Nearby/LAN from your phone or watch.",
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
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            itemsIndexed(recentFiles, key = { _, file -> file.uri.toString() }) { idx, file ->
                                val isLastItem = idx == recentFiles.lastIndex
                                val isApk = isInstallablePackage(file.name)
                                TvFocusableCard(
                                    onClick = { onOpenFile(file.uri, file.name) },
                                    shape = RoundedCornerShape(20.dp),
                                    containerColor = scheme.surfaceContainerLow,
                                    focusedContainerColor = scheme.primaryContainer,
                                    modifier = Modifier
                                        .animateItem(
                                            fadeInSpec = motion.defaultEffectsSpec(),
                                            fadeOutSpec = motion.fastEffectsSpec(),
                                            placementSpec = motion.defaultSpatialSpec(),
                                        )
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp)
                                        .focusProperties {
                                            right = FocusRequester.Cancel
                                            if (isLastItem) down = FocusRequester.Cancel
                                        },
                                ) { focused ->
                                    val tint = if (focused) scheme.onPrimaryContainer else scheme.onSurface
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
                                                color = tint,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = FileStore.sizeText(file.size),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = tint.copy(alpha = 0.76f),
                                            )
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = when {
                                                focused && isApk -> scheme.primary
                                                focused -> scheme.primary.copy(alpha = 0.18f)
                                                isApk -> scheme.primary
                                                else -> scheme.secondaryContainer
                                            },
                                        ) {
                                            Text(
                                                text = if (isApk) tvUiTr("Kur", "Install") else tvUiTr("Aç", "Open"),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = when {
                                                    isApk -> scheme.onPrimary
                                                    focused -> scheme.onPrimaryContainer
                                                    else -> scheme.onSecondaryContainer
                                                },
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

        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerLow,
            modifier = Modifier
                .width(304.dp)
                .fillMaxHeight(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.size(188.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                rotationZ = spinState.value
                                shape = badgeShape
                                clip = true
                            }
                            .background(scheme.primaryContainer),
                    )
                    TvGlyph(110.dp, scheme.onPrimaryContainer, scheme.primaryContainer)
                }

                Spacer(Modifier.height(20.dp))

                Text(
                    text = tvUiTr("Görünür adın: $deviceName", "Visible as: $deviceName"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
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
    onRemoveSelected: (Uri) -> Unit,
    onClearSelected: () -> Unit,
    onSendToPeer: (Peer) -> Unit,
    onOpenWebShare: () -> Unit,
    onTogglePause: () -> Unit,
    onCancelTransfer: () -> Unit,
    onCancelItem: (Long) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val badgeShape = remember { SettingsPolygonShape(settingsBadgePolygon) }
    val spinTransition = rememberInfiniteTransition(label = "tvPeerBadgeSpin")
    val spinState = spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 20_000, easing = LinearEasing)),
        label = "spin",
    )

    var chosenPeer by remember { mutableStateOf<Peer?>(null) }
    LaunchedEffect(state.stage) {
        if (state.stage == Stage.Discovering || state.stage == Stage.Idle) {
            chosenPeer = null
        }
    }

    fun selectPeer(peer: Peer) {
        if (selectedUris.isEmpty()) {
            onPickFromExplorer()
        } else {
            chosenPeer = peer
            onSendToPeer(peer)
        }
    }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerLow,
            modifier = Modifier
                .weight(1.05f)
                .fillMaxHeight(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TvActionPill(
                        label = tvUiTr("Dosya Seç", "Pick Files"),
                        icon = Icons.Filled.Add,
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                        onClick = onPickFromExplorer,
                        modifier = Modifier.weight(1f),
                    )
                    TvActionPill(
                        label = tvUiTr("Web QR", "Web QR"),
                        customGlyph = { c -> QrCodeGlyph(18.dp, c) },
                        containerColor = scheme.tertiaryContainer,
                        contentColor = scheme.onTertiaryContainer,
                        onClick = onOpenWebShare,
                        modifier = Modifier.weight(1f),
                    )
                    TvActionPill(
                        label = tvUiTr("Tara", "Scan"),
                        icon = Icons.Filled.Refresh,
                        containerColor = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                        onClick = onRefreshPeers,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (selectedUris.isEmpty()) {
                            tvUiTr("Seçili Dosya Yok", "No Files Selected")
                        } else {
                            tvUiTr("Seçili Dosyalar (${selectedUris.size})", "Selected Files (${selectedUris.size})")
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.primary,
                    )
                    if (selectedUris.isNotEmpty()) {
                        TvActionPill(
                            label = tvUiTr("Temizle", "Clear"),
                            icon = Icons.Filled.Close,
                            containerColor = scheme.errorContainer,
                            contentColor = scheme.onErrorContainer,
                            onClick = onClearSelected,
                        )
                    }
                }

                if (selectedUris.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tvUiTr(
                                "Göndermek için 'Dosya Seç' butonuna basıp Dosya Gezgini'nden dosya seç.",
                                "Press 'Pick Files' to select files from File Explorer.",
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    val previewListState = rememberLazyListState()
                    SheetScrollFadeBox(
                        listState = previewListState,
                        fadeColor = scheme.surfaceContainerLow,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        LazyColumn(
                            state = previewListState,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            itemsIndexed(selectedUris, key = { _, uri -> uri.toString() }) { _, uri ->
                                Box(
                                    modifier = Modifier
                                        .animateItem(
                                            fadeInSpec = motion.defaultEffectsSpec(),
                                            fadeOutSpec = motion.fastEffectsSpec(),
                                            placementSpec = motion.defaultSpatialSpec(),
                                        )
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp),
                                ) {
                                    TvSelectedFilePreviewRow(
                                        uri = uri,
                                        onRemove = { onRemoveSelected(uri) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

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
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.error != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = scheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                    ) {
                        Text(
                            text = state.error.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }

                val stageKey = when {
                    state.stage == Stage.Transferring && state.transfers.isNotEmpty() -> "transfer"
                    state.stage == Stage.Connecting ||
                        (state.stage == Stage.Transferring && state.transfers.isEmpty()) -> "connecting"
                    state.peers.isEmpty() -> "searching"
                    state.peers.size <= 4 -> "grid_${state.peers.size}"
                    else -> "list"
                }

                AnimatedContent(
                    targetState = stageKey,
                    transitionSpec = {
                        (fadeIn(motion.defaultEffectsSpec()) + scaleIn(spring(dampingRatio = 0.74f, stiffness = 360f), initialScale = 0.88f)) togetherWith
                            (fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), targetScale = 0.90f))
                    },
                    modifier = Modifier.weight(1f),
                    label = "tvSendDynamicStage",
                ) { mode ->
                    when (mode) {
                        "searching" -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                LoadingIndicator(
                                    modifier = Modifier.size(148.dp),
                                    color = scheme.primary,
                                )
                                Spacer(Modifier.height(18.dp))
                                Text(
                                    text = tvUiTr("Cihazlar aranıyor…", "Searching devices…"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                )
                            }
                        }

                        "connecting" -> {
                            val activePeer = chosenPeer ?: state.peers.firstOrNull()
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .animateContentSize(animationSpec = motion.defaultSpatialSpec()),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Box(
                                    modifier = Modifier.size(164.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularWavyProgressIndicator(
                                        modifier = Modifier.requiredSize(156.dp),
                                    )
                                    Box(
                                        modifier = Modifier.size(116.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    rotationZ = spinState.value
                                                    shape = badgeShape
                                                    clip = true
                                                }
                                                .background(scheme.primaryContainer),
                                        )
                                        when {
                                            activePeer?.isWatch == true -> TvWatchGlyph(90.dp, scheme.onPrimaryContainer, scheme.primaryContainer)
                                            activePeer?.isTv == true -> TvGlyph(68.dp, scheme.onPrimaryContainer, scheme.primaryContainer)
                                            activePeer?.isDesktop == true -> DesktopGlyph(70.dp, scheme.onPrimaryContainer, scheme.primaryContainer)
                                            else -> PhoneGlyph(82.dp, scheme.onPrimaryContainer, scheme.primaryContainer)
                                        }
                                    }
                                }

                                Spacer(Modifier.height(14.dp))

                                if (!activePeer?.name.isNullOrBlank()) {
                                    Text(
                                        text = activePeer?.name.orEmpty(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                }

                                Text(
                                    text = tvUiTr("Bağlanılıyor…", "Connecting…"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )

                                AnimatedVisibility(
                                    visible = !state.outgoingCode.isNullOrBlank(),
                                    enter = fadeIn(motion.defaultEffectsSpec()) +
                                        expandVertically(
                                            animationSpec = motion.defaultSpatialSpec(),
                                            expandFrom = Alignment.Top,
                                        ),
                                    exit = fadeOut(motion.fastEffectsSpec()) +
                                        shrinkVertically(shrinkTowards = Alignment.Top),
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(top = 14.dp, start = 12.dp, end = 12.dp),
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = scheme.secondaryContainer,
                                        ) {
                                            Text(
                                                text = state.outgoingCode.orEmpty(),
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
                                            text = tvUiTr(
                                                "Karşı cihazdaki kodla eşleştiğini doğrula",
                                                "Verify this code matches the other device",
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }

                                Spacer(Modifier.height(18.dp))

                                TvActionPill(
                                    label = tvUiTr("İptal", "Cancel"),
                                    icon = Icons.Filled.Close,
                                    containerColor = scheme.errorContainer,
                                    contentColor = scheme.onErrorContainer,
                                    onClick = {
                                        chosenPeer = null
                                        onCancelTransfer()
                                    },
                                )
                            }
                        }

                        "transfer" -> {
                            val listState = rememberLazyListState()
                            val doneCount = state.transfers.count { it.finished }
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = if (state.paused) {
                                            tvUiTr("Aktarım Duraklatıldı", "Transfer Paused")
                                        } else {
                                            tvUiTr("Gönderiliyor…", "Sending…")
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.onSurface,
                                    )
                                    Text(
                                        text = "$doneCount / ${state.transfers.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    TvActionPill(
                                        label = if (state.paused) tvUiTr("Devam Et", "Resume") else tvUiTr("Duraklat", "Pause"),
                                        icon = if (state.paused) Icons.Filled.PlayArrow else null,
                                        customGlyph = if (state.paused) null else { c -> TvPauseGlyph(18.dp, c) },
                                        containerColor = scheme.primaryContainer,
                                        contentColor = scheme.onPrimaryContainer,
                                        onClick = onTogglePause,
                                    )
                                    TvActionPill(
                                        label = tvUiTr("İptal", "Cancel"),
                                        icon = Icons.Filled.Close,
                                        containerColor = scheme.errorContainer,
                                        contentColor = scheme.onErrorContainer,
                                        onClick = {
                                            chosenPeer = null
                                            onCancelTransfer()
                                        },
                                    )
                                }
                                SheetScrollFadeBox(
                                    listState = listState,
                                    fadeColor = scheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                ) {
                                    LazyColumn(
                                        state = listState,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    ) {
                                        itemsIndexed(state.transfers, key = { _, item -> item.id }) { _, item ->
                                            Box(
                                                modifier = Modifier
                                                    .animateItem(
                                                        fadeInSpec = motion.defaultEffectsSpec(),
                                                        fadeOutSpec = motion.fastEffectsSpec(),
                                                        placementSpec = motion.defaultSpatialSpec(),
                                                    )
                                                    .fillMaxWidth()
                                                    .padding(bottom = 8.dp),
                                            ) {
                                                TvTransferCard(
                                                    item = item,
                                                    onOpen = {},
                                                    onCancel = { onCancelItem(item.id) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        "grid_1" -> {
                            val p = state.peers.firstOrNull()
                            if (p != null) {
                                TvPeerCard(
                                    peer = p,
                                    horizontal = false,
                                    badgeSize = 112.dp,
                                    badgeShape = badgeShape,
                                    spinState = spinState,
                                    onClick = { selectPeer(p) },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        "grid_2" -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                state.peers.take(2).forEach { p ->
                                    TvPeerCard(
                                        peer = p,
                                        horizontal = true,
                                        badgeSize = 112.dp,
                                        badgeShape = badgeShape,
                                        spinState = spinState,
                                        onClick = { selectPeer(p) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                    )
                                }
                            }
                        }

                        "grid_3" -> {
                            val list = state.peers.take(3)
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    list.take(2).forEach { p ->
                                        TvPeerCard(
                                            peer = p,
                                            horizontal = false,
                                            badgeSize = 62.dp,
                                            badgeShape = badgeShape,
                                            spinState = spinState,
                                            onClick = { selectPeer(p) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight(),
                                        )
                                    }
                                }
                                list.getOrNull(2)?.let { p ->
                                    TvPeerCard(
                                        peer = p,
                                        horizontal = true,
                                        badgeSize = 112.dp,
                                        badgeShape = badgeShape,
                                        spinState = spinState,
                                        onClick = { selectPeer(p) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                    )
                                }
                            }
                        }

                        "grid_4" -> {
                            val list = state.peers.take(4)
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                listOf(list.take(2), list.drop(2)).forEach { rowPeers ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        rowPeers.forEach { p ->
                                            TvPeerCard(
                                                peer = p,
                                                horizontal = false,
                                                badgeSize = 58.dp,
                                                badgeShape = badgeShape,
                                                spinState = spinState,
                                                onClick = { selectPeer(p) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight(),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            val listState = rememberLazyListState()
                            SheetScrollFadeBox(
                                listState = listState,
                                fadeColor = scheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                LazyColumn(
                                    state = listState,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    itemsIndexed(state.peers, key = { _, p -> p.id }) { idx, p ->
                                        val isLastItem = idx == state.peers.lastIndex
                                        TvPeerCard(
                                            peer = p,
                                            horizontal = true,
                                            badgeSize = 54.dp,
                                            badgeShape = badgeShape,
                                            spinState = spinState,
                                            onClick = { selectPeer(p) },
                                            modifier = Modifier
                                                .animateItem(
                                                    fadeInSpec = motion.defaultEffectsSpec(),
                                                    fadeOutSpec = motion.fastEffectsSpec(),
                                                    placementSpec = motion.defaultSpatialSpec(),
                                                )
                                                .fillMaxWidth()
                                                .padding(bottom = 10.dp)
                                                .focusProperties {
                                                    right = FocusRequester.Cancel
                                                    if (isLastItem) down = FocusRequester.Cancel
                                                },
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
}

@Composable
private fun TvPauseGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val barW = w * 0.24f
        val barH = h * 0.68f
        val top = (h - barH) / 2f
        val r = CornerRadius(barW * 0.45f)
        drawRoundRect(color, Offset(w * 0.20f, top), Size(barW, barH), r)
        drawRoundRect(color, Offset(w * 0.56f, top), Size(barW, barH), r)
    }
}

@Composable
private fun TvPeerCard(
    peer: Peer,
    horizontal: Boolean,
    badgeSize: Dp,
    badgeShape: Shape,
    spinState: State<Float>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    TvFocusableCard(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        containerColor = scheme.surfaceContainerHigh,
        focusedContainerColor = scheme.primaryContainer,
        modifier = modifier,
    ) { focused ->
        val tint = if (focused) scheme.onPrimaryContainer else scheme.onSurface
        val glyphTint = if (focused) scheme.onPrimary else scheme.onPrimaryContainer
        val badgeBg = if (focused) scheme.primary else scheme.primaryContainer

        @Composable
        fun PeerGlyph() {
            when {
                peer.isWatch -> TvWatchGlyph(badgeSize * 0.78f, glyphTint, badgeBg)
                peer.isTv -> TvGlyph(badgeSize * 0.58f, glyphTint, badgeBg)
                peer.isDesktop -> DesktopGlyph(badgeSize * 0.60f, glyphTint, badgeBg)
                else -> PhoneGlyph(badgeSize * 0.70f, glyphTint, badgeBg)
            }
        }

        val subtitleText = when {
            peer.isWatch -> "Wear OS"
            peer.isTv -> "Android TV"
            peer.isDesktop -> tvUiTr("Masaüstü PC", "Desktop PC")
            else -> tvUiTr("Göndermek için tıkla", "Click to send")
        }

        if (horizontal) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(Modifier.size(badgeSize), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                rotationZ = spinState.value
                                shape = badgeShape
                                clip = true
                            }
                            .background(badgeBg),
                    )
                    PeerGlyph()
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = peer.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = tint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = tint.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.size(badgeSize), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                rotationZ = spinState.value
                                shape = badgeShape
                                clip = true
                            }
                            .background(badgeBg),
                    )
                    PeerGlyph()
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = peer.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = tint,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelSmall,
                    color = tint.copy(alpha = 0.76f),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun TvWatchGlyph(glyphSize: Dp, color: Color, bg: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val s = size.minDimension
        fun x(v: Float) = v / 512f * s
        fun o(a: Float, b: Float) = Offset(x(a), x(b))

        drawRoundRect(
            color.copy(alpha = 0.85f),
            topLeft = o(378f, 226f),
            size = Size(x(28f), x(60f)),
            cornerRadius = CornerRadius(x(10f)),
        )

        val strap = Brush.verticalGradient(
            0f to color,
            0.6f to color,
            1f to color.copy(alpha = 0.55f),
            startY = x(63f),
            endY = x(449f),
        )
        val top = Path().apply {
            moveTo(x(166f), x(196f))
            cubicTo(x(172f), x(150f), x(186f), x(124f), x(190f), x(100f))
            cubicTo(x(192f), x(78f), x(206f), x(63f), x(232f), x(63f))
            lineTo(x(280f), x(63f))
            cubicTo(x(306f), x(63f), x(320f), x(78f), x(322f), x(100f))
            cubicTo(x(326f), x(124f), x(340f), x(150f), x(346f), x(196f))
            close()
        }
        val bottom = Path().apply {
            moveTo(x(166f), x(316f))
            cubicTo(x(172f), x(362f), x(186f), x(388f), x(190f), x(412f))
            cubicTo(x(192f), x(434f), x(206f), x(449f), x(232f), x(449f))
            lineTo(x(280f), x(449f))
            cubicTo(x(306f), x(449f), x(320f), x(434f), x(322f), x(412f))
            cubicTo(x(326f), x(388f), x(340f), x(362f), x(346f), x(316f))
            close()
        }
        drawPath(top, strap)
        drawPath(bottom, strap)

        val c = o(256f, 256f)
        val r = x(131f)
        val edge = color.copy(alpha = 0.30f).compositeOver(bg)
        drawCircle(
            Brush.radialGradient(0f to bg, 0.6f to bg, 1f to edge, center = c, radius = r),
            radius = r,
            center = c,
        )
        clipPath(Path().apply { addOval(Rect(center = c, radius = r)) }) {
            val g = o(256f, 372f)
            drawCircle(
                Brush.radialGradient(
                    listOf(color.copy(alpha = 0.5f), color.copy(alpha = 0f)),
                    center = g,
                    radius = x(95f),
                ),
                radius = x(95f),
                center = g,
            )
        }

        drawLine(color.copy(alpha = 0.8f), o(262f, 254f), o(324f, 219f), strokeWidth = x(17f), cap = StrokeCap.Round)
        drawLine(color, o(198f, 220f), o(258f, 256f), strokeWidth = x(44f), cap = StrokeCap.Round)
        val m = o(260f, 254f)
        drawCircle(
            Brush.radialGradient(
                listOf(color.copy(alpha = 0.9f), color.copy(alpha = 0f)),
                center = m,
                radius = x(20f),
            ),
            radius = x(20f),
            center = m,
        )
    }
}

@Composable
private fun TvSelectedFilePreviewRow(
    uri: Uri,
    onRemove: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme

    val meta = remember(uri) {
        var name = uri.lastPathSegment ?: "file"
        var size = -1L
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.takeIf { it.isNotBlank() }?.let { name = it }
                    size = c.getLong(1)
                }
            }
        }
        name to size
    }
    val (name, size) = meta
    var thumb by remember(uri) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(uri, name) {
        if (isImageFile(name)) {
            thumb = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use { ins ->
                        val opts = BitmapFactory.Options().apply { inSampleSize = 6 }
                        BitmapFactory.decodeStream(ins, null, opts)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb!!,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    TvFolderGlyph(20.dp, scheme.onPrimaryContainer)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (size > 0L) {
                    Text(
                        text = FileStore.sizeText(size),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            TvActionPill(
                label = tvUiTr("Kaldır", "Remove"),
                icon = Icons.Filled.Close,
                containerColor = scheme.errorContainer,
                contentColor = scheme.onErrorContainer,
                onClick = onRemove,
            )
        }
    }
}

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

    val showShaCard = state.httpsEnabled &&
        state.url?.startsWith("https://", ignoreCase = true) == true &&
        !state.certFingerprint.isNullOrBlank()

    val qrSize by animateDpAsState(
        targetValue = if (showShaCard) 156.dp else 206.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
        label = "tvWebQrSize",
    )

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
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
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Web QR",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    if (state.running && state.remainingSeconds > 0) {
                        val timeText = String.format(Locale.US, "%02d:%02d", state.remainingSeconds / 60, state.remainingSeconds % 60)
                        Surface(shape = CircleShape, color = scheme.primaryContainer) {
                            Text(
                                text = timeText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val qrContent = state.qrUrl ?: state.url
                    if (qrContent != null) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = Color.White,
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(qrSize),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                TvQrCode(
                                    content = qrContent,
                                    size = qrSize - 20.dp,
                                    dotColor = Color(0xFF141218),
                                    finderColor = Color(0xFF1E1B26),
                                )
                            }
                        }

                        Surface(shape = CircleShape, color = scheme.secondaryContainer) {
                            Text(
                                text = state.url.orEmpty(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = scheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }

                        AnimatedVisibility(
                            visible = showShaCard,
                            enter = expandVertically(spring(dampingRatio = 0.78f, stiffness = 380f)) + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = scheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(Icons.Filled.Lock, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(13.dp))
                                        Text(
                                            text = "SHA-256",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = scheme.primary,
                                        )
                                    }
                                    Text(
                                        text = state.certFingerprint.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            lineHeight = 13.sp,
                                        ),
                                        color = scheme.onSurface,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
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
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = tvUiTr("Web QR Ayarları", "Web QR Settings"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                SheetScrollFadeBox(
                    scrollState = scrollState,
                    fadeColor = scheme.surfaceContainerLow,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(scrollState)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        TvStackToggleRow(
                            pos = SegmentPos.Top,
                            title = tvUiTr("Erişim onayı iste", "Require approval"),
                            subtitle = tvUiTr("Kabul etmedikçe dosyalar görünmez", "Files stay hidden until accepted"),
                            checked = state.requireApproval,
                            onToggle = { server.setRequireApproval(!state.requireApproval) },
                        )
                        TvStackToggleRow(
                            pos = SegmentPos.Middle,
                            title = tvUiTr("Tarayıcıdan yüklemeye izin ver", "Allow browser uploads"),
                            subtitle = "Download/K-Share",
                            checked = state.allowUpload,
                            onToggle = { server.setAllowUpload(!state.allowUpload) },
                        )
                        TvStackToggleRow(
                            pos = SegmentPos.Middle,
                            title = tvUiTr("PIN koruması", "PIN protection"),
                            subtitle = if (state.pinEnabled && state.pinCode != null) {
                                "PIN: ${state.pinCode}"
                            } else {
                                tvUiTr("6 haneli şifre", "6-digit code")
                            },
                            checked = state.pinEnabled,
                            highlightSubtitle = state.pinEnabled && state.pinCode != null,
                            onToggle = { server.setPinEnabled(!state.pinEnabled) },
                        )
                        TvStackToggleRow(
                            pos = SegmentPos.Middle,
                            title = tvUiTr("Tek seferlik paylaşım", "One-time share"),
                            subtitle = tvUiTr("İlk indirmeden sonra kapanır", "Auto-stop after first download"),
                            checked = state.oneTime,
                            onToggle = { server.setOneTime(!state.oneTime) },
                        )
                        TvStackToggleRow(
                            pos = SegmentPos.Bottom,
                            title = tvUiTr("HTTPS şifreleme", "HTTPS encryption"),
                            subtitle = tvUiTr("Yerel Wi-Fi trafiğini TLS ile şifreler", "Encrypts local Wi-Fi with TLS"),
                            checked = state.httpsEnabled,
                            modifier = Modifier.padding(bottom = 8.dp),
                            onToggle = { server.setHttpsEnabled(!state.httpsEnabled) },
                        )
                    }
                }
            }
        }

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
                    .padding(16.dp),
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
                                        .padding(16.dp),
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
                                        Icon(Icons.Filled.Lock, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(32.dp))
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
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                ) {
                                    itemsIndexed(state.pendingRequests, key = { _, req -> req.id }) { idx, req ->
                                        val isLastItem = idx == state.pendingRequests.lastIndex
                                        TvFocusableCard(
                                            onClick = { selectedRequestId = req.id },
                                            shape = RoundedCornerShape(20.dp),
                                            containerColor = scheme.surfaceContainerHigh,
                                            focusedContainerColor = scheme.primaryContainer,
                                            modifier = Modifier
                                                .animateItem(
                                                    fadeInSpec = motion.defaultEffectsSpec(),
                                                    fadeOutSpec = motion.fastEffectsSpec(),
                                                    placementSpec = motion.defaultSpatialSpec(),
                                                )
                                                .fillMaxWidth()
                                                .padding(bottom = 8.dp)
                                                .focusProperties {
                                                    right = FocusRequester.Cancel
                                                    if (isLastItem) down = FocusRequester.Cancel
                                                },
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
    onDelete: (() -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val rawProgress = if (item.total > 0L) (item.done.toFloat() / item.total.toFloat()).coerceIn(0f, 1f) else 0f
    val smoothProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 240, easing = LinearEasing),
        label = "tvTransferSmoothProgress",
    )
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
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                            "${FileStore.sizeText(item.done)} / ${FileStore.sizeText(item.total)} · %${(rawProgress * 100).toInt()}"
                        } else {
                            tvUiTr("Aktarılıyor…", "Transferring…")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }

                if (!item.finished && onCancel != null) {
                    TvFocusableCard(
                        onClick = onCancel,
                        shape = CircleShape,
                        containerColor = scheme.errorContainer,
                        focusedContainerColor = scheme.error,
                        modifier = Modifier.size(34.dp),
                    ) { focused ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = tvUiTr("Dosyayı iptal et", "Cancel file"),
                                tint = if (focused) scheme.onError else scheme.onErrorContainer,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                if (item.finished && !item.sending && item.uri != null) {
                    TvActionPill(
                        label = if (isApk) tvUiTr("Kur", "Install") else tvUiTr("Aç", "Open"),
                        icon = Icons.Filled.PlayArrow,
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                        onClick = onOpen,
                    )
                    if (onDelete != null) {
                        TvActionPill(
                            label = tvUiTr("Sil", "Delete"),
                            icon = Icons.Filled.Delete,
                            containerColor = scheme.errorContainer,
                            contentColor = scheme.onErrorContainer,
                            onClick = onDelete,
                        )
                    }
                }
            }

            if (!item.finished) {
                LinearWavyProgressIndicator(
                    progress = { smoothProgress },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
