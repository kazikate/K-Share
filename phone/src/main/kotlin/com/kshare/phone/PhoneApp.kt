@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.kshare.phone

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kshare.core.FileActions
import com.kshare.core.FileStore
import com.kshare.core.IncomingRequest
import com.kshare.core.KSharePermissions
import com.kshare.core.KShareViewModel
import com.kshare.core.LocalWebServer
import com.kshare.core.Peer
import com.kshare.core.ShareState
import com.kshare.core.Stage
import com.kshare.core.Tab
import com.kshare.core.TransferItem
import com.kshare.core.WifiHelper
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class TransferSegPos { Single, Top, Middle, Bottom }

private val SheetEnterEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val SheetExitEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

private fun homeTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

private fun allRequiredPermissions(): Array<String> {
    val base = KSharePermissions.required().toMutableList()
    if (Build.VERSION.SDK_INT >= 33) {
        base += Manifest.permission.POST_NOTIFICATIONS
    }
    return base.distinct().toTypedArray()
}

@Composable
fun PhoneApp(vm: KShareViewModel, settings: AppSettings, onReady: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val state by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val rawTab by vm.tab.collectAsStateWithLifecycle()
    val tab = if (rawTab == Tab.Files) Tab.Send else rawTab
    val deviceName by vm.deviceNameFlow.collectAsStateWithLifecycle()
    val hazeState = remember { HazeState() }

    val historyStore = remember { TransferHistoryStore(ctx.applicationContext) }
    val statsStore = remember { TransferStatsStore(ctx.applicationContext) }
    val webServer = remember { LocalWebServer(ctx.applicationContext) }
    val webState by webServer.state.collectAsStateWithLifecycle()
    DisposableEffect(Unit) {
        onDispose { webServer.stop() }
    }

    TrackTransferStats(state = state, settings = settings, store = statsStore)

    LaunchedEffect(Unit) {
        delay(1_500)
        withContext(Dispatchers.IO) {
            KShareCacheManager.pruneOldTempFiles(ctx.applicationContext)
        }
    }

    LaunchedEffect(state.transfers, state.stage) {
        state.transfers.forEach { t ->
            if (t.finished) historyStore.record(t)
        }
    }

    LaunchedEffect(webState.received) {
        webState.received.forEach { item ->
            historyStore.recordWebReceived(item)
        }
    }

    LaunchedEffect(Unit) { onReady() }
    LaunchedEffect(rawTab) {
        if (rawTab == Tab.Files) vm.setTab(Tab.Send)
    }

    var showName by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showFilePicker by remember { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }
    var showWebShare by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var joinQrUrl by remember { mutableStateOf<String?>(null) }
    var showTextShare by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var fabMenuOpen by remember { mutableStateOf(false) }

    var pendingPeer by remember { mutableStateOf<Peer?>(null) }
    var pendingWebShare by remember { mutableStateOf(false) }

    var chosen by remember { mutableStateOf<Peer?>(null) }
    var timedOut by remember { mutableStateOf(false) }
    var searchKey by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }

    fun restartSearch() {
        chosen = null
        vm.startSending()
        searchKey++
    }

    fun closeAllOverlays() {
        showSettings = false
        showFilePicker = false
        showAppPicker = false
        showWebShare = false
        showQrScanner = false
        joinQrUrl = null
        showTextShare = false
        showHistory = false
        showName = false
        fabMenuOpen = false
        pendingPeer = null
        pendingWebShare = false
        PhoneTextViewerBus.close()
    }

    val launchEvent by KShareLaunchBus.pending.collectAsStateWithLifecycle()
    LaunchedEffect(launchEvent) {
        val ev = launchEvent ?: return@LaunchedEffect
        when (ev.action) {
            KShareLaunchAction.OpenSend -> {
                closeAllOverlays()
                vm.setTab(Tab.Send)
                if (vm.state.value.stage == Stage.Done) restartSearch()
            }
            KShareLaunchAction.OpenSendWithFiles -> {
                val savedUris = vm.selected.value
                closeAllOverlays()
                vm.setTab(Tab.Send)
                if (vm.state.value.stage != Stage.Connecting && vm.state.value.stage != Stage.Transferring) {
                    restartSearch()
                }
                if (savedUris.isNotEmpty()) vm.setSelected(savedUris)
            }
            KShareLaunchAction.OpenReceive -> {
                closeAllOverlays()
                vm.setTab(Tab.Receive)
            }
            KShareLaunchAction.OpenWebShare -> {
                val savedUris = vm.selected.value
                closeAllOverlays()
                vm.setTab(Tab.Send)
                if (vm.state.value.stage == Stage.Done) {
                    restartSearch()
                    if (savedUris.isNotEmpty()) vm.setSelected(savedUris)
                }
                if (vm.selected.value.isNotEmpty() || webServer.state.value.running) {
                    showWebShare = true
                } else {
                    pendingWebShare = true
                    showFilePicker = true
                }
            }
            KShareLaunchAction.JoinQrSession -> {
                closeAllOverlays()
                val target = ev.payload?.trim()
                if (!target.isNullOrEmpty()) {
                    joinQrUrl = target
                }
            }
        }
        KShareLaunchBus.consume(ev.id)
    }

    val view = LocalView.current
    DisposableEffect(showFilePicker, showAppPicker, showSettings, showWebShare, showQrScanner, settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn && !showFilePicker && !showAppPicker && !showSettings
        onDispose { view.keepScreenOn = false }
    }

    BackHandler(
        enabled = fabMenuOpen && !showFilePicker && !showAppPicker && !showSettings &&
            !showWebShare && !showTextShare && !showHistory && !showQrScanner,
    ) {
        fabMenuOpen = false
    }

    val backProgress = remember { Animatable(0f) }
    var backEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

    PredictiveBackHandler(enabled = showSettings && !showName && !showFilePicker && !showAppPicker) { progress ->
        try {
            progress.collect { event ->
                backEdge = event.swipeEdge
                val raw = event.progress.coerceIn(0f, 1f)
                val eased = 1f - (1f - raw) * (1f - raw)
                backProgress.snapTo(eased)
            }
            showSettings = false
        } catch (_: CancellationException) {
            backProgress.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 520f))
        }
    }
    LaunchedEffect(showSettings) {
        if (!showSettings) backProgress.snapTo(0f)
    }

    LaunchedEffect(state.incoming, settings.autoAccept, settings.trustedDevices) {
        val req = state.incoming ?: return@LaunchedEffect
        if (settings.autoAccept || settings.isTrusted(req.deviceId)) {
            vm.accept()
        }
    }

    DisposableEffect(vm) {
        TransferServiceBridge.onCancel = {
            chosen = null
            vm.cancel()
            TransferForegroundService.stop(ctx.applicationContext)
        }
        onDispose {
            TransferServiceBridge.onCancel = null
            TransferServiceBridge.cancelledByUser = false
            TransferForegroundService.stop(ctx.applicationContext)
        }
    }

    val hasActiveTransfer = state.stage == Stage.Transferring && state.transfers.any { !it.finished }

    LaunchedEffect(state.stage) {
        if (state.stage == Stage.Transferring || state.stage == Stage.Connecting) {
            TransferServiceBridge.cancelledByUser = false
        }
        if (state.stage == Stage.Done && state.sentCount > 0) {
            if (Build.VERSION.SDK_INT >= 30) {
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            }
        }
    }

    LaunchedEffect(hasActiveTransfer) {
        if (!hasActiveTransfer || TransferServiceBridge.cancelledByUser) {
            TransferForegroundService.stop(ctx.applicationContext)
            return@LaunchedEffect
        }
        while (!TransferServiceBridge.cancelledByUser) {
            val s = vm.state.value
            val active = s.transfers.firstOrNull { !it.finished } ?: break
            val total = s.transfers.sumOf { it.total.coerceAtLeast(0L) }
            val done = s.transfers.sumOf { if (it.finished) it.total.coerceAtLeast(0L) else it.done.coerceAtLeast(0L) }
            val indeterminate = total <= 0L
            val pct = if (total > 0L) {
                ((done * 100L) / total).toInt().coerceIn(0, 100)
            } else {
                (s.overall * 100f).roundToInt().coerceIn(0, 100)
            }
            val title = when {
                s.paused -> homeTr("K-Share · Duraklatıldı", "K-Share · Paused")
                active.sending -> homeTr("K-Share · Gönderiliyor", "K-Share · Sending")
                else -> homeTr("K-Share · Alınıyor", "K-Share · Receiving")
            }
            TransferForegroundService.update(
                ctx = ctx.applicationContext,
                title = title,
                fileName = active.name,
                done = done,
                total = total,
                percent = pct,
                indeterminate = indeterminate,
            )
            delay(500)
        }
        TransferForegroundService.stop(ctx.applicationContext)
    }

    var granted by remember { mutableStateOf(KSharePermissions.granted(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted = KSharePermissions.granted(ctx) }

    fun applyPickedUris(uris: List<Uri>) {
        val peer = pendingPeer
        val openWeb = pendingWebShare
        pendingPeer = null
        pendingWebShare = false
        if (uris.isNotEmpty()) {
            if (openWeb) {
                if (vm.state.value.stage == Stage.Done) restartSearch()
                vm.setSelected(uris)
                if (!webServer.state.value.running) {
                    webServer.start(uris, allowUploads = true, durationSeconds = 600)
                } else {
                    webServer.updateSharedUris(uris)
                }
                showWebShare = true
            } else if (peer != null) {
                val live = vm.state.value.peers.firstOrNull {
                    it.id == peer.id || (it.name == peer.name && it.isWatch == peer.isWatch)
                }
                if (live != null) {
                    vm.setSelected(uris)
                    chosen = live
                    vm.sendTo(live)
                } else {
                    vm.setTab(Tab.Send)
                    restartSearch()
                    vm.setSelected(uris)
                }
            } else {
                if (vm.state.value.stage == Stage.Done || tab != Tab.Send) {
                    vm.setTab(Tab.Send)
                    restartSearch()
                }
                vm.setSelected(uris)
            }
        }
    }

    val externalPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        val data = res.data
        val uris = if (res.resultCode == Activity.RESULT_OK && data != null) pickedUris(data) else emptyList()
        applyPickedUris(uris)
    }

    fun launchGalleryOrImages() {
        val gallery = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        val launched = runCatching {
            externalPicker.launch(gallery)
            true
        }.getOrDefault(false)
        if (!launched) {
            val fallback = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "image/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            externalPicker.launch(Intent.createChooser(fallback, ctx.getString(R.string.action_pick_files)))
        }
    }

    fun launchMusicPicker() {
        val audio = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "audio/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        externalPicker.launch(Intent.createChooser(audio, homeTr("Müzik seç", "Pick music")))
    }

    LaunchedEffect(Unit) { permLauncher.launch(allRequiredPermissions()) }
    val engineWarm = remember { booleanArrayOf(false) }
    LaunchedEffect(granted, tab) {
        if (granted) {
            if (!engineWarm[0]) {
                delay(350)
                engineWarm[0] = true
            }
            if (tab == Tab.Send) {
                val keep = vm.selected.value
                vm.startSending()
                if (keep.isNotEmpty()) vm.setSelected(keep)
            } else {
                vm.startReceiving()
            }
        }
    }
    LaunchedEffect(searchKey, tab) {
        timedOut = false
        if (tab == Tab.Send) {
            delay(10_000)
            if (vm.state.value.peers.isEmpty()) timedOut = true
        }
    }

    val phase = when {
        state.stage == Stage.Done -> Phase.Done
        state.stage == Stage.Connecting -> Phase.Connecting
        state.stage == Stage.Transferring -> if (state.transfers.isEmpty()) Phase.Connecting else Phase.Sending
        state.peers.isNotEmpty() -> Phase.Found
        timedOut -> Phase.NotFound
        else -> Phase.Searching
    }

    LaunchedEffect(state.error, phase, tab) {
        if (tab == Tab.Send && state.error == null && phase == Phase.Found && chosen != null) {
            chosen = null
        }
    }
    val holdingError = tab == Tab.Send && state.error != null && chosen != null && phase == Phase.Found

    fun refresh() {
        if (state.stage == Stage.Connecting || state.stage == Stage.Transferring) return
        scope.launch {
            refreshing = true
            when (tab) {
                Tab.Send -> {
                    val keep = vm.selected.value
                    restartSearch()
                    if (keep.isNotEmpty()) vm.setSelected(keep)
                }
                Tab.Receive -> vm.startReceiving()
                Tab.Files -> Unit
            }
            delay(900)
            refreshing = false
        }
    }

    val barVisible = tab == Tab.Send && selected.isNotEmpty() && !fabMenuOpen &&
        (phase == Phase.Searching || phase == Phase.NotFound || phase == Phase.Found)
    val cancelVisible = (tab == Tab.Send && (phase == Phase.Connecting || phase == Phase.Sending)) ||
        (tab == Tab.Receive && state.stage == Stage.Transferring &&
            (state.transfers.isEmpty() || state.transfers.any { !it.finished }))

    LaunchedEffect(cancelVisible) {
        if (cancelVisible) fabMenuOpen = false
    }

    val motion = MaterialTheme.motionScheme
    val scheme = MaterialTheme.colorScheme
    val pendingInstall by PackageInstallBus.pending.collectAsStateWithLifecycle()
    val viewingText by PhoneTextViewerBus.pending.collectAsStateWithLifecycle()
    val pullState = rememberPullToRefreshState()

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState),
            topBar = {
                LargeFlexibleTopAppBar(
                    title = { Text("K-Share") },
                    subtitle = {
                        AnimatedContent(
                            targetState = tab,
                            transitionSpec = {
                                (fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.fastSpatialSpec()) { it / 3 }) togetherWith
                                    (fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.fastSpatialSpec()) { -it / 3 })
                            },
                            label = "subtitleSwitch",
                        ) { activeTab ->
                            Text(
                                when (activeTab) {
                                    Tab.Send -> stringResource(R.string.subtitle_send)
                                    Tab.Receive -> stringResource(R.string.subtitle_receive)
                                    Tab.Files -> stringResource(R.string.subtitle_send)
                                },
                            )
                        }
                    },
                    actions = {
                        AnimatedVisibility(
                            visible = selected.isNotEmpty() || webState.running || tab == Tab.Receive,
                            enter = scaleIn(spring(dampingRatio = 0.65f, stiffness = 420f), initialScale = 0.7f) +
                                fadeIn(motion.fastEffectsSpec()),
                            exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.7f) +
                                fadeOut(motion.fastEffectsSpec()),
                        ) {
                            FilledTonalIconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    fabMenuOpen = false
                                    showWebShare = true
                                },
                                colors = if (webState.running) {
                                    IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = scheme.primaryContainer,
                                        contentColor = scheme.onPrimaryContainer,
                                    )
                                } else {
                                    IconButtonDefaults.filledTonalIconButtonColors()
                                },
                                modifier = Modifier.padding(end = 4.dp),
                            ) {
                                QrCodeGlyph(20.dp, LocalContentColor.current)
                            }
                        }
                        FilledTonalIconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                fabMenuOpen = false
                                showQrScanner = true
                            },
                            modifier = Modifier.padding(end = 4.dp),
                        ) {
                            QrScanGlyph(20.dp, LocalContentColor.current)
                        }
                        FilledTonalIconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                fabMenuOpen = false
                                showHistory = true
                            },
                            modifier = Modifier.padding(end = 4.dp),
                        ) {
                            HistoryGlyph(20.dp, LocalContentColor.current)
                        }
                        FilledTonalIconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                fabMenuOpen = false
                                showSettings = true
                            },
                            modifier = Modifier.padding(end = 8.dp),
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_title))
                        }
                    },
                )
            },
        ) { pad ->
            Box(
                modifier = Modifier
                    .padding(top = pad.calculateTopPadding())
                    .fillMaxSize(),
            ) {
                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = { refresh() },
                    state = pullState,
                    indicator = {
                        PullToRefreshDefaults.LoadingIndicator(
                            state = pullState,
                            isRefreshing = refreshing,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            val toReceive = targetState == Tab.Receive
                            val slideSpec = spring<IntOffset>(dampingRatio = 0.72f, stiffness = 380f)
                            val fadeSpec = motion.defaultEffectsSpec<Float>()
                            if (toReceive) {
                                (slideInHorizontally(slideSpec) { it / 4 } + fadeIn(fadeSpec)) togetherWith
                                    (slideOutHorizontally(slideSpec) { -it / 4 } + fadeOut(fadeSpec))
                            } else {
                                (slideInHorizontally(slideSpec) { -it / 4 } + fadeIn(fadeSpec)) togetherWith
                                    (slideOutHorizontally(slideSpec) { it / 4 } + fadeOut(fadeSpec))
                            }
                        },
                        label = "tabContentSwitch",
                    ) { activeTab ->
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            val listState = rememberLazyListState()
                            val showSendQueue = activeTab == Tab.Send && phase == Phase.Sending && state.transfers.isNotEmpty()
                            val minStageHeight = if (showSendQueue) 240.dp else maxHeight * 0.68f
                            SheetScrollFadeBox(
                                listState = listState,
                                fadeColor = scheme.background,
                                fadeHeight = 28.dp,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 8.dp,
                                        bottom = pad.calculateBottomPadding() + if (barVisible) 224.dp else 116.dp,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    if (!granted) {
                                        item {
                                            Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                                                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                                    Text(
                                                        stringResource(R.string.permission_nearby_needed),
                                                        style = MaterialTheme.typography.titleMedium,
                                                    )
                                                    Button(onClick = { permLauncher.launch(allRequiredPermissions()) }) {
                                                        Text(stringResource(R.string.action_grant_permission))
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (activeTab == Tab.Send) {
                                        item {
                                            PeerStage(
                                                phase = phase,
                                                peers = state.peers,
                                                chosen = chosen,
                                                progress = state.overall,
                                                sentCount = state.sentCount,
                                                needsFiles = selected.isEmpty(),
                                                error = state.error,
                                                holdingError = holdingError,
                                                verificationCode = state.outgoingCode,
                                                onPeer = { p ->
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (selected.isEmpty()) {
                                                        pendingPeer = p
                                                        fabMenuOpen = true
                                                    } else {
                                                        chosen = p
                                                        vm.sendTo(p)
                                                    }
                                                },
                                                onRetry = {
                                                    val keep = vm.selected.value
                                                    restartSearch()
                                                    if (keep.isNotEmpty()) vm.setSelected(keep)
                                                },
                                                modifier = Modifier.fillMaxWidth().heightIn(min = minStageHeight),
                                            )
                                        }
                                        if (state.isSlow && (phase == Phase.Connecting || phase == Phase.Sending)) {
                                            item { SlowHint() }
                                        }
                                        if (showSendQueue) {
                                            sendingQueueItems(
                                                transfers = state.transfers,
                                                paused = state.paused,
                                                onTogglePause = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    vm.togglePause()
                                                },
                                                onCancelItem = { id ->
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    vm.cancelItem(id)
                                                },
                                            )
                                        }
                                    } else {
                                        state.error?.let { err ->
                                            item { Text(err, color = MaterialTheme.colorScheme.error) }
                                        }
                                        receiveItems(
                                            state = state,
                                            deviceName = deviceName,
                                            onTogglePause = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                vm.togglePause()
                                            },
                                            onCancelItem = { id ->
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                vm.cancelItem(id)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                BottomFadeScrim(Modifier.align(Alignment.BottomCenter))

                AnimatedVisibility(
                    visible = barVisible,
                    enter = slideInVertically(spring(dampingRatio = 0.56f, stiffness = 380f)) { it / 2 } + fadeIn(motion.fastEffectsSpec()),
                    exit = slideOutVertically(motion.fastSpatialSpec()) { it / 2 } + fadeOut(motion.fastEffectsSpec()),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 96.dp),
                ) {
                    SelectedBar(
                        uris = selected,
                        onRemove = vm::remove,
                        onClear = vm::clearSelected,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = fabMenuOpen,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .frostedBar(
                        hazeState = hazeState,
                        color = scheme.scrim,
                        strength = 1f,
                        tintAlpha = 0.28f,
                        blurRadius = 20.dp,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { fabMenuOpen = false },
                    ),
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            val density = LocalDensity.current
            var toolbarW by remember { mutableStateOf(210.dp) }
            var boxRightWin by remember { mutableFloatStateOf(0f) }
            var menuShiftPx by remember { mutableFloatStateOf(0f) }
            val textMeasurer = rememberTextMeasurer()
            val cancelText = stringResource(R.string.action_cancel)
            val cancelStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            val fabExpandedW = remember(cancelText, cancelStyle, density) {
                with(density) { textMeasurer.measure(cancelText, cancelStyle).size.width.toDp() } + 78.dp
            }
            val groupW = toolbarW + 12.dp + fabExpandedW
            val centeredStart = (maxWidth - (toolbarW + 12.dp + 66.dp)) / 2
            val fitStart = maxWidth - 16.dp - groupW
            val startPad = minOf(centeredStart, fitStart).coerceAtLeast(16.dp)

            if (!cancelVisible) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = startPad, bottom = 14.dp)
                        .widthIn(min = groupW)
                        .onGloballyPositioned { c ->
                            boxRightWin = c.positionInWindow().x + c.size.width
                        },
                ) {
                    FloatingActionButtonMenu(
                        expanded = fabMenuOpen,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset { IntOffset(menuShiftPx.roundToInt(), 0) },
                        button = { Spacer(Modifier.size(66.dp)) },
                    ) {
                        FloatingActionButtonMenuItem(
                            modifier = Modifier.onGloballyPositioned { c ->
                                if (fabMenuOpen && c.size.width > 0 && boxRightWin > 0f) {
                                    val right = c.positionInWindow().x + c.size.width
                                    val d = boxRightWin - right
                                    if (abs(d) > 0.5f) menuShiftPx += d
                                }
                            },
                            onClick = {
                                fabMenuOpen = false
                                pendingPeer = null
                                pendingWebShare = true
                                showFilePicker = true
                            },
                            text = { Text(homeTr("Web / QR Paylaş", "Web / QR Share")) },
                            icon = { QrCodeGlyph(20.dp, LocalContentColor.current) },
                        )
                        FloatingActionButtonMenuItem(
                            onClick = { fabMenuOpen = false; showTextShare = true },
                            text = { Text(homeTr("Metin / Pano", "Text / Clipboard")) },
                            icon = { TextNoteGlyph(20.dp, LocalContentColor.current) },
                        )
                        FloatingActionButtonMenuItem(
                            onClick = { fabMenuOpen = false; showAppPicker = true },
                            text = { Text(homeTr("Uygulamalar (APK)", "Apps (APK)")) },
                            icon = { AppsGridGlyph(20.dp, LocalContentColor.current) },
                        )
                        FloatingActionButtonMenuItem(
                            onClick = { fabMenuOpen = false; launchMusicPicker() },
                            text = { Text(homeTr("Müzik", "Music")) },
                            icon = { MusicNoteGlyph(20.dp, LocalContentColor.current) },
                        )
                        FloatingActionButtonMenuItem(
                            onClick = { fabMenuOpen = false; launchGalleryOrImages() },
                            text = { Text(homeTr("Görseller", "Images")) },
                            icon = { ImageGlyph(20.dp, LocalContentColor.current) },
                        )
                        FloatingActionButtonMenuItem(
                            onClick = { fabMenuOpen = false; showFilePicker = true },
                            text = { Text(homeTr("Dosyalar", "Files")) },
                            icon = { FolderMenuGlyph(20.dp, LocalContentColor.current) },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = startPad, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HomeFloatingToolbar(
                    tab = tab,
                    hazeState = hazeState,
                    onTabChange = {
                        if (it != tab) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        fabMenuOpen = false
                        vm.setTab(it)
                    },
                    modifier = Modifier.onSizeChanged { toolbarW = with(density) { it.width.toDp() } },
                )
                ExtendedActionFab(
                    expanded = cancelVisible || fabMenuOpen,
                    expandedWidth = fabExpandedW,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (cancelVisible) {
                            TransferServiceBridge.cancelledByUser = true
                            TransferForegroundService.stop(ctx.applicationContext)
                            chosen = null
                            vm.cancel()
                        } else {
                            pendingPeer = null
                            fabMenuOpen = !fabMenuOpen
                        }
                    },
                )
            }
        }

        if (showHistory) {
            TransferHistorySheet(
                store = historyStore,
                onResend = { uris ->
                    vm.setTab(Tab.Send)
                    if (vm.state.value.stage != Stage.Connecting && vm.state.value.stage != Stage.Transferring) {
                        restartSearch()
                    }
                    vm.setSelected(uris)
                },
                onDismiss = { showHistory = false },
            )
        }

        if (showWebShare) {
            WebShareSheet(
                server = webServer,
                uris = selected,
                onDismiss = { showWebShare = false },
            )
        }

        joinQrUrl?.let { url ->
            QrJoinSheet(
                sessionUrl = url,
                deviceName = deviceName,
                onDismiss = { joinQrUrl = null },
            )
        }

        if (showTextShare) {
            TextShareSheet(
                onSendText = { text ->
                    showTextShare = false
                    val uri = saveTextToCache(ctx, text)
                    if (uri != null) {
                        applyPickedUris(listOf(uri))
                    }
                },
                onDismiss = {
                    pendingPeer = null
                    showTextShare = false
                },
            )
        }

        state.incoming?.let { req ->
            IncomingSheet(
                req = req,
                onAccept = { trustDevice ->
                    if (trustDevice) settings.addTrustedDevice(req.deviceId, req.name)
                    vm.accept()
                },
                onDecline = vm::decline,
            )
        }

        AnimatedVisibility(
            visible = showFilePicker,
            enter = slideInVertically(tween(320, easing = SheetEnterEasing)) { it } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(240, easing = SheetExitEasing)) { it } + fadeOut(tween(160)),
        ) {
            FileManager(
                onPickFiles = { uris ->
                    showFilePicker = false
                    applyPickedUris(uris)
                },
                onLaunchExternal = { intent ->
                    showFilePicker = false
                    runCatching { externalPicker.launch(intent) }
                },
                onBack = {
                    pendingPeer = null
                    pendingWebShare = false
                    showFilePicker = false
                },
            )
        }

        AnimatedVisibility(
            visible = showAppPicker,
            enter = slideInVertically(tween(320, easing = SheetEnterEasing)) { it } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(240, easing = SheetExitEasing)) { it } + fadeOut(tween(160)),
        ) {
            AppPicker(
                onPickApks = { uris ->
                    showAppPicker = false
                    applyPickedUris(uris)
                },
                onBack = {
                    pendingPeer = null
                    pendingWebShare = false
                    showAppPicker = false
                },
            )
        }

        AnimatedVisibility(
            visible = showQrScanner,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(160)),
        ) {
            QrScannerOverlay(
                onScanned = { scannedUrl ->
                    showQrScanner = false
                    joinQrUrl = scannedUrl
                },
                onDismiss = { showQrScanner = false },
            )
        }

        AnimatedVisibility(
            visible = showSettings,
            enter = slideInHorizontally(motion.defaultSpatialSpec()) { it } + fadeIn(motion.fastEffectsSpec()),
            exit = slideOutHorizontally(motion.fastSpatialSpec()) { it } + fadeOut(motion.fastEffectsSpec()),
        ) {
            val p = backProgress.value
            val dir = if (backEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val sc = 1f - p * 0.14f
                        scaleX = sc
                        scaleY = sc
                        translationX = dir * p * 76.dp.toPx()
                        shape = RoundedCornerShape((p * 36f).dp)
                        clip = p > 0.001f
                    },
            ) {
                SettingsScreen(
                    settings = settings,
                    statsStore = statsStore,
                    deviceName = deviceName,
                    permissionsGranted = granted,
                    onEditName = { showName = true },
                    onSendWearApk = { uri ->
                        showSettings = false
                        vm.setTab(Tab.Send)
                        if (vm.state.value.stage != Stage.Connecting && vm.state.value.stage != Stage.Transferring) {
                            restartSearch()
                        }
                        vm.setSelected(listOf(uri))
                    },
                    onBack = { showSettings = false },
                )
            }
        }

        if (showName) {
            NameSheet(
                current = deviceName,
                onSave = { vm.setDeviceName(it); showName = false },
                onReset = { vm.resetDeviceName(); showName = false },
                onDismiss = { showName = false },
            )
        }

        AnimatedVisibility(
            visible = viewingText != null,
            enter = slideInVertically(tween(320, easing = SheetEnterEasing)) { it } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(240, easing = SheetExitEasing)) { it } + fadeOut(tween(160)),
        ) {
            viewingText?.let { src ->
                PhoneTextViewerScreen(
                    source = src,
                    onDismiss = { PhoneTextViewerBus.close() },
                )
            }
        }

        pendingInstall?.let { req ->
            PackageInstallSheet(
                req = req,
                settings = settings,
                onDismiss = { PackageInstallBus.pending.value = null },
            )
        }
    }
}

