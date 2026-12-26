@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.kshare.phone

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.view.HapticFeedbackConstants
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kshare.core.KSharePermissions
import com.kshare.core.KShareViewModel
import com.kshare.core.LocalWebServer
import com.kshare.core.Peer
import com.kshare.core.Stage
import com.kshare.core.Tab
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SheetEnterEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val SheetExitEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

internal fun homeTr(trText: String, enText: String): String =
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

    fun handlePairLanUri(rawUri: String): Boolean {
        if (!isKSharePairUri(rawUri)) return false
        val uri = runCatching { Uri.parse(rawUri.trim()) }.getOrNull() ?: return false
        val ip = uri.getQueryParameter("ip")?.trim().orEmpty()
        val port = uri.getQueryParameter("port")?.toIntOrNull() ?: 0
        val peerId = uri.getQueryParameter("id")?.trim().orEmpty()
        val peerName = uri.getQueryParameter("name")?.trim().orEmpty().ifEmpty { ip }
        if (ip.isEmpty() || port !in 1..65535) return false

        val savedUris = vm.selected.value
        closeAllOverlays()
        vm.setTab(Tab.Send)
        if (savedUris.isNotEmpty()) {
            val peer = vm.registerDirectLanPeer(ip, port, peerId, peerName)
            chosen = peer
            vm.sendDirectLan(ip, port, peerId, peerName)
        } else {
            if (vm.state.value.stage != Stage.Connecting && vm.state.value.stage != Stage.Transferring) {
                restartSearch()
            }
            val peer = vm.registerDirectLanPeer(ip, port, peerId, peerName)
            pendingPeer = peer
            fabMenuOpen = true
        }
        return true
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
            KShareLaunchAction.PairLanPeer -> {
                ev.payload?.let { handlePairLanUri(it) }
            }
            KShareLaunchAction.OpenTvMedia -> Unit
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
                val curStage = vm.state.value.stage
                if (curStage != Stage.Connecting && curStage != Stage.Transferring && pendingPeer == null) {
                    val keep = vm.selected.value
                    vm.startSending()
                    if (keep.isNotEmpty()) vm.setSelected(keep)
                }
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

        HomeBottomDock(
            tab = tab,
            hazeState = hazeState,
            cancelVisible = cancelVisible,
            fabMenuOpen = fabMenuOpen,
            onTabChange = {
                if (it != tab) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                fabMenuOpen = false
                vm.setTab(it)
            },
            onFabClick = {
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
            onMenuDismiss = { fabMenuOpen = false },
            onPickWebShare = {
                pendingPeer = null
                pendingWebShare = true
                showFilePicker = true
            },
            onPickTextShare = { showTextShare = true },
            onPickApps = { showAppPicker = true },
            onPickMusic = { launchMusicPicker() },
            onPickImages = { launchGalleryOrImages() },
            onPickFiles = { showFilePicker = true },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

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
                    if (!handlePairLanUri(scannedUrl)) {
                        joinQrUrl = scannedUrl
                    }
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

private fun pickedUris(data: Intent): List<Uri> {
    val clip = data.clipData
    if (clip != null) return (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
    return listOfNotNull(data.data)
}
