@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.kshare.core.FileActions
import com.kshare.core.FileStore
import com.kshare.core.IncomingRequest
import com.kshare.core.KShareViewModel
import com.kshare.core.LanListenEndpoint
import com.kshare.core.SavedFile
import com.kshare.core.ShareState
import com.kshare.core.Stage
import com.kshare.core.TransferItem
import java.util.Locale

private enum class TvSection { Receive, Files, Settings }

private fun tvTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

private fun isInstallablePackage(name: String): Boolean {
    val lower = name.lowercase(Locale.ROOT)
    return lower.endsWith(".apk") ||
        lower.endsWith(".apks") ||
        lower.endsWith(".xapk") ||
        lower.endsWith(".apkm")
}

@Composable
fun TvApp(
    vm: KShareViewModel,
    settings: AppSettings,
    isRealTv: Boolean,
    onReady: () -> Unit,
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme

    val state by vm.state.collectAsStateWithLifecycle()
    val lanEndpoint by vm.lanListenEndpoint.collectAsStateWithLifecycle()
    val deviceName by vm.deviceNameFlow.collectAsStateWithLifecycle()
    val files by vm.files.collectAsStateWithLifecycle()
    val parallelEnabled by vm.parallelEnabled.collectAsStateWithLifecycle()

    var section by remember { mutableStateOf(TvSection.Receive) }
    var showUpdateSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onReady()
        vm.startReceiving()
        vm.refreshFiles()
    }

    DisposableEffect(view, settings.keepScreenOn) {
        val prev = view.keepScreenOn
        view.keepScreenOn = settings.keepScreenOn
        onDispose { view.keepScreenOn = prev }
    }

    // Güvenilir cihaz veya otomatik kabul açıksa gelen bağlantıyı kumanda beklemeden onayla
    LaunchedEffect(state.incoming, settings.autoAccept, settings.trustedDevices) {
        val req = state.incoming ?: return@LaunchedEffect
        if (settings.autoAccept || settings.isTrusted(req.deviceId)) {
            vm.accept()
        }
    }

    // Yeni dosya geldiğinde Dosyalar listesini güncelle
    LaunchedEffect(state.received.size) {
        if (state.received.isNotEmpty()) vm.refreshFiles()
    }

    LaunchedEffect(section) {
        if (section == TvSection.Files) vm.refreshFiles()
    }

    val appVersion = remember(ctx) {
        runCatching {
            val info = if (Build.VERSION.SDK_INT >= 33) {
                ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            }
            info.versionName?.trim().orEmpty()
        }.getOrDefault("")
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.background)
            .safeDrawingPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            // Sol D-Pad Navigasyon Sütunu
            TvNavRail(
                selected = section,
                deviceName = deviceName,
                fileCount = files.size,
                isReceiving = state.stage == Stage.Advertising || state.stage == Stage.Transferring,
                onSelect = { section = it },
            )

            // Sağ Ana İçerik Alanı
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                when (section) {
                    TvSection.Receive -> TvReceiveScreen(
                        state = state,
                        deviceName = deviceName,
                        lanEndpoint = lanEndpoint,
                        pairUri = remember(lanEndpoint, deviceName) { vm.buildPairUri() },
                        onRestartReceive = { vm.startReceiving() },
                        onTogglePause = { vm.togglePause() },
                        onCancelTransfer = { vm.cancel() },
                        onOpenFile = { uriStr, name ->
                            val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return@TvReceiveScreen
                            FileActions.openUri(ctx, uri, name)?.let {
                                Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
                            }
                        },
                    )
                    TvSection.Files -> TvFilesScreen(
                        files = files,
                        onRefresh = { vm.refreshFiles() },
                        onOpen = { file ->
                            FileActions.openUri(ctx, file.uri, file.name)?.let {
                                Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
                            }
                        },
                        onDelete = { file -> vm.deleteFile(file) },
                    )
                    TvSection.Settings -> TvSettingsScreen(
                        settings = settings,
                        parallelEnabled = parallelEnabled,
                        isRealTv = isRealTv,
                        appVersion = appVersion,
                        onParallelChange = { vm.setParallelEnabled(it) },
                        onCheckUpdates = { showUpdateSheet = true },
                        onExitTvPreview = { settings.updateForceTvMode(false) },
                    )
                }
            }
        }

        // Gelen Bağlantı Onay Katmanı (Kumanda Odaklı)
        val incoming = state.incoming
        if (incoming != null && !settings.autoAccept && !settings.isTrusted(incoming.deviceId)) {
            TvIncomingOverlay(
                request = incoming,
                onAccept = { vm.accept() },
                onTrustAndAccept = {
                    settings.addTrustedDevice(incoming.deviceId, incoming.name)
                    vm.accept()
                },
                onDecline = { vm.decline() },
            )
        }
    }

    if (showUpdateSheet && appVersion.isNotEmpty()) {
        UpdateSheet(
            currentVersion = appVersion,
            onDismiss = { showUpdateSheet = false },
        )
    }
}