private fun saveTextToCache(ctx: Context, text: String): Uri? = runCatching {
    val dir = File(ctx.cacheDir, "shared_text").apply { mkdirs() }
    val stamp = SimpleDateFormat("HHmmss", Locale.US).format(Date())
    val file = File(dir, "KShare_Note_$stamp.txt")
    file.writeText(text)
    Uri.fromFile(file)
}.getOrNull()

@Composable
private fun TextShareSheet(
    onSendText: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by remember { mutableStateOf("") }

    val clipboardText = remember {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim().orEmpty()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    TextNoteGlyph(22.dp, scheme.onPrimaryContainer)
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    text = homeTr("Metin veya Link Paylaş", "Share Text or Link"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
            }

            if (clipboardText.isNotEmpty() && text != clipboardText) {
                Spacer(Modifier.height(12.dp))
                AssistChip(
                    onClick = { text = clipboardText },
                    label = {
                        Text(
                            text = homeTr("Panodan yapıştır", "Paste from clipboard"),
                            maxLines = 1,
                        )
                    },
                )
            }

            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = {
                    Text(homeTr("Bağlantı, şifre veya not yaz…", "Type a link, password, or note…"))
                },
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                ) {
                    Text(stringResource(R.string.action_cancel), fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { onSendText(text.trim()) },
                    enabled = text.trim().isNotEmpty(),
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(52.dp),
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(homeTr("Seç ve Hazırla", "Prepare"), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun BottomFadeScrim(modifier: Modifier = Modifier, height: Dp = 120.dp) {
    val bg = MaterialTheme.colorScheme.background
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    SmoothVerticalScrim(
        color = bg,
        modifier = modifier,
        height = height + nav,
        topToBottom = false,
        maxAlpha = 0.95f,
    )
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
private fun PauseGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val barW = w * 0.26f
        val r = CornerRadius(barW / 2f, barW / 2f)
        drawRoundRect(color, Offset(w * 0.16f, h * 0.14f), Size(barW, h * 0.72f), r)
        drawRoundRect(color, Offset(w * 0.58f, h * 0.14f), Size(barW, h * 0.72f), r)
    }
}

@Composable
private fun PlayGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.24f, h * 0.14f)
            lineTo(w * 0.84f, h * 0.50f)
            lineTo(w * 0.24f, h * 0.86f)
            close()
        }
        drawPath(p, color)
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
private fun ExtendedActionFab(
    expanded: Boolean,
    expandedWidth: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 440f),
        label = "fabScale",
    )
    val corner by animateDpAsState(
        targetValue = if (expanded) 20.dp else 33.dp,
        animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
        label = "fabCorner",
    )
    val width by animateDpAsState(
        targetValue = if (expanded) expandedWidth else 66.dp,
        animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
        label = "fabWidth",
    )
    val labelAlpha by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (expanded) 180 else 80,
            delayMillis = if (expanded) 70 else 0,
        ),
        label = "fabLabelAlpha",
    )
    val bg by animateColorAsState(
        targetValue = if (expanded) scheme.errorContainer else scheme.primary,
        animationSpec = motion.fastEffectsSpec(),
        label = "fabBg",
    )
    val fg by animateColorAsState(
        targetValue = if (expanded) scheme.onErrorContainer else scheme.onPrimary,
        animationSpec = motion.fastEffectsSpec(),
        label = "fabFg",
    )
    val rot by animateFloatAsState(
        targetValue = if (expanded) 45f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 450f),
        label = "fabRot",
    )

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = bg,
        contentColor = fg,
        border = BorderStroke(
            1.dp,
            if (expanded) scheme.error.copy(alpha = 0.28f) else scheme.primary.copy(alpha = 0.2f),
        ),
        shadowElevation = 8.dp,
        modifier = modifier
            .height(66.dp)
            .width(width.coerceAtLeast(66.dp))
            .graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Box(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .padding(start = 19.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(
                        if (expanded) R.string.action_cancel else R.string.action_pick_files,
                    ),
                    modifier = Modifier
                        .size(28.dp)
                        .graphicsLayer { rotationZ = rot },
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.graphicsLayer { alpha = labelAlpha },
                )
            }
        }
    }
}

