@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalComposeUiApi::class)

package com.kshare.phone

import android.app.Activity
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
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
import java.io.File
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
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
    var viewingMedia by remember { mutableStateOf<Pair<List<TvMediaItem>, Int>?>(null) }
    var lastMedia by remember { mutableStateOf<Pair<List<TvMediaItem>, Int>?>(null) }
    var showNameDialog by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }
    var showPrivilegeSheet by remember { mutableStateOf(false) }
    var restoreFocusTarget by remember { mutableStateOf<FocusRequester?>(null) }

    // Onay pop-up'ı kapandığında sol menüyü açmadan Yenile butonuna dönmek için
    val receiveRefreshFocus = remember { FocusRequester() }

    // Nearby Wi-Fi / Bluetooth / Konum çalışma zamanı izinleri
    var permissionsGranted by remember { mutableStateOf(KSharePermissions.granted(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissionsGranted = KSharePermissions.granted(ctx) }

    LaunchedEffect(section) {
        permissionsGranted = KSharePermissions.granted(ctx)
    }

    // Tab bar'dan sağa geçerken daralma süresince odağın geri sekmesini engelleyen kilit
    val contentFocus = remember { FocusRequester() }
    var blockRailReentry by remember { mutableStateOf(false) }
    var lastRightFromRailMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(blockRailReentry) {
        if (blockRailReentry) {
            delay(380L)
            blockRailReentry = false
        }
    }

    LaunchedEffect(viewingMedia) {
        if (viewingMedia != null) lastMedia = viewingMedia
    }

    var lastIncoming by remember { mutableStateOf<IncomingRequest?>(null) }
    val showIncomingOverlay = state.incoming != null &&
        !settings.autoAccept &&
        !settings.isTrusted(state.incoming!!.deviceId)
    LaunchedEffect(state.incoming) {
        if (state.incoming != null) lastIncoming = state.incoming
    }

    val pendingInstall by PackageInstallBus.pending.collectAsStateWithLifecycle()
    var lastInstallReq by remember { mutableStateOf<InstallRequest?>(null) }
    LaunchedEffect(pendingInstall) {
        if (pendingInstall != null) lastInstallReq = pendingInstall
    }

    val overlayBlocksFocus = showIncomingOverlay ||
        viewingMedia != null ||
        showNameDialog ||
        pendingInstall != null ||
        showExitDialog

    var hadOverlay by remember { mutableStateOf(false) }
    LaunchedEffect(overlayBlocksFocus) {
        if (overlayBlocksFocus) {
            hadOverlay = true
        } else if (hadOverlay) {
            hadOverlay = false
            val target = restoreFocusTarget
            if (target != null) {
                delay(50)
                runCatching { target.requestFocus() }
                restoreFocusTarget = null
            }
        }
    }

    fun openFileSmart(uri: Uri, name: String, siblings: List<Pair<Uri, String>> = listOf(uri to name)) {
        when {
            ApkBundleInstaller.isPackage(name) -> {
                scope.launch {
                    val err = ApkBundleInstaller.installUri(ctx, uri, name)
                    if (err != null) {
                        val file = if (uri.scheme == "file") uri.path?.let(::File) else null
                        PackageInstallBus.pending.value = InstallRequest(
                            uri = uri,
                            file = file,
                            displayName = name,
                            forcedMode = AppSettings.INSTALLER_KSHARE,
                        )
                    }
                }
            }
            isImageFile(name) || isVideoFile(name) -> {
                val mediaList = siblings.mapNotNull { (u, n) ->
                    when {
                        isImageFile(n) -> TvMediaItem(u, n, isVideo = false)
                        isVideoFile(n) -> TvMediaItem(u, n, isVideo = true)
                        else -> null
                    }
                }.ifEmpty { listOf(TvMediaItem(uri, name, isVideo = isVideoFile(name))) }
                val idx = mediaList.indexOfFirst { it.uri == uri }.coerceAtLeast(0)
                viewingMedia = mediaList to idx
            }
            else -> {
                FileActions.openUri(ctx, uri, name)?.let {
                    Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun deleteFileSmart(uri: Uri) {
        val deleted = runCatching {
            if (uri.scheme == "file") {
                uri.path?.let { File(it).delete() } == true
            } else {
                ctx.contentResolver.delete(uri, null, null) > 0
            }
        }.getOrDefault(false)
        if (deleted) {
            vm.refreshFiles()
            Toast.makeText(ctx, tvUiTr("Dosya silindi", "File deleted"), Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(ctx, tvUiTr("Dosya silinemedi", "Could not delete file"), Toast.LENGTH_SHORT).show()
        }
    }

    BackHandler(enabled = webQrMode && !overlayBlocksFocus) {
        webQrMode = false
    }

    BackHandler(enabled = !webQrMode && !overlayBlocksFocus) {
        if (section != TvSection.Receive) {
            section = TvSection.Receive
        } else {
            showExitDialog = true
        }
    }

    LaunchedEffect(Unit) {
        onReady()
        vm.refreshFiles()
        if (!permissionsGranted) {
            permLauncher.launch(KSharePermissions.required())
        }
    }

    LaunchedEffect(section, webQrMode, permissionsGranted) {
        if (webQrMode) return@LaunchedEffect
        when (section) {
            TvSection.Receive -> {
                if (permissionsGranted &&
                    vm.state.value.stage != Stage.Transferring &&
                    vm.state.value.stage != Stage.Advertising
                ) {
                    vm.startReceiving()
                }
            }
            TvSection.Send -> {
                if (permissionsGranted &&
                    vm.state.value.stage != Stage.Transferring &&
                    vm.state.value.stage != Stage.Connecting
                ) {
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

    val pkgInfo = remember(ctx) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            }
        }.getOrNull()
    }
    val appVersion = pkgInfo?.versionName?.trim().orEmpty()
    val appVersionCode = pkgInfo?.longVersionCode ?: 0L

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.background)
            .safeDrawingPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (overlayBlocksFocus) {
                        Modifier.focusProperties { canFocus = false }
                    } else {
                        Modifier
                    },
                ),
        ) {
            AnimatedContent(
                targetState = webQrMode,
                transitionSpec = {
                    val slideSpec = motion.defaultSpatialSpec<IntOffset>()
                    val transform = if (targetState) {
                        (slideInHorizontally(slideSpec) { it / 3 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
                            (slideOutHorizontally(slideSpec) { -it / 3 } + fadeOut(motion.fastEffectsSpec()))
                    } else {
                        (slideInHorizontally(slideSpec) { -it / 3 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
                            (slideOutHorizontally(slideSpec) { it / 3 } + fadeOut(motion.fastEffectsSpec()))
                    }
                    transform.using(null)
                },
                label = "tvWebQrModeSwitch",
            ) { isWebQr ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (isWebQr != webQrMode) Modifier.focusProperties { canFocus = false }
                            else Modifier,
                        ),
                ) {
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
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            TvNavRail(
                                selected = section,
                                deviceName = deviceName,
                                selectedCount = selectedUris.size,
                                isActive = state.stage == Stage.Advertising ||
                                    state.stage == Stage.Discovering ||
                                    state.stage == Stage.Transferring,
                                blockReentry = blockRailReentry,
                                onNavigateRight = {
                                    lastRightFromRailMs = SystemClock.uptimeMillis()
                                    val moved = focusManager.moveFocus(FocusDirection.Right) ||
                                        runCatching {
                                            contentFocus.requestFocus()
                                            true
                                        }.getOrDefault(false)
                                    if (moved) {
                                        blockRailReentry = true
                                    }
                                    moved
                                },
                                onRailFocusLost = {
                                    if (SystemClock.uptimeMillis() - lastRightFromRailMs < 250L) {
                                        blockRailReentry = true
                                    }
                                },
                                onSelect = { section = it },
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .focusRequester(contentFocus)
                                    .focusGroup()
                                    .onPreviewKeyEvent { ev ->
                                        if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionLeft && blockRailReentry) {
                                            blockRailReentry = false
                                        }
                                        false
                                    },
                            ) {
                                AnimatedContent(
                                    targetState = section,
                                    transitionSpec = {
                                        val slideSpec = motion.defaultSpatialSpec<IntOffset>()
                                        ((slideInVertically(slideSpec) { it / 10 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
                                            (slideOutVertically(slideSpec) { -it / 10 } + fadeOut(motion.fastEffectsSpec())))
                                            .using(null)
                                    },
                                    contentAlignment = Alignment.TopEnd,
                                    modifier = Modifier.fillMaxSize(),
                                    label = "tvSectionSwitch",
                                ) { activeSection ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(
                                                if (activeSection != section) Modifier.focusProperties { canFocus = false }
                                                else Modifier,
                                            ),
                                    ) {
                                        when (activeSection) {
                                            TvSection.Receive -> TvReceiveScreen(
                                                state = state,
                                                recentFiles = files.take(6),
                                                deviceName = deviceName,
                                                lanEndpoint = lanEndpoint,
                                                pairUri = remember(lanEndpoint, deviceName) { vm.buildPairUri() },
                                                refreshFocusRequester = receiveRefreshFocus,
                                                onRestartReceive = {
                                                    if (!permissionsGranted) {
                                                        permLauncher.launch(KSharePermissions.required())
                                                    } else {
                                                        vm.startReceiving()
                                                    }
                                                },
                                                onOpenWebShare = { webQrMode = true },
                                                onTogglePause = { vm.togglePause() },
                                                onCancelTransfer = { vm.cancel() },
                                                onOpenFile = { uri, name ->
                                                    openFileSmart(uri, name, files.map { it.uri to it.name })
                                                },
                                                onDeleteFile = ::deleteFileSmart,
                                            )
                                            TvSection.Send -> TvSendScreen(
                                                state = state,
                                                selectedUris = selectedUris,
                                                onRefreshPeers = {
                                                    if (!permissionsGranted) {
                                                        permLauncher.launch(KSharePermissions.required())
                                                    } else {
                                                        vm.startSending()
                                                    }
                                                },
                                                onPickFromExplorer = { section = TvSection.Files },
                                                onRemoveSelected = { vm.remove(it) },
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
                                                onRememberFocus = { restoreFocusTarget = it },
                                                onOpenFile = ::openFileSmart,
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
                                                appVersionCode = appVersionCode,
                                                onParallelChange = { vm.setParallelEnabled(it) },
                                                onRememberFocus = { restoreFocusTarget = it },
                                                onEditName = { showNameDialog = true },
                                                onOpenPrivilegeSheet = { showPrivilegeSheet = true },
                                                onExitTvPreview = { settings.updateForceTvMode(false) },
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

        // Gelen Bağlantı Onay Pop-up'ı
        AnimatedVisibility(
            visible = showIncomingOverlay && lastIncoming != null,
            enter = fadeIn(motion.defaultEffectsSpec()),
            exit = fadeOut(motion.fastEffectsSpec()),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f)),
            )
        }
        AnimatedVisibility(
            visible = showIncomingOverlay && lastIncoming != null,
            enter = fadeIn(motion.defaultEffectsSpec()) +
                scaleIn(motion.defaultSpatialSpec(), initialScale = 0.88f),
            exit = fadeOut(motion.fastEffectsSpec()) +
                scaleOut(motion.fastSpatialSpec(), targetScale = 0.92f),
            modifier = Modifier.align(Alignment.Center),
        ) {
            lastIncoming?.let { req ->
                TvIncomingCard(
                    request = req,
                    onAccept = {
                        if (section == TvSection.Receive) restoreFocusTarget = receiveRefreshFocus
                        vm.accept()
                    },
                    onTrustAndAccept = {
                        if (section == TvSection.Receive) restoreFocusTarget = receiveRefreshFocus
                        settings.addTrustedDevice(req.deviceId, req.name)
                        vm.accept()
                    },
                    onDecline = {
                        if (section == TvSection.Receive) restoreFocusTarget = receiveRefreshFocus
                        vm.decline()
                    },
                )
            }
        }

        // Cihaz Adı Değiştirme Pop-up'ı
        AnimatedVisibility(
            visible = showNameDialog,
            enter = fadeIn(motion.defaultEffectsSpec()),
            exit = fadeOut(motion.fastEffectsSpec()),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f)),
            )
        }
        AnimatedVisibility(
            visible = showNameDialog,
            enter = fadeIn(motion.defaultEffectsSpec()) +
                scaleIn(motion.defaultSpatialSpec(), initialScale = 0.88f),
            exit = fadeOut(motion.fastEffectsSpec()) +
                scaleOut(motion.fastSpatialSpec(), targetScale = 0.92f),
            modifier = Modifier.align(Alignment.Center),
        ) {
            TvNameDialogCard(
                current = deviceName,
                onSave = {
                    vm.setDeviceName(it)
                    showNameDialog = false
                },
                onReset = {
                    vm.resetDeviceName()
                    showNameDialog = false
                },
                onDismiss = { showNameDialog = false },
            )
        }

        // Paket Yükleyici Pop-up'ı
        AnimatedVisibility(
            visible = pendingInstall != null && lastInstallReq != null,
            enter = fadeIn(motion.defaultEffectsSpec()),
            exit = fadeOut(motion.fastEffectsSpec()),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f)),
            )
        }
        AnimatedVisibility(
            visible = pendingInstall != null && lastInstallReq != null,
            enter = fadeIn(motion.defaultEffectsSpec()) +
                scaleIn(motion.defaultSpatialSpec(), initialScale = 0.88f),
            exit = fadeOut(motion.fastEffectsSpec()) +
                scaleOut(motion.fastSpatialSpec(), targetScale = 0.92f),
            modifier = Modifier.align(Alignment.Center),
        ) {
            lastInstallReq?.let { req ->
                TvPackageInstallCard(
                    req = req,
                    settings = settings,
                    onDismiss = { PackageInstallBus.pending.value = null },
                )
            }
        }

        // Uygulamadan Çıkış Onay Pop-up'ı
        AnimatedVisibility(
            visible = showExitDialog,
            enter = fadeIn(motion.defaultEffectsSpec()),
            exit = fadeOut(motion.fastEffectsSpec()),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f)),
            )
        }
        AnimatedVisibility(
            visible = showExitDialog,
            enter = fadeIn(motion.defaultEffectsSpec()) +
                scaleIn(motion.defaultSpatialSpec(), initialScale = 0.88f),
            exit = fadeOut(motion.fastEffectsSpec()) +
                scaleOut(motion.fastSpatialSpec(), targetScale = 0.92f),
            modifier = Modifier.align(Alignment.Center),
        ) {
            TvExitDialogCard(
                onCancel = { showExitDialog = false },
                onConfirmExit = {
                    showExitDialog = false
                    (ctx as? Activity)?.finish()
                },
            )
        }

        // Tam Ekran TV Medya Oynatıcı
        AnimatedVisibility(
            visible = viewingMedia != null && lastMedia != null,
            enter = fadeIn(motion.defaultEffectsSpec()) +
                scaleIn(motion.defaultSpatialSpec(), initialScale = 0.92f),
            exit = fadeOut(motion.fastEffectsSpec()) +
                scaleOut(motion.fastSpatialSpec(), targetScale = 0.92f),
        ) {
            lastMedia?.let { (mediaList, startIndex) ->
                TvMediaViewerOverlay(
                    items = mediaList,
                    initialIndex = startIndex,
                    onShare = { uri ->
                        viewingMedia = null
                        vm.setSelected(listOf(uri))
                        section = TvSection.Send
                    },
                    onDismiss = { viewingMedia = null },
                )
            }
        }
    }

    if (showPrivilegeSheet) {
        PrivilegeAccessSheet(
            settings = settings,
            onDismiss = { showPrivilegeSheet = false },
        )
    }
}

@Composable
private fun TvExitDialogCard(
    onCancel: () -> Unit,
    onConfirmExit: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val cancelFocus = remember { FocusRequester() }
    val exitFocus = remember { FocusRequester() }

    BackHandler(onBack = onCancel)

    LaunchedEffect(Unit) {
        runCatching { cancelFocus.requestFocus() }
    }

    Surface(
        shape = RoundedCornerShape(30.dp),
        color = scheme.surfaceContainerHigh,
        tonalElevation = 8.dp,
        modifier = Modifier.width(440.dp),
    ) {
        Column(
            modifier = Modifier.padding(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(scheme.errorContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = scheme.onErrorContainer,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text = tvUiTr("K-Share'den Çıkılsın mı?", "Exit K-Share?"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = tvUiTr(
                    "Uygulamadan çıkmak istediğinize emin misiniz?",
                    "Are you sure you want to exit the app?",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TvActionPill(
                    label = tvUiTr("İptal", "Cancel"),
                    icon = Icons.Filled.Close,
                    containerColor = scheme.secondaryContainer,
                    contentColor = scheme.onSecondaryContainer,
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(cancelFocus)
                        .focusProperties {
                            up = FocusRequester.Cancel
                            down = FocusRequester.Cancel
                            left = FocusRequester.Cancel
                            right = exitFocus
                        },
                )
                TvActionPill(
                    label = tvUiTr("Çık", "Exit"),
                    icon = Icons.Filled.Check,
                    containerColor = scheme.error,
                    contentColor = scheme.onError,
                    onClick = onConfirmExit,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(exitFocus)
                        .focusProperties {
                            up = FocusRequester.Cancel
                            down = FocusRequester.Cancel
                            left = cancelFocus
                            right = FocusRequester.Cancel
                        },
                )
            }
        }
    }
}

@Composable
private fun TvNavRail(
    selected: TvSection,
    deviceName: String,
    selectedCount: Int,
    isActive: Boolean,
    blockReentry: Boolean,
    onNavigateRight: () -> Boolean,
    onRailFocusLost: () -> Unit,
    onSelect: (TvSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val navFocuses = remember { List(5) { FocusRequester() } }
    var railFocused by remember { mutableStateOf(false) }

    val railWidth by animateDpAsState(
        targetValue = if (railFocused) 206.dp else 76.dp,
        animationSpec = motion.defaultSpatialSpec(),
        label = "tvRailWidth",
    )
    val labelAlpha by animateFloatAsState(
        targetValue = if (railFocused) 1f else 0f,
        animationSpec = motion.fastEffectsSpec(),
        label = "tvRailLabelAlpha",
    )

    val spinTransition = rememberInfiniteTransition(label = "tvRailLogoSpin")
    val spinState = spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 22_000, easing = LinearEasing)),
        label = "spin",
    )
    val badgeShape = remember { SettingsPolygonShape(settingsBadgePolygon) }
    val logoContainerColor by animateColorAsState(
        targetValue = if (isActive) scheme.primaryContainer else scheme.surfaceContainerHighest,
        animationSpec = motion.defaultEffectsSpec(),
        label = "railLogoBg",
    )
    val logoContentColor by animateColorAsState(
        targetValue = if (isActive) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        animationSpec = motion.defaultEffectsSpec(),
        label = "railLogoFg",
    )

    LaunchedEffect(Unit) {
        runCatching { navFocuses[0].requestFocus() }
    }

    fun navEdgeMod(index: Int): Modifier = Modifier
        .focusRequester(navFocuses[index])
        .focusProperties {
            canFocus = !blockReentry
            left = FocusRequester.Cancel
            up = if (index == 0) FocusRequester.Cancel else navFocuses[index - 1]
            down = if (index == navFocuses.lastIndex) FocusRequester.Cancel else navFocuses[index + 1]
        }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = scheme.surfaceContainerLow,
        modifier = modifier
            .width(railWidth)
            .fillMaxHeight()
            .clipToBounds()
            .onPreviewKeyEvent { ev ->
                if (railFocused && ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionRight) {
                    onNavigateRight()
                } else {
                    false
                }
            }
            .onFocusChanged { st ->
                val hadFocus = railFocused
                railFocused = st.hasFocus
                if (hadFocus && !st.hasFocus) {
                    onRailFocusLost()
                }
            }
            .focusGroup(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, top = 4.dp, bottom = 4.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
            ) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                rotationZ = spinState.value
                                shape = badgeShape
                                clip = true
                            }
                            .background(logoContainerColor),
                    )
                    LogoGlyph(24.dp, logoContentColor)
                }
                Column(
                    modifier = Modifier
                        .padding(start = 10.dp)
                        .graphicsLayer { alpha = labelAlpha },
                ) {
                    Text(
                        text = "K-Share",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                    Text(
                        text = deviceName,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isActive) scheme.primary else scheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            TvNavItem(
                label = tvUiTr("Al", "Receive"),
                labelAlpha = labelAlpha,
                selected = selected == TvSection.Receive,
                modifier = navEdgeMod(0),
                glyph = { color -> TvReceiveGlyph(20.dp, color) },
                onClick = { onSelect(TvSection.Receive) },
            )

            TvNavItem(
                label = if (selectedCount > 0) tvUiTr("Gönder ($selectedCount)", "Send ($selectedCount)") else tvUiTr("Gönder", "Send"),
                labelAlpha = labelAlpha,
                selected = selected == TvSection.Send,
                modifier = navEdgeMod(1),
                glyph = { color -> TvSendGlyph(20.dp, color) },
                onClick = { onSelect(TvSection.Send) },
            )

            TvNavItem(
                label = tvUiTr("Dosyalar", "Files"),
                labelAlpha = labelAlpha,
                selected = selected == TvSection.Files,
                modifier = navEdgeMod(2),
                glyph = { color -> TvFolderGlyph(20.dp, color) },
                onClick = { onSelect(TvSection.Files) },
            )

            TvNavItem(
                label = tvUiTr("İstatistikler", "Stats"),
                labelAlpha = labelAlpha,
                selected = selected == TvSection.Stats,
                modifier = navEdgeMod(3),
                glyph = { color -> StatsBarGlyph(20.dp, color) },
                onClick = { onSelect(TvSection.Stats) },
            )

            TvNavItem(
                label = tvUiTr("Ayarlar", "Settings"),
                labelAlpha = labelAlpha,
                selected = selected == TvSection.Settings,
                modifier = navEdgeMod(4),
                glyph = { color -> Icon(Icons.Filled.Settings, contentDescription = null, tint = color, modifier = Modifier.size(20.dp)) },
                onClick = { onSelect(TvSection.Settings) },
            )
        }
    }
}