@Composable
private fun TvNavRail(
    selected: TvSection,
    deviceName: String,
    fileCount: Int,
    isReceiving: Boolean,
    onSelect: (TvSection) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { firstFocus.requestFocus() }
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = scheme.surfaceContainerLow,
        modifier = Modifier
            .width(220.dp)
            .fillMaxHeight(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                Text(
                    text = "K-Share TV",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                if (isReceiving) scheme.primary else scheme.outline,
                                CircleShape,
                            ),
                    )
                    Text(
                        text = deviceName,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            TvNavItem(
                label = tvTr("Dosya Al", "Receive"),
                icon = Icons.Filled.Home,
                selected = selected == TvSection.Receive,
                modifier = Modifier.focusRequester(firstFocus),
                onClick = { onSelect(TvSection.Receive) },
            )

            TvNavItem(
                label = if (fileCount > 0) tvTr("Dosyalar ($fileCount)", "Files ($fileCount)") else tvTr("Dosyalar", "Files"),
                icon = Icons.Filled.List,
                selected = selected == TvSection.Files,
                onClick = { onSelect(TvSection.Files) },
            )

            TvNavItem(
                label = tvTr("Ayarlar", "Settings"),
                icon = Icons.Filled.Settings,
                selected = selected == TvSection.Settings,
                onClick = { onSelect(TvSection.Settings) },
            )
        }
    }
}

