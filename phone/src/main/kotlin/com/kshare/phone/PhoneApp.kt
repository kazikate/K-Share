@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.kshare.phone

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.kshare.core.Peer
import com.kshare.core.ShareState
import com.kshare.core.Stage
import com.kshare.core.Tab
import com.kshare.core.TransferItem
import com.kshare.core.WifiHelper
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class ExternalPickKind { Gallery, Images, Videos, Audio, AllFiles }

private enum class TransferSegPos { Single, Top, Middle, Bottom }

@Composable
fun PhoneApp(vm: KShareViewModel, settings: AppSettings, onReady: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val rawTab by vm.tab.collectAsStateWithLifecycle()
    val tab = if (rawTab == Tab.Files) Tab.Send else rawTab
    val deviceName by vm.deviceNameFlow.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { onReady() }
    LaunchedEffect(rawTab) {
        if (rawTab == Tab.Files) vm.setTab(Tab.Send)
    }

    var showName by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showFilePicker by remember { mutableStateOf(false) }

    val view = LocalView.current
    DisposableEffect(showFilePicker, showSettings, settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn && !showFilePicker && !showSettings
        onDispose { view.keepScreenOn = false }
    }

    val backProgress = remember { Animatable(0f) }
    var backEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

    PredictiveBackHandler(enabled = showSettings && !showName && !showFilePicker) { progress ->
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

    LaunchedEffect(state.incoming, settings.autoAccept) {
        if (settings.autoAccept && state.incoming != null) vm.accept()
    }

    var chosen by remember { mutableStateOf<Peer?>(null) }
    var timedOut by remember { mutableStateOf(false) }
    var searchKey by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }

    var granted by remember { mutableStateOf(KSharePermissions.granted(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted = KSharePermissions.granted(ctx) }

    var pendingPeer by remember { mutableStateOf<Peer?>(null) }

    fun applyPickedUris(uris: List<Uri>) {
        val peer = pendingPeer
        pendingPeer = null
        if (uris.isNotEmpty()) {
            vm.setSelected(uris)
            if (peer != null) {
                val live = vm.state.value.peers.firstOrNull {
                    it.id == peer.id || (it.name == peer.name && it.isWatch == peer.isWatch)
                }
                if (live != null) {
                    chosen = live
                    vm.sendTo(live)
                }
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

    fun launchExternalPicker(kind: ExternalPickKind) {
        val intent = when (kind) {
            ExternalPickKind.Gallery -> Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
                type = "image/* video/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            ExternalPickKind.Images -> Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "image/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            ExternalPickKind.Videos -> Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "video/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            ExternalPickKind.Audio -> Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "audio/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            ExternalPickKind.AllFiles -> Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
        }
        externalPicker.launch(Intent.createChooser(intent, ctx.getString(R.string.action_pick_files)))
    }

    LaunchedEffect(Unit) { if (!granted) permLauncher.launch(KSharePermissions.required()) }
    LaunchedEffect(granted, tab) {
        if (granted) {
            if (tab == Tab.Send) vm.startSending() else vm.startReceiving()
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

    fun restartSearch() {
        chosen = null
        vm.startSending()
        searchKey++
    }

    fun refresh() {
        if (state.stage == Stage.Connecting || state.stage == Stage.Transferring) return
        scope.launch {
            refreshing = true
            when (tab) {
                Tab.Send -> restartSearch()
                Tab.Receive -> vm.startReceiving()
                Tab.Files -> Unit
            }
            delay(900)
            refreshing = false
        }
    }

    val barVisible = tab == Tab.Send && selected.isNotEmpty() &&
        (phase == Phase.Searching || phase == Phase.NotFound || phase == Phase.Found)
    val cancelVisible = (tab == Tab.Send && (phase == Phase.Connecting || phase == Phase.Sending)) ||
        (tab == Tab.Receive && state.stage == Stage.Transferring &&
            (state.transfers.isEmpty() || state.transfers.any { !it.finished }))

    val motion = MaterialTheme.motionScheme

    Box(Modifier.fillMaxSize()) {
        Scaffold(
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
                                    Tab.Receive -> stringResource(R.string.visible_as, deviceName)
                                    Tab.Files -> stringResource(R.string.subtitle_send)
                                },
                            )
                        }
                    },
                    actions = {
                        FilledTonalIconButton(
                            onClick = { showSettings = true },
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
                    modifier = Modifier.fillMaxSize(),
                ) {
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            val toReceive = targetState == Tab.Receive
                            val slideSpec = spring<IntOffset>(dampingRatio = 0.68f, stiffness = 360f)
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
                            val minStageHeight = maxHeight * 0.68f
                            LazyColumn(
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
                                                Button(onClick = { permLauncher.launch(KSharePermissions.required()) }) {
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
                                            onPeer = { p ->
                                                if (selected.isEmpty()) {
                                                    pendingPeer = p
                                                    showFilePicker = true
                                                } else {
                                                    chosen = p
                                                    vm.sendTo(p)
                                                }
                                            },
                                            onRetry = { restartSearch() },
                                            modifier = Modifier.fillMaxWidth().heightIn(min = minStageHeight),
                                        )
                                    }
                                    if (state.isSlow && (phase == Phase.Connecting || phase == Phase.Sending)) {
                                        item { SlowHint() }
                                    }
                                    if (phase == Phase.Done) {
                                        item {
                                            Button(onClick = { restartSearch() }, modifier = Modifier.fillMaxWidth()) {
                                                Text(stringResource(R.string.action_new_transfer))
                                            }
                                        }
                                    }
                                } else {
                                    state.error?.let { err ->
                                        item { Text(err, color = MaterialTheme.colorScheme.error) }
                                    }
                                    receiveItems(state, deviceName)
                                }
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AnimatedVisibility(
                        visible = barVisible,
                        enter = slideInVertically(spring(dampingRatio = 0.56f, stiffness = 380f)) { it / 2 } + fadeIn(motion.fastEffectsSpec()),
                        exit = slideOutVertically(motion.fastSpatialSpec()) { it / 2 } + fadeOut(motion.fastEffectsSpec()),
                    ) {
                        SelectedBar(
                            uris = selected,
                            onRemove = vm::remove,
                            onClear = vm::clearSelected,
                        )
                    }

                    HomeFloatingDock(
                        tab = tab,
                        cancelVisible = cancelVisible,
                        onTabChange = { vm.setTab(it) },
                        onPickFiles = {
                            pendingPeer = null
                            showFilePicker = true
                        },
                        onCancel = {
                            chosen = null
                            vm.cancel()
                        },
                    )
                }
            }
        }

        state.incoming?.let { req ->
            IncomingSheet(
                req = req,
                onAccept = vm::accept,
                onDecline = vm::decline,
            )
        }

        AnimatedVisibility(
            visible = showFilePicker,
            enter = slideInVertically(spring(dampingRatio = 0.76f, stiffness = 380f)) { it / 5 } + fadeIn(motion.fastEffectsSpec()),
            exit = slideOutVertically(motion.fastSpatialSpec()) { it / 5 } + fadeOut(motion.fastEffectsSpec()),
        ) {
            FileManager(
                onPickFiles = { uris ->
                    showFilePicker = false
                    applyPickedUris(uris)
                },
                onExternalPicker = { kind ->
                    showFilePicker = false
                    launchExternalPicker(kind)
                },
                onBack = {
                    pendingPeer = null
                    showFilePicker = false
                },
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
                    deviceName = deviceName,
                    permissionsGranted = granted,
                    onEditName = { showName = true },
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
    }
}

/**
 * M3 Expressive Floating Alt Bar:
 * - Belirteç iki sekme arasında yaylanarak kayar ve jöle gibi esneyip oturur.
 * - Sekme değiştiğinde tüm bar da hareket yönüne doğru çok hafif esneyip yaylanarak yerine döner.
 */
@Composable
private fun HomeFloatingDock(
    tab: Tab,
    cancelVisible: Boolean,
    onTabChange: (Tab) -> Unit,
    onPickFiles: () -> Unit,
    onCancel: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val density = LocalDensity.current

    var sendX by remember { mutableFloatStateOf(0f) }
    var sendW by remember { mutableFloatStateOf(0f) }
    var sendH by remember { mutableFloatStateOf(0f) }
    var recvX by remember { mutableFloatStateOf(0f) }
    var recvW by remember { mutableFloatStateOf(0f) }
    var recvH by remember { mutableFloatStateOf(0f) }
    var measured by remember { mutableStateOf(false) }

    val indX = remember { Animatable(0f) }
    val indW = remember { Animatable(0f) }
    val jellyX = remember { Animatable(1f) }
    val jellyY = remember { Animatable(1f) }
    val barNudgeX = remember { Animatable(0f) }
    var lastTab by remember { mutableStateOf(tab) }

    LaunchedEffect(tab, sendX, sendW, recvX, recvW) {
        val targetX = if (tab == Tab.Send) sendX else recvX
        val targetW = if (tab == Tab.Send) sendW else recvW
        if (targetW <= 0f) return@LaunchedEffect

        if (!measured) {
            indX.snapTo(targetX)
            indW.snapTo(targetW)
            measured = true
            lastTab = tab
            return@LaunchedEffect
        }

        val switched = tab != lastTab
        val dir = if (tab == Tab.Receive) 1f else -1f
        lastTab = tab

        // Belirteç yaylı kayma
        launch { indX.animateTo(targetX, spring(dampingRatio = 0.52f, stiffness = 350f)) }
        launch { indW.animateTo(targetW, spring(dampingRatio = 0.56f, stiffness = 360f)) }

        if (switched) {
            // Jöle (squash & stretch) etkisi
            launch {
                jellyX.animateTo(1.16f, tween(85))
                jellyX.animateTo(1f, spring(dampingRatio = 0.36f, stiffness = 320f))
            }
            launch {
                jellyY.animateTo(0.88f, tween(85))
                jellyY.animateTo(1f, spring(dampingRatio = 0.36f, stiffness = 320f))
            }
            // Barın kendisi de hareket yönüne doğru hafifçe esneyip yaylanarak döner
            launch {
                val kickPx = with(density) { 8.dp.toPx() } * dir
                barNudgeX.animateTo(kickPx, tween(90))
                barNudgeX.animateTo(0f, spring(dampingRatio = 0.34f, stiffness = 260f))
            }
        }
    }

    val fabInteraction = remember { MutableInteractionSource() }
    val fabPressed by fabInteraction.collectIsPressedAsState()
    val fabScale by animateFloatAsState(
        targetValue = if (fabPressed) 0.85f else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 420f),
        label = "homeFabScale",
    )
    val fabCorner by animateDpAsState(
        targetValue = if (fabPressed) 16.dp else 30.dp,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = 420f),
        label = "homeFabCorner",
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = scheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.65f)),
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            modifier = Modifier.graphicsLayer { translationX = barNudgeX.value },
        ) {
            Box(Modifier.padding(6.dp)) {
                // Kayan + jöle gibi esneyen aktif sekme belirteci
                if (measured && indW.value > 0f) {
                    val hPx = if (tab == Tab.Send) sendH else recvH
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(indX.value.roundToInt(), 0) }
                            .size(
                                width = with(density) { indW.value.toDp() },
                                height = with(density) { hPx.toDp() },
                            )
                            .graphicsLayer {
                                scaleX = jellyX.value
                                scaleY = jellyY.value
                            }
                            .clip(CircleShape)
                            .background(scheme.secondaryContainer),
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DockTabItem(
                        selected = tab == Tab.Send,
                        label = stringResource(R.string.tab_send),
                        icon = { tint -> SendDockGlyph(20.dp, tint) },
                        onClick = { onTabChange(Tab.Send) },
                        modifier = Modifier.onGloballyPositioned { coords ->
                            sendX = coords.positionInParent().x
                            sendW = coords.size.width.toFloat()
                            sendH = coords.size.height.toFloat()
                        },
                    )
                    DockTabItem(
                        selected = tab == Tab.Receive,
                        label = stringResource(R.string.tab_receive),
                        icon = { tint -> ReceiveDockGlyph(20.dp, tint) },
                        onClick = { onTabChange(Tab.Receive) },
                        modifier = Modifier.onGloballyPositioned { coords ->
                            recvX = coords.positionInParent().x
                            recvW = coords.size.width.toFloat()
                            recvH = coords.size.height.toFloat()
                        },
                    )
                }
            }
        }

        AnimatedContent(
            targetState = cancelVisible,
            transitionSpec = {
                (scaleIn(spring(dampingRatio = 0.52f, stiffness = 420f), initialScale = 0.6f) + fadeIn(motion.fastEffectsSpec())) togetherWith
                    (scaleOut(motion.fastSpatialSpec(), targetScale = 0.6f) + fadeOut(motion.fastEffectsSpec()))
            },
            label = "dockActionFab",
        ) { isCancel ->
            val shape = RoundedCornerShape(fabCorner)
            Surface(
                onClick = if (isCancel) onCancel else onPickFiles,
                interactionSource = fabInteraction,
                shape = shape,
                color = if (isCancel) scheme.errorContainer else scheme.primary,
                contentColor = if (isCancel) scheme.onErrorContainer else scheme.onPrimary,
                border = BorderStroke(
                    1.dp,
                    if (isCancel) scheme.error.copy(alpha = 0.25f) else scheme.primary.copy(alpha = 0.2f),
                ),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .size(60.dp)
                    .graphicsLayer { scaleX = fabScale; scaleY = fabScale },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isCancel) Icons.Filled.Close else Icons.Filled.Add,
                        contentDescription = stringResource(
                            if (isCancel) R.string.action_cancel_transfer else R.string.action_pick_files,
                        ),
                        modifier = Modifier.size(if (isCancel) 26.dp else 28.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DockTabItem(
    selected: Boolean,
    label: String,
    icon: @Composable (Color) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 440f),
        label = "dockItemScale",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        animationSpec = motion.fastEffectsSpec(),
        label = "dockFg",
    )

    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            icon(fg)
            Text(
                text = label,
                color = fg,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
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

private fun pickedUris(data: Intent): List<Uri> {
    val clip = data.clipData
    if (clip != null) return (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
    return listOfNotNull(data.data)
}

private fun LazyListScope.receiveItems(state: ShareState, deviceName: String) {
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
        item {
            Text(
                text = stringResource(R.string.section_received),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 12.dp, top = 4.dp),
            )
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
                        TransferRow(t = t, pos = pos)
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferRow(t: TransferItem, pos: TransferSegPos) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val p by animateFloatAsState(targetValue = t.fraction, animationSpec = tween(300), label = "progress")
    val canOpen = t.finished && !t.sending && t.uri != null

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
        topStart = topR,
        topEnd = topR,
        bottomStart = bottomR,
        bottomEnd = bottomR,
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
                    FileActions.openUri(ctx, Uri.parse(u), t.name)?.let {
                        Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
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
                            else -> stringResource(
                                R.string.transfer_progress,
                                FileStore.sizeText(if (t.finished) t.total else t.done),
                                FileStore.sizeText(t.total),
                                (t.fraction * 100).toInt(),
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
            Spacer(Modifier.height(24.dp))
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
                    onClick = onAccept,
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