@Composable
private fun HomeFloatingToolbar(
    tab: Tab,
    hazeState: HazeState,
    onTabChange: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme

    val sendBg by animateColorAsState(
        targetValue = if (tab == Tab.Send) scheme.secondaryContainer else Color.Transparent,
        animationSpec = motion.fastEffectsSpec(),
        label = "sendTabBg",
    )
    val sendFg by animateColorAsState(
        targetValue = if (tab == Tab.Send) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        animationSpec = motion.fastEffectsSpec(),
        label = "sendTabFg",
    )
    val recvBg by animateColorAsState(
        targetValue = if (tab == Tab.Receive) scheme.secondaryContainer else Color.Transparent,
        animationSpec = motion.fastEffectsSpec(),
        label = "recvTabBg",
    )
    val recvFg by animateColorAsState(
        targetValue = if (tab == Tab.Receive) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        animationSpec = motion.fastEffectsSpec(),
        label = "recvTabFg",
    )

    HorizontalFloatingToolbar(
        expanded = false,
        colors = FloatingToolbarColors(
            toolbarContainerColor = Color.Transparent,
            toolbarContentColor = scheme.onSurface,
            fabContainerColor = scheme.primaryContainer,
            fabContentColor = scheme.onPrimaryContainer,
        ),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
        modifier = modifier
            .height(54.dp)
            .clip(CircleShape)
            .frostedBar(
                hazeState = hazeState,
                color = scheme.surfaceContainerHigh,
                strength = 1f,
                tintAlpha = 0.56f,
                blurRadius = 20.dp,
            )
            .border(1.2.dp, scheme.outlineVariant.copy(alpha = 0.78f), CircleShape),
    ) {
        Button(
            onClick = { onTabChange(Tab.Send) },
            shape = CircleShape,
            elevation = null,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = sendBg,
                contentColor = sendFg,
            ),
            modifier = Modifier.height(44.dp),
        ) {
            SendDockGlyph(18.dp, LocalContentColor.current)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.tab_send))
        }
        Spacer(Modifier.width(4.dp))
        Button(
            onClick = { onTabChange(Tab.Receive) },
            shape = CircleShape,
            elevation = null,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = recvBg,
                contentColor = recvFg,
            ),
            modifier = Modifier.height(44.dp),
        ) {
            ReceiveDockGlyph(18.dp, LocalContentColor.current)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.tab_receive))
        }
    }
}