@Composable
private fun TvNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    TvFocusableCard(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        containerColor = if (selected) scheme.primaryContainer else Color.Transparent,
        focusedContainerColor = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) { focused ->
        val tint = when {
            selected -> scheme.onPrimaryContainer
            focused -> scheme.onSurface
            else -> scheme.onSurfaceVariant
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TvReceiveScreen(
    state: ShareState,
    deviceName: String,
    lanEndpoint: LanListenEndpoint?,
    pairUri: String?,
    onRestartReceive: () -> Unit,
    onTogglePause: () -> Unit,
    onCancelTransfer: () -> Unit,
    onOpenFile: (String, String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // Sol Sütun: Durum + Aktarım Kuyruğu + Son Gelenler
        Column(
            modifier = Modifier
                .weight(1.2f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = scheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = when (state.stage) {
                                Stage.Transferring -> if (state.paused) {
                                    tvTr("Aktarım Duraklatıldı", "Transfer Paused")
                                } else {
                                    tvTr("Dosya Alınıyor…", "Receiving Files…")
                                }
                                Stage.Advertising -> tvTr("Almaya Hazır", "Ready to Receive")
                                Stage.Connecting -> tvTr("Bağlanılıyor…", "Connecting…")
                                Stage.Done -> tvTr("Aktarım Tamamlandı", "Transfer Complete")
                                else -> tvTr("Alıcı Başlatılıyor…", "Starting Receiver…")
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (lanEndpoint != null) {
                                "$deviceName · ${lanEndpoint.ip}:${lanEndpoint.port}"
                            } else {
                                tvTr("$deviceName · Wi-Fi bağlantısı bekleniyor", "$deviceName · Waiting for Wi-Fi")
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    TvActionPill(
                        label = tvTr("Yenile", "Refresh"),
                        icon = Icons.Filled.Refresh,
                        containerColor = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                        onClick = onRestartReceive,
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

            if (state.stage == Stage.Transferring) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvActionPill(
                        label = if (state.paused) tvTr("Devam Et", "Resume") else tvTr("Duraklat", "Pause"),
                        icon = Icons.Filled.PlayArrow,
                        containerColor = scheme.primaryContainer,
                        contentColor = scheme.onPrimaryContainer,
                        onClick = onTogglePause,
                    )
                    TvActionPill(
                        label = tvTr("İptal Et", "Cancel"),
                        icon = Icons.Filled.Close,
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                        onClick = onCancelTransfer,
                    )
                }
            }

            // Aktif veya Tamamlanan Transfer Listesi
            if (state.transfers.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.transfers, key = { it.id }) { item ->
                        TvTransferCard(
                            item = item,
                            onOpen = {
                                val uri = item.uri
                                if (uri != null) onOpenFile(uri, item.name)
                            },
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = scheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(34.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = tvTr(
                                "Telefonundan K-Share ile gönder veya sağdaki QR kodu okut",
                                "Send from K-Share on your phone or scan the QR code on the right",
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = scheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = tvTr(
                                "AES-256-GCM şifreli doğrudan LAN aktarımı · APK dosyaları gelince tek tıkla kurulur",
                                "AES-256-GCM encrypted direct LAN transfer · Incoming APKs can be installed in one click",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        // Sağ Sütun: Doğrudan Native Eşleşme QR Kartı (HTTP'siz kshare://pair)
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
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = tvTr("Hızlı Eşleşme (QR)", "Quick Pair (QR)"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = tvTr(
                        "Telefon kamerasıyla okut · K-Share doğrudan TV'ye bağlanır",
                        "Scan with phone camera · K-Share connects directly to this TV",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))

                if (pairUri != null) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = Color.White,
                        shadowElevation = 6.dp,
                        modifier = Modifier.size(236.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TvQrCode(
                                content = pairUri,
                                size = 208.dp,
                                dotColor = Color(0xFF141218),
                                finderColor = Color(0xFF1E1B26),
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier.size(220.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            LoadingIndicator(Modifier.size(44.dp))
                            Text(
                                text = tvTr("Yerel ağ bekleniyor…", "Waiting for local Wi-Fi…"),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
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
private fun TvTransferCard(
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
                            "${FileStore.sizeText(item.total.coerceAtLeast(item.done))} · ${tvTr("Tamamlandı", "Completed")}"
                        } else if (item.total > 0L) {
                            "${FileStore.sizeText(item.done)} / ${FileStore.sizeText(item.total)} (%${(progress * 100).toInt()})"
                        } else {
                            tvTr("Aktarılıyor…", "Transferring…")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }

                if (item.finished && item.uri != null) {
                    TvActionPill(
                        label = if (isApk) tvTr("Kur", "Install") else tvTr("Aç", "Open"),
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

@Composable
private fun TvFilesScreen(
    files: List<SavedFile>,
    onRefresh: () -> Unit,
    onOpen: (SavedFile) -> Unit,
    onDelete: (SavedFile) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = tvTr("Alınan Dosyalar", "Received Files"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Text(
                    text = "Download/K-Share",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            TvActionPill(
                label = tvTr("Yenile", "Refresh"),
                icon = Icons.Filled.Refresh,
                containerColor = scheme.secondaryContainer,
                contentColor = scheme.onSecondaryContainer,
                onClick = onRefresh,
            )
        }

        if (files.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = scheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = tvTr("Henüz alınan dosya yok.", "No received files yet."),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(files, key = { it.uri.toString() }) { file ->
                    val isApk = isInstallablePackage(file.name)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = scheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = file.name,
                                    style = MaterialTheme.typography.titleMedium,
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

                            TvActionPill(
                                label = if (isApk) tvTr("Kur", "Install") else tvTr("Aç", "Open"),
                                icon = Icons.Filled.PlayArrow,
                                containerColor = scheme.primaryContainer,
                                contentColor = scheme.onPrimaryContainer,
                                onClick = { onOpen(file) },
                            )

                            TvActionPill(
                                label = tvTr("Sil", "Delete"),
                                icon = Icons.Filled.Delete,
                                containerColor = scheme.errorContainer,
                                contentColor = scheme.onErrorContainer,
                                onClick = { onDelete(file) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvSettingsScreen(
    settings: AppSettings,
    parallelEnabled: Boolean,
    isRealTv: Boolean,
    appVersion: String,
    onParallelChange: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    onExitTvPreview: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var autoUpdate by remember { mutableStateOf(UpdatePrefs.isAutoCheckEnabled(ctx)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = tvTr("TV Ayarları", "TV Settings"),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
        )

        TvToggleRow(
            title = tvTr("Gelen dosyaları otomatik kabul et", "Auto-accept incoming files"),
            subtitle = tvTr("Kumandayla onay sormadan doğrudan indirir", "Accept transfers without remote confirmation"),
            checked = settings.autoAccept,
            onToggle = { settings.updateAutoAccept(!settings.autoAccept) },
        )

        TvToggleRow(
            title = tvTr("Paralel LAN aktarımı", "Parallel LAN transfers"),
            subtitle = tvTr("3 TCP akışı ile maksimum Wi-Fi hızı", "Maximum Wi-Fi speed with 3 TCP streams"),
            checked = parallelEnabled,
            onToggle = { onParallelChange(!parallelEnabled) },
        )

        TvToggleRow(
            title = tvTr("Ekranı açık tut", "Keep screen on"),
            subtitle = tvTr("Aktarım beklerken TV ekran koruyucusunu engeller", "Prevents screensaver while waiting for transfers"),
            checked = settings.keepScreenOn,
            onToggle = { settings.updateKeepScreenOn(!settings.keepScreenOn) },
        )

        TvToggleRow(
            title = tvTr("Otomatik güncelleme kontrolü", "Automatic update checks"),
            subtitle = tvTr("Günde bir kez yeni sürüm olup olmadığını kontrol eder", "Checks once a day for new GitHub releases"),
            checked = autoUpdate,
            onToggle = {
                val next = !autoUpdate
                autoUpdate = next
                UpdatePrefs.setAutoCheckEnabled(ctx, next)
            },
        )

        TvFocusableCard(
            onClick = onCheckUpdates,
            shape = RoundedCornerShape(20.dp),
            containerColor = scheme.surfaceContainerLow,
            focusedContainerColor = scheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = tvTr("Güncellemeleri Kontrol Et", "Check for Updates"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    if (appVersion.isNotEmpty()) {
                        Text(
                            text = "v$appVersion",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                Icon(Icons.Filled.Refresh, contentDescription = null, tint = scheme.primary)
            }
        }

        if (!isRealTv) {
            Spacer(Modifier.height(6.dp))
            TvFocusableCard(
                onClick = onExitTvPreview,
                shape = RoundedCornerShape(20.dp),
                containerColor = scheme.primaryContainer,
                focusedContainerColor = scheme.primary,
                modifier = Modifier.fillMaxWidth(),
            ) { focused ->
                val tint = if (focused) scheme.onPrimary else scheme.onPrimaryContainer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Filled.Phone, contentDescription = null, tint = tint)
                    Column {
                        Text(
                            text = tvTr("Telefon Moduna Dön", "Return to Phone Mode"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = tint,
                        )
                        Text(
                            text = tvTr("TV arayüzü önizlemesinden çık", "Exit TV UI preview mode"),
                            style = MaterialTheme.typography.bodySmall,
                            color = tint.copy(alpha = 0.85f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    TvFocusableCard(
        onClick = onToggle,
        shape = RoundedCornerShape(20.dp),
        containerColor = scheme.surfaceContainerLow,
        focusedContainerColor = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}

@Composable
private fun TvIncomingOverlay(
    request: IncomingRequest,
    onAccept: () -> Unit,
    onTrustAndAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val acceptFocus = remember { FocusRequester() }

    LaunchedEffect(request.endpointId) {
        runCatching { acceptFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = scheme.surfaceContainerHigh,
            tonalElevation = 8.dp,
            modifier = Modifier.width(460.dp),
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = tvTr("Gelen Aktarım İsteği", "Incoming Transfer Request"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Text(
                    text = request.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.primary,
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = scheme.surfaceContainerHighest,
                ) {
                    Text(
                        text = request.code,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 6.sp,
                        ),
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                    )
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TvActionPill(
                        label = tvTr("Reddet", "Decline"),
                        icon = Icons.Filled.Close,
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                        onClick = onDecline,
                        modifier = Modifier.weight(1f),
                    )
                    TvActionPill(
                        label = tvTr("Kabul Et", "Accept"),
                        icon = Icons.Filled.Check,
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                        onClick = onAccept,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(acceptFocus),
                    )
                }

                TvActionPill(
                    label = tvTr("Bu Cihaza Güven ve Kabul Et", "Trust Device & Accept"),
                    icon = Icons.Filled.Lock,
                    containerColor = scheme.secondaryContainer,
                    contentColor = scheme.onSecondaryContainer,
                    onClick = onTrustAndAccept,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun TvActionPill(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TvFocusableCard(
        onClick = onClick,
        shape = CircleShape,
        containerColor = containerColor,
        focusedContainerColor = containerColor,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TvFocusableCard(
    onClick: () -> Unit,
    shape: Shape,
    containerColor: Color,
    focusedContainerColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable (focused: Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.03f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 420f),
        label = "tvFocusScale",
    )
    val bg by animateColorAsState(
        targetValue = if (focused) focusedContainerColor else containerColor,
        label = "tvFocusBg",
    )

    Surface(
        shape = shape,
        color = bg,
        border = if (focused) BorderStroke(2.5.dp, scheme.primary) else null,
        tonalElevation = if (focused) 6.dp else 0.dp,
        modifier = modifier
            .scale(scale)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick),
    ) {
        content(focused)
    }
}

@Composable
private fun TvQrCode(
    content: String,
    size: Dp,
    dotColor: Color,
    finderColor: Color,
    modifier: Modifier = Modifier,
) {
    val matrix = remember(content) { encodeTvQrMatrix(content) }
    Canvas(modifier = modifier.size(size)) {
        val m = matrix ?: return@Canvas
        val n = m.width
        val cell = this.size.minDimension / n.toFloat()

        fun isFinder(x: Int, y: Int): Boolean =
            (x < 7 && y < 7) || (x >= n - 7 && y < 7) || (x < 7 && y >= n - 7)

        val dotSize = cell * 0.84f
        val dotOffset = (cell - dotSize) / 2f
        val dotRadius = CornerRadius(cell * 0.36f, cell * 0.36f)

        for (y in 0 until n) {
            for (x in 0 until n) {
                if (isFinder(x, y)) continue
                if (m.get(x, y)) {
                    drawRoundRect(
                        color = dotColor,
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
                color = finderColor,
                topLeft = Offset(left + cell * 0.5f, top + cell * 0.5f),
                size = Size(cell * 6f, cell * 6f),
                cornerRadius = CornerRadius(cell * 1.85f, cell * 1.85f),
                style = Stroke(width = cell),
            )
            drawRoundRect(
                color = dotColor,
                topLeft = Offset(left + cell * 2f, top + cell * 2f),
                size = Size(cell * 3f, cell * 3f),
                cornerRadius = CornerRadius(cell * 1.0f, cell * 1.0f),
            )
        }

        drawFinder(0, 0)
        drawFinder(n - 7, 0)
        drawFinder(0, n - 7)
    }
}

private fun encodeTvQrMatrix(text: String): BitMatrix? = runCatching {
    val hints = mapOf(
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to 0,
        EncodeHintType.CHARACTER_SET to "UTF-8",
    )
    QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
}.getOrNull()
