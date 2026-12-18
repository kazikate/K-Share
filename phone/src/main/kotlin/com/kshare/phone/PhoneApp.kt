@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.kshare.phone

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kshare.core.FileActions
import com.kshare.core.FileStore
import com.kshare.core.KSharePermissions
import com.kshare.core.KShareViewModel
import com.kshare.core.Peer
import com.kshare.core.ShareState
import com.kshare.core.Stage
import com.kshare.core.Tab
import com.kshare.core.TransferItem
import com.kshare.core.WifiHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PhoneApp(vm: KShareViewModel, settings: AppSettings) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val tab by vm.tab.collectAsStateWithLifecycle()
    val deviceName by vm.deviceNameFlow.collectAsStateWithLifecycle()

    // Gönder/Al ekranlarında ekran açık kalır; yoksa Wi-Fi uykuya geçebilir
    val view = LocalView.current
    DisposableEffect(tab, settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn && tab != Tab.Files
        onDispose { view.keepScreenOn = false }
    }

    var showName by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    BackHandler(enabled = showSettings) { showSettings = false }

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
                // Seçim sürerken cihaz kaybolduysa gönderim başlamaz; listeden tekrar seçilir
                val live = vm.state.value.peers.firstOrNull { it.id == peer.id }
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

    // Reddedilme veya bağlantı hatasında seçili cihaz merkezde 5 sn hata metniyle bekler, sonra yerine oturur
    var errorExpired by remember(state.error, chosen) { mutableStateOf(false) }
    LaunchedEffect(state.error, chosen, phase, tab) {
        if (tab == Tab.Send && state.error != null && chosen != null && phase == Phase.Found) {
            delay(5_000)
            errorExpired = true
            chosen = null
        }
    }
    val holdingError = state.error != null && chosen != null && !errorExpired
    val stageError = if (errorExpired) null else state.error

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
                    IconButton(onClick = { showSettings = true }) {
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
                                    error = stageError,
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
        AlertDialog(
            onDismissRequest = vm::decline,
            title = { Text(stringResource(R.string.incoming_title, req.name)) },
            text = { Text(stringResource(R.string.incoming_code, req.code)) },
            confirmButton = { Button(onClick = vm::accept) { Text(stringResource(R.string.action_accept)) } },
            dismissButton = { TextButton(onClick = vm::decline) { Text(stringResource(R.string.action_decline)) } },
        )
    }

    // Ayarlar ve hakkında: ana ekranın üstüne tam ekran, yandan kayarak açılır
    AnimatedVisibility(
        visible = showSettings,
        enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
        exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
    ) {
        SettingsScreen(
            settings = settings,
            deviceName = deviceName,
            permissionsGranted = granted,
            onEditName = { showName = true },
            onBack = { showSettings = false },
        )
    }

    if (showName) {
        NameDialog(
            current = deviceName,
            onSave = { vm.setDeviceName(it); showName = false },
            onReset = { vm.resetDeviceName(); showName = false },
            onDismiss = { showName = false },
        )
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
        Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.padding(20.dp)) {
                Searching(stringResource(R.string.visible_as, deviceName))
            }
        }
    }
    if (state.isSlow && state.transfers.any { !it.finished }) item { SlowHint() }
    if (state.transfers.isNotEmpty()) {
        item { Text(stringResource(R.string.section_received), style = MaterialTheme.typography.titleMedium) }
        items(state.transfers, key = { it.id }) { TransferRow(it) }
    }
}

@Composable
private fun TransferRow(t: TransferItem) {
    val ctx = LocalContext.current
    val p by animateFloatAsState(targetValue = t.fraction, animationSpec = tween(300), label = "progress")
    val canOpen = t.finished && !t.sending && t.uri != null
    ElevatedCard(
        onClick = {
            val u = t.uri
            if (canOpen && u != null) {
                FileActions.openUri(ctx, Uri.parse(u), t.name)?.let {
                    Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            LinearWavyProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
            Text(
                when {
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
            )
        }
    }
}

@Composable
private fun NameDialog(
    current: String,
    onSave: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_device_name)) },
        text = {
            Column {
                Text(stringResource(R.string.device_name_hint), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value = text, onValueChange = { text = it.take(32) }, singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onSave(text) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = {
            Row {
                TextButton(onClick = onReset) { Text(stringResource(R.string.action_reset)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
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