// ---------- Özel Vektör İkonları ----------

@Composable
private fun HistoryGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.105f
        val inset = w * 0.14f
        drawArc(
            color = color,
            startAngle = -140f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(w - inset * 2f, h - inset * 2f),
            style = Stroke(width = sw, cap = StrokeCap.Round),
        )
        val arrow = Path().apply {
            moveTo(w * 0.12f, h * 0.20f)
            lineTo(w * 0.14f, h * 0.38f)
            lineTo(w * 0.32f, h * 0.34f)
        }
        drawPath(arrow, color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(color, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.50f, h * 0.30f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.66f, h * 0.58f), sw, StrokeCap.Round)
    }
}

@Composable
private fun QrCodeGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.10f
        val r = CornerRadius(w * 0.08f, w * 0.08f)
        val box = w * 0.30f
        drawRoundRect(color, Offset(w * 0.12f, h * 0.12f), Size(box, box), r, style = Stroke(sw))
        drawRoundRect(color, Offset(w * 0.58f, h * 0.12f), Size(box, box), r, style = Stroke(sw))
        drawRoundRect(color, Offset(w * 0.12f, h * 0.58f), Size(box, box), r, style = Stroke(sw))
        val dot = w * 0.13f
        drawRoundRect(color, Offset(w * 0.56f, h * 0.56f), Size(dot, dot), CornerRadius(dot * 0.3f))
        drawRoundRect(color, Offset(w * 0.76f, h * 0.56f), Size(dot, dot), CornerRadius(dot * 0.3f))
        drawRoundRect(color, Offset(w * 0.56f, h * 0.76f), Size(dot, dot), CornerRadius(dot * 0.3f))
        drawRoundRect(color, Offset(w * 0.76f, h * 0.76f), Size(dot, dot), CornerRadius(dot * 0.3f))
    }
}

