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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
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
import com.kshare.core.IncomingRequest
import com.kshare.core.KSharePermissions
import com.kshare.core.KShareViewModel
import com.kshare.core.LocalWebServer
import com.kshare.core.Stage
import java.util.Locale

internal enum class TvSection { Receive, Send, Files, Stats, Settings }

internal fun tvUiTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

internal fun isInstallablePackage(name: String): Boolean {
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
    val selectedUris by vm.selected.collectAsStateWithLifecycle()
    val lanEndpoint by vm.lanListenEndpoint.collectAsStateWithLifecycle()
    val deviceName by vm.deviceNameFlow.collectAsStateWithLifecycle()
    val files by vm.files.collectAsStateWithLifecycle()
    val parallelEnabled by vm.parallelEnabled.collectAsStateWithLifecycle()

    val statsStore = remember { TransferStatsStore(ctx.applicationContext) }
    val webServer = remember { LocalWebServer(ctx.applicationContext) }
    DisposableEffect(Unit) {
        onDispose { webServer.stop() }
    }

    TrackTransferStats(state = state, settings = settings, store = statsStore)

    var section by remember { mutableStateOf(TvSection.Receive) }
    var showWebShare by remember { mutableStateOf(false) }
    var showUpdateSheet by remember { mutableStateOf(false) }
    var showNameSheet by remember { mutableStateOf(false) }
    var showPrivilegeSheet by remember { mutableStateOf(false) }

    val permissionsGranted = remember(section) { KSharePermissions.granted(ctx) }
    val pendingInstall by PackageInstallBus.pending.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        onReady()
        vm.refreshFiles()
    }

    // Sekmeye göre motoru otomatik Alıcı veya Gönderici moduna geçir
    LaunchedEffect(section) {
        when (section) {
            TvSection.Receive -> {
                if (vm.state.value.stage != Stage.Transferring && vm.state.value.stage != Stage.Advertising) {
                    vm.startReceiving()
                }
            }
            TvSection.Send -> {
                if (vm.state.value.stage != Stage.Transferring && vm.state.value.stage != Stage.Connecting) {
                    vm.startSending()
                }
            }
            TvSection.Files -> vm.refreshFiles()
            else -> Unit
        }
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

    LaunchedEffect(state.received.size) {
        if (state.received.isNotEmpty()) vm.refreshFiles()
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
            horizontalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            TvNavRail(
                selected = section,
                deviceName = deviceName,
                selectedCount = selectedUris.size,
                isActive = state.stage == Stage.Advertising ||
                    state.stage == Stage.Discovering ||
                    state.stage == Stage.Transferring,
                onSelect = { section = it },
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                when (section) {
                    TvSection.Receive -> TvReceiveScreen(
                        state = state,
                        recentFiles = files.take(6),
                        deviceName = deviceName,
                        lanEndpoint = lanEndpoint,
                        pairUri = remember(lanEndpoint, deviceName) { vm.buildPairUri() },
                        onRestartReceive = { vm.startReceiving() },
                        onOpenWebShare = { showWebShare = true },
                        onTogglePause = { vm.togglePause() },
                        onCancelTransfer = { vm.cancel() },
                        onOpenFile = { uri, name ->
                            FileActions.openUri(ctx, uri, name)?.let {
                                Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
                            }
                        },
                    )
                    TvSection.Send -> TvSendScreen(
                        state = state,
                        selectedUris = selectedUris,
                        onRefreshPeers = { vm.startSending() },
                        onPickFromExplorer = { section = TvSection.Files },
                        onClearSelected = { vm.clearSelected() },
                        onSendToPeer = { peer -> vm.sendTo(peer) },
                        onOpenWebShare = { showWebShare = true },
                        onTogglePause = { vm.togglePause() },
                        onCancelTransfer = { vm.cancel() },
                    )
                    TvSection.Files -> TvFileExplorerScreen(
                        selectedUris = selectedUris,
                        onToggleSelect = { vm.toggle(it) },
                        onSendSelected = { uris ->
                            vm.setSelected(uris)
                            section = TvSection.Send
                        },
                        onOpenFile = { uri, name ->
                            FileActions.openUri(ctx, uri, name)?.let {
                                Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
                            }
                        },
                    )
                    TvSection.Stats -> TvStatsScreen(
                        store = statsStore,
                        statsEnabled = settings.statsEnabled,
                        onEnableStats = { settings.updateStatsEnabled(true) },
                    )
                    TvSection.Settings -> TvSettingsScreen(
                        settings = settings,
                        deviceName = deviceName,
                        parallelEnabled = parallelEnabled,
                        permissionsGranted = permissionsGranted,
                        isRealTv = isRealTv,
                        appVersion = appVersion,
                        onParallelChange = { vm.setParallelEnabled(it) },
                        onEditName = { showNameSheet = true },
                        onOpenPrivilegeSheet = { showPrivilegeSheet = true },
                        onOpenStats = { section = TvSection.Stats },
                        onCheckUpdates = { showUpdateSheet = true },
                        onExitTvPreview = { settings.updateForceTvMode(false) },
                    )
                }
            }
        }

        // Gelen Bağlantı Onay Katmanı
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

    if (showWebShare) {
        WebShareSheet(
            server = webServer,
            uris = selectedUris,
            onDismiss = { showWebShare = false },
        )
    }

    if (showUpdateSheet && appVersion.isNotEmpty()) {
        UpdateSheet(
            currentVersion = appVersion,
            onDismiss = { showUpdateSheet = false },
        )
    }

    if (showNameSheet) {
        NameSheet(
            current = deviceName,
            onSave = {
                vm.setDeviceName(it)
                showNameSheet = false
            },
            onReset = {
                vm.resetDeviceName()
                showNameSheet = false
            },
            onDismiss = { showNameSheet = false },
        )
    }

    if (showPrivilegeSheet) {
        PrivilegeAccessSheet(
            settings = settings,
            onDismiss = { showPrivilegeSheet = false },
        )
    }

    pendingInstall?.let { req ->
        PackageInstallSheet(
            req = req,
            settings = settings,
            onDismiss = { PackageInstallBus.pending.value = null },
        )
    }
}

