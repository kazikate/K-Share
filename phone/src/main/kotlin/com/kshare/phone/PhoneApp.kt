@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.kshare.phone

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class TransferSegPos { Single, Top, Middle, Bottom }

private val splashBadgePolygon: RoundedPolygon by lazy {
    RoundedPolygon.star(numVerticesPerRadius = 8, innerRadius = 0.84f, rounding = CornerRounding(0.5f))
}

private class SplashPolygonShape(private val polygon: RoundedPolygon) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        val r = size.minDimension / 2f
        val cx = size.width / 2f
        val cy = size.height / 2f
        Morph(polygon, polygon).asCubics(0f).forEachIndexed { i, c ->
            if (i == 0) path.moveTo(cx + c.anchor0X * r, cy + c.anchor0Y * r)
            path.cubicTo(
                cx + c.control0X * r, cy + c.control0Y * r,
                cx + c.control1X * r, cy + c.control1Y * r,
                cx + c.anchor1X * r, cy + c.anchor1Y * r,
            )
        }
        path.close()
        return Outline.Generic(path)
    }
}

@Composable
fun PhoneApp(vm: KShareViewModel, settings: AppSettings) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val tab by vm.tab.collectAsStateWithLifecycle()
    val deviceName by vm.deviceNameFlow.collectAsStateWithLifecycle()

    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(1000)
        showSplash = false
    }

    // Gönder/Al ekranlarında ekran açık kalır; yoksa Wi-Fi uykuya geçebilir
    val view = LocalView.current
    DisposableEffect(tab, settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn && tab != Tab.Files
        onDispose { view.keepScreenOn = false }
    }

    var showName by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val backProgress = remember { Animatable(0f) }
    var backEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

    // Ayarlar ekranı için erken tepki veren Android Predictive Back hareketi
    PredictiveBackHandler(enabled = showSettings && !showName) { progress ->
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

    // Ayar açıksa gelen istekler sormadan kabul edilir
    LaunchedEffect(state.incoming, settings.autoAccept) {
        if (settings.autoAccept && state.incoming != null) vm.accept()
    }

    var chosen by remember { mutableStateOf<Peer?>(null) }
    var timedOut by remember { mutableStateOf(false) }
    var searchKey by remember { mutableIntStateOf(0) }
    var filesRefresh by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }

    var granted by remember { mutableStateOf(KSharePermissions.granted(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted = KSharePermissions.granted(ctx) }
    // Cihaza dosya seçmeden dokunulduysa: dosyalar seçilince bağlantı kendiliğinden başlar
    var pendingPeer by remember { mutableStateOf<Peer?>(null) }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        val data = res.data
        val uris = if (res.resultCode == Activity.RESULT_OK && data != null) pickedUris(data) else emptyList()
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
    /** Galeri, Dosyalar, Drive vb. dosya sağlayabilen tüm uygulamaları listeleyen seçici. */
    fun launchPicker() {
        val get = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "*/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        picker.launch(Intent.createChooser(get, ctx.getString(R.string.action_pick_files)))
    }

    LaunchedEffect(Unit) { if (!granted) permLauncher.launch(KSharePermissions.required()) }
    LaunchedEffect(granted, tab) {
        if (tab == Tab.Files) {
            vm.stop()
        } else if (granted) {
            if (tab == Tab.Send) vm.startSending() else vm.startReceiving()
        }
    }
    // 10 saniyede cihaz çıkmazsa "bulunamadı"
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

    // Hata KShareEngine tarafından 5 sn sonra temizlenir; temizlenince seçili cihaz yerine döner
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
                Tab.Files -> filesRefresh++
            }
            delay(900)
            refreshing = false
        }
    }

    val barVisible = tab == Tab.Send && selected.isNotEmpty() &&
        (phase == Phase.Searching || phase == Phase.NotFound || phase == Phase.Found)

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                // scrollBehavior yok: başlık hep büyük kalır
                LargeFlexibleTopAppBar(
                    title = { Text("K-Share") },
                    subtitle = {
                        Text(
                            when (tab) {
                                Tab.Send -> stringResource(R.string.subtitle_send)
                                Tab.Receive -> stringResource(R.string.visible_as, deviceName)
                                Tab.Files -> stringResource(R.string.subtitle_files)
                            },
                        )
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
            bottomBar = {
                AnimatedVisibility(
                    visible = barVisible,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                ) {
                    SelectedBar(selected, onRemove = vm::remove, onClear = vm::clearSelected)
                }
            },
            floatingActionButton = {
                val pickVisible = tab == Tab.Send &&
                    (phase == Phase.Searching || phase == Phase.NotFound || phase == Phase.Found)
                val cancelVisible = (tab == Tab.Send && (phase == Phase.Connecting || phase == Phase.Sending)) ||
                    (tab == Tab.Receive && state.stage == Stage.Transferring &&
                        (state.transfers.isEmpty() || state.transfers.any { !it.finished }))
                Box {
                    AnimatedVisibility(
                        visible = pickVisible,
                        enter = scaleIn() + fadeIn(),
                        exit = scaleOut() + fadeOut(),
                    ) {
                        ExtendedFloatingActionButton(
                            onClick = { launchPicker() },
                            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                            text = {
                                Text(
                                    stringResource(
                                        if (selected.isEmpty()) R.string.action_pick_files else R.string.action_add_files,
                                    ),
                                )
                            },
                        )
                    }
                    AnimatedVisibility(
                        visible = cancelVisible,
                        enter = scaleIn() + fadeIn(),
                        exit = scaleOut() + fadeOut(),
                    ) {
                        ExtendedFloatingActionButton(
                            onClick = {
                                chosen = null
                                vm.cancel()
                            },
                            icon = { Icon(Icons.Filled.Close, contentDescription = null) },
                            text = { Text(stringResource(R.string.action_cancel_transfer)) },
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            },
        ) { pad ->
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = { refresh() },
                modifier = Modifier.padding(top = pad.calculateTopPadding()).fillMaxSize(),
            ) {
                if (tab == Tab.Files) {
                    FileManager(
                        vm = vm,
                        contentPadding = PaddingValues(
                            start = 16.dp, end = 16.dp, top = 8.dp,
                            bottom = pad.calculateBottomPadding() + 16.dp,
                        ),
                        refreshKey = filesRefresh,
                    ) { TabToggle(tab) { vm.setTab(it) } }
                } else {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val minStageHeight = maxHeight * 0.7f
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp, end = 16.dp, top = 8.dp,
                                bottom = pad.calculateBottomPadding() + 96.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            item { TabToggle(tab) { vm.setTab(it) } }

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

                            if (tab == Tab.Send) {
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
                                                launchPicker()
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
        }

        state.incoming?.let { req ->
            IncomingSheet(
                req = req,
                onAccept = vm::accept,
                onDecline = vm::decline,
            )
        }

        // Ayarlar ve hakkında: Predictive Back önizlemeli tam ekran katman
        AnimatedVisibility(
            visible = showSettings,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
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

        // Dönen yıldız rozetli M3 Expressive splash ekranı
        AnimatedVisibility(
            visible = showSplash,
            enter = EnterTransition.None,
            exit = fadeOut(tween(340)) + scaleOut(tween(340), targetScale = 0.90f),
        ) {
            PhoneSplashOverlay()
        }
    }
}

@Composable
private fun PhoneSplashOverlay() {
    val scheme = MaterialTheme.colorScheme
    val spinTransition = rememberInfiniteTransition(label = "phoneSplashSpin")
    val spin by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 2200, easing = LinearEasing)),
        label = "spin",
    )
    val pop = remember { Animatable(0.75f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 340f))
    }
    val shape = remember { SplashPolygonShape(splashBadgePolygon) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.background),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(136.dp)
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = spin }
                    .clip(shape)
                    .background(scheme.primaryContainer),
            )
            SplashLogoGlyph(70.dp, scheme.onPrimaryContainer)
        }

        Text(
            text = "K-Share",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurfaceVariant.copy(alpha = 0.72f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 32.dp),
        )
    }
}

@Composable
private fun SplashLogoGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val stroke = w * 0.14f
        val inset = stroke / 2f + w * 0.1f
        val d = w - inset * 2f
        val tl = Offset(inset, inset)
        val sz = Size(d, d)
        drawArc(color, 200f, 100f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
        drawArc(color, 20f, 100f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
        drawCircle(color, radius = w * 0.09f, center = Offset(w / 2f, size.height / 2f))
    }
}

/** Seçiciden dönen tek ya da çoklu dosya adreslerini listeler. */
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
    val morphSpring = spring<Dp>(dampingRatio = 0.65f, stiffness = 480f)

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
private fun TabToggle(tab: Tab, onChange: (Tab) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            Tab.Send to stringResource(R.string.tab_send),
            Tab.Receive to stringResource(R.string.tab_receive),
            Tab.Files to stringResource(R.string.tab_files),
        ).forEach { (t, label) ->
            ToggleButton(
                checked = tab == t,
                onCheckedChange = { onChange(t) },
                modifier = Modifier.weight(1f),
            ) { Text(label) }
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