@Composable
private fun TextNoteGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.095f
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.16f, h * 0.12f),
            size = Size(w * 0.68f, h * 0.76f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = Stroke(sw),
        )
        drawLine(color, Offset(w * 0.30f, h * 0.36f), Offset(w * 0.70f, h * 0.36f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.30f, h * 0.52f), Offset(w * 0.70f, h * 0.52f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.30f, h * 0.68f), Offset(w * 0.54f, h * 0.68f), sw, StrokeCap.Round)
    }
}

@Composable
private fun SendDockGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.105f
        val st = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.64f), Offset(w * 0.5f, h * 0.16f), strokeWidth = stroke, cap = StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.27f, h * 0.39f)
            lineTo(w * 0.50f, h * 0.16f)
            lineTo(w * 0.73f, h * 0.39f)
        }
        drawPath(head, color, style = st)
        val tray = Path().apply {
            moveTo(w * 0.18f, h * 0.64f)
            lineTo(w * 0.18f, h * 0.78f)
            quadraticTo(w * 0.18f, h * 0.84f, w * 0.25f, h * 0.84f)
            lineTo(w * 0.75f, h * 0.84f)
            quadraticTo(w * 0.82f, h * 0.84f, w * 0.82f, h * 0.78f)
            lineTo(w * 0.82f, h * 0.64f)
        }
        drawPath(tray, color, style = st)
    }
}

