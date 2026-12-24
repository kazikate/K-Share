@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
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
    val motion = MaterialTheme.motionScheme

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
    var webQrMode by remember { mutableStateOf(false) }
    var showUpdateSheet by remember { mutableStateOf(false) }
    var showNameSheet by remember { mutableStateOf(false) }
    var showPrivilegeSheet by remember { mutableStateOf(false) }

    // Çıkış animasyonu sırasında içeriğin kaybolmaması için son gelen isteği tut
    var lastIncoming by remember { mutableStateOf<IncomingRequest?>(null) }
    val showIncomingOverlay = state.incoming != null &&
        !settings.autoAccept &&
        !settings.isTrusted(state.incoming!!.deviceId)
    LaunchedEffect(state.incoming) {
        if (state.incoming != null) lastIncoming = state.incoming
    }

    val permissionsGranted = remember(section) { KSharePermissions.granted(ctx) }
    val pendingInstall by PackageInstallBus.pending.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        onReady()
        vm.refreshFiles()
    }

    LaunchedEffect(section, webQrMode) {
        if (webQrMode) return@LaunchedEffect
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
        AnimatedContent(
            targetState = webQrMode,
            transitionSpec = {
                val slideSpec = spring<IntOffset>(dampingRatio = 0.78f, stiffness = 360f)
                if (targetState) {
                    (slideInHorizontally(slideSpec) { it / 3 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
                        (slideOutHorizontally(slideSpec) { -it / 3 } + fadeOut(motion.fastEffectsSpec()))
                } else {
                    (slideInHorizontally(slideSpec) { -it / 3 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
                        (slideOutHorizontally(slideSpec) { it / 3 } + fadeOut(motion.fastEffectsSpec()))
                }
            },
            label = "tvWebQrModeSwitch",
        ) { isWebQr ->
            if (isWebQr) {
                TvWebQrScreen(
                    server = webServer,
                    uris = selectedUris,
                    onBack = { webQrMode = false },
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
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

                    AnimatedContent(
                        targetState = section,
                        transitionSpec = {
                            val slideSpec = spring<IntOffset>(dampingRatio = 0.80f, stiffness = 400f)
                            (slideInVertically(slideSpec) { it / 10 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
                                (slideOutVertically(slideSpec) { -it / 10 } + fadeOut(motion.fastEffectsSpec()))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        label = "tvSectionSwitch",
                    ) { activeSection ->
                        when (activeSection) {
                            TvSection.Receive -> TvReceiveScreen(
                                state = state,
                                recentFiles = files.take(6),
                                deviceName = deviceName,
                                lanEndpoint = lanEndpoint,
                                pairUri = remember(lanEndpoint, deviceName) { vm.buildPairUri() },
                                onRestartReceive = { vm.startReceiving() },
                                onOpenWebShare = { webQrMode = true },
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
                                onOpenWebShare = { webQrMode = true },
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
                                onCheckUpdates = { showUpdateSheet = true },
                                onExitTvPreview = { settings.updateForceTvMode(false) },
                            )
                        }
                    }
                }
            }
        }

        // Gelen Bağlantı Onay Katmanı (M3 Expressive Animasyonlu)
        AnimatedVisibility(
            visible = showIncomingOverlay && lastIncoming != null,
            enter = fadeIn(motion.defaultEffectsSpec()) +
                scaleIn(spring(dampingRatio = 0.72f, stiffness = 380f), initialScale = 0.88f),
            exit = fadeOut(motion.fastEffectsSpec()) +
                scaleOut(motion.fastSpatialSpec(), targetScale = 0.92f),
        ) {
            lastIncoming?.let { req ->
                TvIncomingOverlay(
                    request = req,
                    onAccept = { vm.accept() },
                    onTrustAndAccept = {
                        settings.addTrustedDevice(req.deviceId, req.name)
                        vm.accept()
                    },
                    onDecline = { vm.decline() },
                )
            }
        }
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
            .width(210.dp)
            .fillMaxHeight(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text(
                    text = "K-Share TV",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.height(3.dp))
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
                selected = selected == TvSection.Receive,
                modifier = Modifier.focusRequester(firstFocus),
                glyph = { color -> TvReceiveGlyph(20.dp, color) },
                onClick = { onSelect(TvSection.Receive) },
            )

            TvNavItem(
                label = if (selectedCount > 0) tvUiTr("Gönder ($selectedCount)", "Send ($selectedCount)") else tvUiTr("Gönder", "Send"),
                selected = selected == TvSection.Send,
                glyph = { color -> TvSendGlyph(20.dp, color) },
                onClick = { onSelect(TvSection.Send) },
            )

            TvNavItem(
                label = tvUiTr("Dosyalar", "File Explorer"),
                selected = selected == TvSection.Files,
                glyph = { color -> TvFolderGlyph(20.dp, color) },
                onClick = { onSelect(TvSection.Files) },
            )

            TvNavItem(
                label = tvUiTr("İstatistikler", "Statistics"),
                selected = selected == TvSection.Stats,
                glyph = { color -> StatsBarGlyph(20.dp, color) },
                onClick = { onSelect(TvSection.Stats) },
            )

            TvNavItem(
                label = tvUiTr("Ayarlar", "Settings"),
                selected = selected == TvSection.Settings,
                glyph = { color -> Icon(Icons.Filled.Settings, contentDescription = null, tint = color, modifier = Modifier.size(20.dp)) },
                onClick = { onSelect(TvSection.Settings) },
            )
        }
    }
}

@Composable
private fun TvNavItem(
    label: String,
    selected: Boolean,
    glyph: @Composable (Color) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    TvFocusableCard(
        onClick = onClick,
        shape = CircleShape,
        containerColor = if (selected) scheme.primaryContainer else Color.Transparent,
        focusedContainerColor = if (selected) scheme.primary else scheme.primaryContainer.copy(alpha = 0.72f),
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
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            glyph(tint)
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
                modifier = Modifier.padding(26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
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

                Spacer(Modifier.height(2.dp))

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
    customGlyph: (@Composable (Color) -> Unit)? = null,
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
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (customGlyph != null) {
                customGlyph(contentColor)
                Spacer(Modifier.width(7.dp))
            } else if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(7.dp))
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
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
                thumbContent = {
                    Icon(
                        imageVector = if (checked) Icons.Filled.Check else Icons.Filled.Close,
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize),
                    )
                },
            )
        }
    }
}

/**
 * Dinamik temaya uyumlu, köşeli taşma (square ripple) yapmayan M3 Expressive D-Pad kartı.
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
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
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
        border = if (focused) BorderStroke(2.5.dp, borderColor) else null,
        tonalElevation = if (focused) 6.dp else 0.dp,
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick),
    ) {
        content(focused)
    }
}

// ---------- M3 Expressive Özel Vektör İkonlar ----------

@Composable
internal fun TvReceiveGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.11f
        val st = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.14f), Offset(w * 0.5f, h * 0.62f), strokeWidth = sw, cap = StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(w * 0.28f, h * 0.44f)
            lineTo(w * 0.5f, h * 0.65f)
            lineTo(w * 0.72f, h * 0.44f)
        }
        drawPath(arrow, color, style = st)
        val tray = Path().apply {
            moveTo(w * 0.16f, h * 0.64f)
            lineTo(w * 0.16f, h * 0.80f)
            lineTo(w * 0.84f, h * 0.80f)
            lineTo(w * 0.84f, h * 0.64f)
        }
        drawPath(tray, color, style = st)
    }
}

@Composable
internal fun TvSendGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.11f
        val st = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.66f), Offset(w * 0.5f, h * 0.18f), strokeWidth = sw, cap = StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(w * 0.28f, h * 0.36f)
            lineTo(w * 0.5f, h * 0.15f)
            lineTo(w * 0.72f, h * 0.36f)
        }
        drawPath(arrow, color, style = st)
        val tray = Path().apply {
            moveTo(w * 0.16f, h * 0.64f)
            lineTo(w * 0.16f, h * 0.80f)
            lineTo(w * 0.84f, h * 0.80f)
            lineTo(w * 0.84f, h * 0.64f)
        }
        drawPath(tray, color, style = st)
    }
}

@Composable
internal fun TvFolderGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.10f
        val p = Path().apply {
            moveTo(w * 0.12f, h * 0.24f)
            lineTo(w * 0.42f, h * 0.24f)
            lineTo(w * 0.50f, h * 0.34f)
            lineTo(w * 0.88f, h * 0.34f)
            lineTo(w * 0.88f, h * 0.80f)
            lineTo(w * 0.12f, h * 0.80f)
            close()
        }
        drawPath(p, color, style = Stroke(width = sw, join = StrokeJoin.Round))
    }
}

@Composable
internal fun TvWatchGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.095f
        // Üst ve alt kayışlar
        drawRoundRect(
            color = color.copy(alpha = 0.7f),
            topLeft = Offset(w * 0.34f, h * 0.06f),
            size = Size(w * 0.32f, h * 0.18f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
        )
        drawRoundRect(
            color = color.copy(alpha = 0.7f),
            topLeft = Offset(w * 0.34f, h * 0.76f),
            size = Size(w * 0.32f, h * 0.18f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
        )
        // Yuvarlak saat gövdesi
        drawCircle(
            color = color,
            radius = w * 0.30f,
            center = Offset(w * 0.5f, h * 0.5f),
            style = Stroke(width = sw),
        )
        // Akrep / yelkovan
        drawLine(color, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.5f, h * 0.36f), strokeWidth = sw * 0.85f, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.62f, h * 0.54f), strokeWidth = sw * 0.85f, cap = StrokeCap.Round)
    }
}

@Composable
internal fun TvPhoneGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.095f
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.24f, h * 0.08f),
            size = Size(w * 0.52f, h * 0.84f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = Stroke(width = sw),
        )
        drawLine(
            color = color,
            start = Offset(w * 0.42f, h * 0.80f),
            end = Offset(w * 0.58f, h * 0.80f),
            strokeWidth = sw,
            cap = StrokeCap.Round,
        )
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