@Composable
private fun TvNavItem(
    label: String,
    labelAlpha: Float,
    selected: Boolean,
    glyph: @Composable (Color) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    TvFocusableCard(
        onClick = onClick,
        shape = CircleShape,
        containerColor = if (selected) scheme.primaryContainer else Color.Transparent,
        focusedContainerColor = if (selected) scheme.primary else scheme.primaryContainer.copy(alpha = 0.72f),
        modifier = modifier.fillMaxWidth(),
    ) { focused ->
        val tint by animateColorAsState(
            targetValue = when {
                focused && selected -> scheme.onPrimary
                focused -> scheme.onPrimaryContainer
                selected -> scheme.onPrimaryContainer
                else -> scheme.onSurfaceVariant
            },
            animationSpec = motion.fastEffectsSpec(),
            label = "navTint",
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, top = 12.dp, bottom = 12.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            glyph(tint)
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium,
                color = tint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .padding(start = 14.dp)
                    .graphicsLayer { alpha = labelAlpha },
            )
        }
    }
}

@Composable
internal fun TvNameDialogCard(
    current: String,
    onSave: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var text by remember(current) { mutableStateOf(current) }
    var fieldFocused by remember { mutableStateOf(false) }

    val fieldFocus = remember { FocusRequester() }
    val resetFocus = remember { FocusRequester() }
    val cancelFocus = remember { FocusRequester() }
    val saveFocus = remember { FocusRequester() }

    BackHandler(onBack = onDismiss)

    LaunchedEffect(Unit) {
        runCatching { saveFocus.requestFocus() }
    }

    Surface(
        shape = RoundedCornerShape(30.dp),
        color = scheme.surfaceContainerHigh,
        tonalElevation = 8.dp,
        modifier = Modifier.width(480.dp),
    ) {
        Column(
            modifier = Modifier.padding(26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = null,
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.settings_device_name),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.device_name_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(32) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(fieldFocus)
                    .onFocusChanged { fieldFocused = it.isFocused }
                    .animatedTvFocusRing(
                        shape = RoundedCornerShape(20.dp),
                        focused = fieldFocused,
                        ringColor = scheme.primary,
                        gapColor = scheme.surfaceContainerHigh,
                    )
                    .focusProperties {
                        up = FocusRequester.Cancel
                        down = saveFocus
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TvActionPill(
                    label = stringResource(R.string.action_reset),
                    icon = Icons.Filled.Refresh,
                    containerColor = scheme.surfaceContainerHighest,
                    contentColor = scheme.onSurface,
                    onClick = onReset,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(resetFocus)
                        .focusProperties {
                            up = fieldFocus
                            down = FocusRequester.Cancel
                            left = FocusRequester.Cancel
                            right = cancelFocus
                        },
                )
                TvActionPill(
                    label = stringResource(R.string.action_cancel),
                    icon = Icons.Filled.Close,
                    containerColor = scheme.secondaryContainer,
                    contentColor = scheme.onSecondaryContainer,
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(cancelFocus)
                        .focusProperties {
                            up = fieldFocus
                            down = FocusRequester.Cancel
                            left = resetFocus
                            right = saveFocus
                        },
                )
                TvActionPill(
                    label = stringResource(R.string.action_save),
                    icon = Icons.Filled.Check,
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                    onClick = { onSave(text) },
                    modifier = Modifier
                        .weight(1.1f)
                        .focusRequester(saveFocus)
                        .focusProperties {
                            up = fieldFocus
                            down = FocusRequester.Cancel
                            left = cancelFocus
                            right = FocusRequester.Cancel
                        },
                )
            }
        }
    }
}