@Composable
private fun ReceiveDockGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.105f
        val st = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.16f), Offset(w * 0.5f, h * 0.62f), strokeWidth = stroke, cap = StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.27f, h * 0.40f)
            lineTo(w * 0.50f, h * 0.63f)
            lineTo(w * 0.73f, h * 0.40f)
        }
        drawPath(head, color, style = st)
        val tray = Path().apply {
            moveTo(w * 0.18f, h * 0.64f)
            lineTo(w * 0.18f, h * 0.78f)
            quadraticTo(w * 0.18f, h * 0.84f, w * 0.25f, h * 0.84f)
            lineTo(w * 0.75f, h * 0.84f)
            quadraticTo(w * 0.82f, h * 0.84f, w * 0.82f, h * 0.78f)
            lineTo(w * 0.82f, h * 0.64f)
        }
        drawPath(tray, color, style = st)
    }
}

@Composable
private fun FolderMenuGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val r = CornerRadius(w * 0.1f, w * 0.1f)
        drawRoundRect(color, Offset(w * 0.08f, h * 0.20f), Size(w * 0.40f, h * 0.26f), r)
        drawRoundRect(color, Offset(w * 0.08f, h * 0.32f), Size(w * 0.84f, h * 0.50f), r)
    }
}

@Composable
private fun ImageGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.095f
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.12f, h * 0.16f),
            size = Size(w * 0.76f, h * 0.68f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = Stroke(width = sw),
        )
        drawCircle(color, radius = w * 0.07f, center = Offset(w * 0.34f, h * 0.36f))
        val m = Path().apply {
            moveTo(w * 0.18f, h * 0.74f)
            lineTo(w * 0.44f, h * 0.48f)
            lineTo(w * 0.62f, h * 0.64f)
            lineTo(w * 0.74f, h * 0.54f)
            lineTo(w * 0.84f, h * 0.74f)
            close()
        }
        drawPath(m, color)
    }
}