@Composable
private fun TvNavRail(
    selected: TvSection,
    deviceName: String,
    selectedCount: Int,
    isActive: Boolean,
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
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
                                if (isActive) scheme.primary else scheme.outline,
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

            Spacer(Modifier.height(4.dp))

            TvNavItem(
                label = tvUiTr("Al", "Receive"),
                icon = Icons.Filled.Home,
                selected = selected == TvSection.Receive,
                modifier = Modifier.focusRequester(firstFocus),
                onClick = { onSelect(TvSection.Receive) },
            )

            TvNavItem(
                label = if (selectedCount > 0) tvUiTr("Gönder ($selectedCount)", "Send ($selectedCount)") else tvUiTr("Gönder", "Send"),
                icon = Icons.AutoMirrored.Filled.Send,
                selected = selected == TvSection.Send,
                onClick = { onSelect(TvSection.Send) },
            )

            TvNavItem(
                label = tvUiTr("Dosya Gezgini", "File Explorer"),
                icon = Icons.Filled.List,
                selected = selected == TvSection.Files,
                onClick = { onSelect(TvSection.Files) },
            )

            TvNavItem(
                label = tvUiTr("İstatistikler", "Statistics"),
                icon = Icons.Filled.Info,
                selected = selected == TvSection.Stats,
                onClick = { onSelect(TvSection.Stats) },
            )

            TvNavItem(
                label = tvUiTr("Ayarlar", "Settings"),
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
        focusedContainerColor = if (selected) scheme.primary else scheme.primaryContainer.copy(alpha = 0.65f),
        modifier = modifier.fillMaxWidth(),
    ) { focused ->
        val tint = when {
            focused && selected -> scheme.onPrimary
            focused -> scheme.onPrimaryContainer
            selected -> scheme.onPrimaryContainer
            else -> scheme.onSurfaceVariant
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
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
internal fun TvIncomingOverlay(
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
            .background(Color.Black.copy(alpha = 0.74f)),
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
                    text = tvUiTr("Gelen Aktarım İsteği", "Incoming Transfer Request"),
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
                        label = tvUiTr("Reddet", "Decline"),
                        icon = Icons.Filled.Close,
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                        onClick = onDecline,
                        modifier = Modifier.weight(1f),
                    )
                    TvActionPill(
                        label = tvUiTr("Kabul Et", "Accept"),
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
                    label = tvUiTr("Bu Cihaza Güven ve Kabul Et", "Trust Device & Accept"),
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
internal fun TvActionPill(
    label: String,
    icon: ImageVector? = null,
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
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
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
internal fun TvToggleRow(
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
        focusedContainerColor = scheme.primaryContainer.copy(alpha = 0.45f),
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

/**
 * Dinamik temaya göre renk değiştiren D-Pad odak (focus) kartı.
 */
@Composable
internal fun TvFocusableCard(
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
        targetValue = if (focused) 1.025f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 420f),
        label = "tvFocusScale",
    )
    val bg by animateColorAsState(
        targetValue = if (focused) focusedContainerColor else containerColor,
        label = "tvFocusBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) scheme.primary else Color.Transparent,
        label = "tvFocusBorder",
    )

    Surface(
        shape = shape,
        color = bg,
        border = if (focused) BorderStroke(3.dp, borderColor) else null,
        tonalElevation = if (focused) 8.dp else 0.dp,
        shadowElevation = if (focused) 6.dp else 0.dp,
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
internal fun TvQrCode(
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