@Composable
internal fun TvIncomingCard(
    request: IncomingRequest,
    onAccept: () -> Unit,
    onTrustAndAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val declineFocus = remember { FocusRequester() }
    val acceptFocus = remember { FocusRequester() }
    val trustFocus = remember { FocusRequester() }

    LaunchedEffect(request.endpointId) {
        runCatching { acceptFocus.requestFocus() }
    }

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
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(declineFocus)
                        .focusProperties {
                            left = FocusRequester.Cancel
                            up = FocusRequester.Cancel
                            right = acceptFocus
                            down = trustFocus
                        },
                )
                TvActionPill(
                    label = tvUiTr("Kabul Et", "Accept"),
                    icon = Icons.Filled.Check,
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                    onClick = onAccept,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(acceptFocus)
                        .focusProperties {
                            left = declineFocus
                            up = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                            down = trustFocus
                        },
                )
            }

            TvActionPill(
                label = tvUiTr("Bu Cihaza Güven ve Kabul Et", "Trust Device & Accept"),
                icon = Icons.Filled.Lock,
                containerColor = scheme.secondaryContainer,
                contentColor = scheme.onSecondaryContainer,
                onClick = onTrustAndAccept,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(trustFocus)
                    .focusProperties {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                        down = FocusRequester.Cancel
                        up = acceptFocus
                    },
            )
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
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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
internal fun TvStackToggleRow(
    pos: SegmentPos,
    title: String,
    subtitle: String,
    checked: Boolean,
    highlightSubtitle: Boolean = false,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme

    val topR by animateDpAsState(
        targetValue = if (checked || pos == SegmentPos.Single || pos == SegmentPos.Top) 24.dp else 6.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "tvStackTopR",
    )
    val botR by animateDpAsState(
        targetValue = if (checked || pos == SegmentPos.Single || pos == SegmentPos.Bottom) 24.dp else 6.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "tvStackBotR",
    )
    val shape = RoundedCornerShape(
        topStart = topR.coerceAtLeast(0.dp),
        topEnd = topR.coerceAtLeast(0.dp),
        bottomStart = botR.coerceAtLeast(0.dp),
        bottomEnd = botR.coerceAtLeast(0.dp),
    )

    TvFocusableCard(
        onClick = onToggle,
        shape = shape,
        containerColor = scheme.surfaceContainerLow,
        focusedContainerColor = scheme.primaryContainer.copy(alpha = 0.48f),
        modifier = modifier.fillMaxWidth(),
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
                    color = if (highlightSubtitle) scheme.primary else scheme.onSurfaceVariant,
                    fontWeight = if (highlightSubtitle) FontWeight.Bold else FontWeight.Normal,
                    letterSpacing = if (highlightSubtitle) 1.5.sp else 0.sp,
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

@Composable
internal fun Modifier.animatedTvFocusRing(
    shape: Shape,
    focused: Boolean,
    ringColor: Color,
    gapColor: Color,
): Modifier {
    val motion = MaterialTheme.motionScheme
    val ringAlpha by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = motion.fastEffectsSpec(),
        label = "animatedFocusRingAlpha",
    )
    return tvFocusRing(
        shape = shape,
        focused = focused,
        ringColor = ringColor,
        gapColor = gapColor,
        ringAlpha = ringAlpha,
    )
}

internal fun Modifier.tvFocusRing(
    shape: Shape,
    focused: Boolean,
    ringColor: Color,
    gapColor: Color,
    ringAlpha: Float = if (focused) 1f else 0f,
): Modifier = this
    .zIndex(if (focused) 1f else 0f)
    .drawWithContent {
        drawContent()
        if (ringAlpha <= 0.01f) return@drawWithContent

        val strokeW = 2.5.dp.toPx()
        val gapW = 1.75.dp.toPx()
        val outerInset = strokeW / 2f
        val gapInset = strokeW + gapW / 2f

        if (shape is CornerBasedShape) {
            val maxR = minOf(size.width, size.height) / 2f
            val tl = shape.topStart.toPx(size, this).coerceAtMost(maxR)
            val tr = shape.topEnd.toPx(size, this).coerceAtMost(maxR)
            val br = shape.bottomEnd.toPx(size, this).coerceAtMost(maxR)
            val bl = shape.bottomStart.toPx(size, this).coerceAtMost(maxR)

            fun concentricPath(inset: Float): Path = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = inset,
                        top = inset,
                        right = (size.width - inset).coerceAtLeast(inset),
                        bottom = (size.height - inset).coerceAtLeast(inset),
                        topLeftCornerRadius = CornerRadius((tl - inset).coerceAtLeast(0f)),
                        topRightCornerRadius = CornerRadius((tr - inset).coerceAtLeast(0f)),
                        bottomRightCornerRadius = CornerRadius((br - inset).coerceAtLeast(0f)),
                        bottomLeftCornerRadius = CornerRadius((bl - inset).coerceAtLeast(0f)),
                    ),
                )
            }

            drawPath(
                path = concentricPath(gapInset),
                color = gapColor.copy(alpha = ringAlpha * 0.92f),
                style = Stroke(width = gapW),
            )
            drawPath(
                path = concentricPath(outerInset),
                color = ringColor.copy(alpha = ringAlpha),
                style = Stroke(width = strokeW),
            )
        } else {
            val outline = shape.createOutline(size, layoutDirection, this)
            drawOutline(
                outline = outline,
                color = ringColor.copy(alpha = ringAlpha),
                style = Stroke(width = strokeW),
            )
        }
    }