@Composable
private fun MusicNoteGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.10f
        drawCircle(color, radius = w * 0.14f, center = Offset(w * 0.36f, h * 0.74f))
        drawLine(color, Offset(w * 0.48f, h * 0.74f), Offset(w * 0.48f, h * 0.20f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.48f, h * 0.20f), Offset(w * 0.78f, h * 0.28f), sw, StrokeCap.Round)
    }
}

@Composable
private fun AppsGridGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cell = w * 0.34f
        val r = CornerRadius(w * 0.09f, w * 0.09f)
        drawRoundRect(color, Offset(w * 0.12f, h * 0.12f), Size(cell, cell), r)
        drawRoundRect(color, Offset(w * 0.54f, h * 0.12f), Size(cell, cell), r)
        drawRoundRect(color, Offset(w * 0.12f, h * 0.54f), Size(cell, cell), r)
        drawRoundRect(color, Offset(w * 0.54f, h * 0.54f), Size(cell, cell), r)
    }
}

private fun pickedUris(data: Intent): List<Uri> {
    val clip = data.clipData
    if (clip != null) return (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
    return listOfNotNull(data.data)
}

private fun LazyListScope.sendingQueueItems(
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

private fun LazyListScope.receiveItems(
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

private val UrlPattern = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)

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
private fun IncomingSheet(
    req: IncomingRequest,
    onAccept: (trustDevice: Boolean) -> Unit,
    onDecline: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val canTrust = req.deviceId.isNotBlank() && !req.deviceId.startsWith("legacy:")
    var trustDevice by remember(req.endpointId) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDecline,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(scheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = null,
                    tint = scheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.incoming_title, req.name),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = CircleShape,
                color = scheme.secondaryContainer,
            ) {
                Text(
                    text = stringResource(R.string.incoming_code, req.code),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = scheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }

            if (canTrust) {
                Spacer(Modifier.height(16.dp))

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { trustDevice = !trustDevice },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = homeTr("Bu cihaza güven", "Trust this device"),
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = homeTr("Sonraki gönderimleri onaysız kabul et", "Auto-accept future transfers"),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = trustDevice,
                            onCheckedChange = null,
                            thumbContent = {
                                Icon(
                                    imageVector = if (trustDevice) Icons.Filled.Check else Icons.Filled.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                )
                            },
                        )
                    }
                }

                AnimatedVisibility(visible = trustDevice) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = scheme.tertiaryContainer.copy(alpha = 0.72f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    ) {
                        Text(
                            text = homeTr(
                                "Güvenilir eklemeden önce iki cihazdaki doğrulama kodunun (${req.code}) aynı olduğundan emin ol. Bu cihazın kriptografik anahtarı kalıcı olarak kaydedilecek.",
                                "Before trusting, verify that the code (${req.code}) matches on both devices. This device's cryptographic key will be pinned.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalButton(
                    onClick = onDecline,
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_decline), fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { onAccept(trustDevice && canTrust) },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp),
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_accept), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun NameSheet(
    current: String,
    onSave: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by remember { mutableStateOf(current) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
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
                Spacer(Modifier.width(14.dp))
                Text(
                    text = stringResource(R.string.settings_device_name),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.device_name_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(32) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalButton(
                    onClick = onReset,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                ) {
                    Text(stringResource(R.string.action_reset), fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { onSave(text) },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(52.dp),
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_save), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun Searching(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        LoadingIndicator(Modifier.size(48.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SlowHint() {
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