@Composable
internal fun TvFocusableCard(
    onClick: () -> Unit,
    shape: Shape,
    containerColor: Color,
    focusedContainerColor: Color,
    modifier: Modifier = Modifier,
    onFocusState: ((Boolean) -> Unit)? = null,
    content: @Composable (focused: Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    var focused by remember { mutableStateOf(false) }

    val focusScale by animateFloatAsState(
        targetValue = if (focused) 1.016f else 1f,
        animationSpec = motion.defaultSpatialSpec(),
        label = "tvFocusScale",
    )
    val bg by animateColorAsState(
        targetValue = if (focused) focusedContainerColor else containerColor,
        animationSpec = motion.defaultEffectsSpec(),
        label = "tvFocusBg",
    )
    val ringAlpha by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = motion.defaultEffectsSpec(),
        label = "tvFocusRingAlpha",
    )
    val ringColor = when (focusedContainerColor) {
        scheme.error, scheme.errorContainer -> scheme.error
        scheme.tertiary, scheme.tertiaryContainer -> scheme.tertiary
        else -> scheme.primary
    }

    Surface(
        shape = shape,
        color = bg,
        tonalElevation = 0.dp,
        modifier = modifier
            .graphicsLayer {
                scaleX = focusScale
                scaleY = focusScale
            }
            .tvFocusRing(
                shape = shape,
                focused = focused,
                ringColor = ringColor,
                gapColor = scheme.background,
                ringAlpha = ringAlpha,
            )
            .onFocusChanged {
                focused = it.isFocused
                onFocusState?.invoke(it.isFocused)
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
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
        drawRoundRect(
            color = color.copy(alpha = 0.65f),
            topLeft = Offset(w * 0.34f, h * 0.05f),
            size = Size(w * 0.32f, h * 0.16f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
        )
        drawRoundRect(
            color = color.copy(alpha = 0.65f),
            topLeft = Offset(w * 0.34f, h * 0.79f),
            size = Size(w * 0.32f, h * 0.16f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
        )
        drawCircle(
            color = color,
            radius = w * 0.31f,
            center = Offset(w * 0.5f, h * 0.5f),
            style = Stroke(width = sw),
        )
        drawLine(color, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.5f, h * 0.35f), strokeWidth = sw * 0.85f, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.63f, h * 0.55f), strokeWidth = sw * 0.85f, cap = StrokeCap.Round)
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
    Spacer(
        modifier = modifier
            .size(size)
            .drawWithCache {
                val m = matrix
                if (m == null) {
                    onDrawBehind {}
                } else {
                    val n = m.width
                    val cell = this.size.minDimension / n.toFloat()

                    fun isFinder(x: Int, y: Int): Boolean =
                        (x < 7 && y < 7) || (x >= n - 7 && y < 7) || (x < 7 && y >= n - 7)

                    val dotSize = cell * 0.84f
                    val dotOffset = (cell - dotSize) / 2f
                    val dotR = CornerRadius(cell * 0.36f, cell * 0.36f)

                    val dotsPath = Path()
                    for (y in 0 until n) {
                        for (x in 0 until n) {
                            if (isFinder(x, y)) continue
                            if (m.get(x, y)) {
                                val left = x * cell + dotOffset
                                val top = y * cell + dotOffset
                                dotsPath.addRoundRect(
                                    RoundRect(left, top, left + dotSize, top + dotSize, dotR),
                                )
                            }
                        }
                    }

                    val finderStrokePath = Path()
                    val finderFillPath = Path()
                    val outerR = CornerRadius(cell * 1.85f, cell * 1.85f)
                    val innerR = CornerRadius(cell * 1.0f, cell * 1.0f)

                    fun addFinder(fx: Int, fy: Int) {
                        val left = fx * cell
                        val top = fy * cell
                        finderStrokePath.addRoundRect(
                            RoundRect(
                                left + cell * 0.5f,
                                top + cell * 0.5f,
                                left + cell * 6.5f,
                                top + cell * 6.5f,
                                outerR,
                            ),
                        )
                        finderFillPath.addRoundRect(
                            RoundRect(
                                left + cell * 2f,
                                top + cell * 2f,
                                left + cell * 5f,
                                top + cell * 5f,
                                innerR,
                            ),
                        )
                    }

                    addFinder(0, 0)
                    addFinder(n - 7, 0)
                    addFinder(0, n - 7)

                    val finderStroke = Stroke(width = cell)
                    onDrawBehind {
                        drawPath(dotsPath, color = dotColor)
                        drawPath(finderStrokePath, color = finderColor, style = finderStroke)
                        drawPath(finderFillPath, color = dotColor)
                    }
                }
            },
    )
}

private fun encodeTvQrMatrix(text: String): BitMatrix? = runCatching {
    val hints = mapOf(
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to 0,
        EncodeHintType.CHARACTER_SET to "UTF-8",
    )
    QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
}.getOrNull()
