package com.kshare.wear

import android.graphics.Bitmap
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.*
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.kshare.core.FileActions
import com.kshare.core.FileBrowser
import com.kshare.core.FileEntry
import com.kshare.core.FileStore
import com.kshare.core.IncomingRequest
import com.kshare.core.KSharePermissions
import com.kshare.core.KShareViewModel
import com.kshare.core.Peer
import com.kshare.core.ShareState
import com.kshare.core.Stage
import com.kshare.core.Thumbs
import com.kshare.core.TransferItem
import com.kshare.core.WifiHelper
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private enum class Screen { Home, Pick, Peers, Receive, Files, Name }

@Composable
fun WearApp(vm: KShareViewModel) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val state by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val name by vm.deviceNameFlow.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf(Screen.Home) }
    var granted by remember { mutableStateOf(KSharePermissions.granted(ctx)) }
    var wifiOn by remember { mutableStateOf(WifiHelper.isEnabled(ctx)) }
    var resumeTick by remember { mutableIntStateOf(0) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted = KSharePermissions.granted(ctx) }

    LaunchedEffect(Unit) {
        if (!granted) permLauncher.launch(KSharePermissions.required() + mediaPermissions())
    }

    // Gönder/Al ekranlarında ekran açık kalır; yoksa saat Wi-Fi'yi uykuya alıyor
    DisposableEffect(screen) {
        view.keepScreenOn = screen == Screen.Peers || screen == Screen.Receive
        onDispose { view.keepScreenOn = false }
    }

    // Wi-Fi ayarlarından dönünce Wi-Fi durumunu yenile ve bağlantıyı yeniden başlat
    LifecycleResumeEffect(Unit) {
        wifiOn = WifiHelper.isEnabled(ctx)
        resumeTick++
        onPauseOrDispose { }
    }
    LaunchedEffect(screen, granted, resumeTick) {
        if (!granted) return@LaunchedEffect
        val s = vm.state.value.stage
        val idle = s == Stage.Idle || s == Stage.Advertising || s == Stage.Discovering
        if (idle && screen == Screen.Peers) vm.startSending()
        if (idle && screen == Screen.Receive) vm.startReceiving()
    }

    BackHandler(enabled = screen != Screen.Home) {
        vm.stop()
        screen = Screen.Home
    }

    // timeText = {} → üstteki saat/durum çubuğu kalkar
    AppScaffold(timeText = {}) {
        when (screen) {
            Screen.Home -> HomeScreen(
                name = name,
                wifiOn = wifiOn,
                onWifi = { openWifi(ctx) },
                onSend = { screen = Screen.Pick },
                onReceive = { screen = Screen.Receive },
                onFiles = { screen = Screen.Files },
                onName = { screen = Screen.Name },
            )
            Screen.Pick -> PickScreen(
                selected = selected,
                onToggle = vm::toggle,
                onNext = { screen = Screen.Peers },
            )
            Screen.Peers -> PeersScreen(
                state = state,
                onPick = vm::sendTo,
                onRetry = { vm.startSending() },
                onDone = { vm.stop(); screen = Screen.Home },
            )
            Screen.Receive -> ReceiveScreen(
                state = state,
                name = name,
                onAccept = vm::accept,
                onDecline = vm::decline,
            )
            Screen.Files -> FilesScreen(
                onSendUri = { uri -> vm.selectOnly(uri); screen = Screen.Peers },
            )
            Screen.Name -> NameScreen(
                current = name,
                onSave = { vm.setDeviceName(it); screen = Screen.Home },
                onReset = { vm.resetDeviceName(); screen = Screen.Home },
            )
        }
    }
}

private fun openWifi(ctx: android.content.Context) {
    if (!WifiHelper.openSettings(ctx)) {
        Toast.makeText(ctx, "Wi-Fi ayarları açılamadı", Toast.LENGTH_SHORT).show()
    }
}

// ---------- ortak parçalar ----------

@Composable
private fun ListScreen(
    edgeButton: (@Composable BoxScope.() -> Unit)? = null,
    content: TransformingLazyColumnScope.(TransformationSpec) -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    // Liste sonunda boşluk: en alttaki öğe ortaya kadar kayabilsin
    val trailing = (LocalConfiguration.current.screenHeightDp * 0.38f).dp
    val body: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit = { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            content(this, spec)
            item { Spacer(Modifier.height(trailing)) }
        }
    }
    // scrollIndicator = {} → sağdaki kaydırma göstergesi kalkar
    if (edgeButton != null) {
        ScreenScaffold(scrollState = listState, scrollIndicator = {}, edgeButton = edgeButton) { body(it) }
    } else {
        ScreenScaffold(scrollState = listState, scrollIndicator = {}) { body(it) }
    }
}

@Composable
private fun TransformingLazyColumnItemScope.KHeader(spec: TransformationSpec, text: String) {
    ListHeader(
        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
        transformation = SurfaceTransformation(spec),
    ) { Text(text) }
}

@Composable
private fun TransformingLazyColumnItemScope.KButton(
    spec: TransformationSpec,
    onClick: () -> Unit,
    tonal: Boolean = false,
    icon: (@Composable BoxScope.() -> Unit)? = null,
    secondary: (@Composable RowScope.() -> Unit)? = null,
    label: @Composable RowScope.() -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
        colors = if (tonal) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors(),
        transformation = SurfaceTransformation(spec),
        icon = icon,
        secondaryLabel = secondary,
        label = label,
    )
}

/** Ortada dönen şekil + başlık. */
@Composable
private fun LoaderView(title: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ExpressiveLoader(Modifier.size(120.dp))
            Spacer(Modifier.height(10.dp))
            Text(title, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Dosya pill'i: solda simge (resim/APK simgesi) + üstünde dim'li yüzde. */
@Composable
private fun TransformingLazyColumnItemScope.FilePill(spec: TransformationSpec, t: TransferItem) {
    val ctx = LocalContext.current
    val thumb by produceState<Bitmap?>(initialValue = null, t.uri) {
        val u = t.uri
        value = if (u == null) null else withContext(Dispatchers.IO) {
            Thumbs.load(ctx, Uri.parse(u), t.name, 96)
        }
    }
    val pct = (t.fraction * 100).toInt()
    val sizeLine = when {
        t.total <= 0 -> "…"
        t.finished -> FileStore.sizeText(t.total)
        else -> "${FileStore.sizeText(t.done)} / ${FileStore.sizeText(t.total)}"
    }

    Button(
        onClick = {},
        modifier = Modifier
            .fillMaxWidth()
            .transformedHeight(this, spec)
            .padding(horizontal = 4.dp),
        colors = ButtonDefaults.filledTonalButtonColors(),
        transformation = SurfaceTransformation(spec),
        icon = {
            Box(Modifier.size(42.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
                val bmp = thumb
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            t.name.substringAfterLast('.', "?").take(4).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                        )
                    }
                }
                // dim + yüzde / tamamlandı işareti
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (t.finished) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    } else {
                        Text("%$pct", style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
                    }
                }
            }
        },
        secondaryLabel = { Text(sizeLine, maxLines = 1) },
        label = { Text(t.name, maxLines = 1) },
    )
}

/** Alma ekranı: dosya pill'leri + çerçevede canlı genel ilerleme çubuğu. */
@Composable
private fun TransferView(state: ShareState) {
    val ctx = LocalContext.current
    val active = state.stage == Stage.Transferring && state.transfers.any { !it.finished }
    val allDone = state.transfers.isNotEmpty() && state.transfers.all { it.finished }

    // Bitince çubuk önce %100'e dolar, sonra kaybolur
    val progress by animateFloatAsState(
        targetValue = if (allDone) 1f else state.overall,
        animationSpec = tween(250),
        label = "overall",
    )
    var showBar by remember { mutableStateOf(true) }
    LaunchedEffect(active) {
        if (active) {
            showBar = true
        } else {
            delay(900)
            showBar = false
        }
    }

    val pct = (state.overall * 100).toInt()
    val headerText = if (active) "Alınıyor %$pct" else "Tamamlandı"

    Box(Modifier.fillMaxSize()) {
        // Liste, çerçevedeki çubuğun içine kırpılır; içerik çubuğa değmez
        Box(Modifier.fillMaxSize().padding(9.dp).clip(CircleShape)) {
            ListScreen { spec ->
                item { KHeader(spec, headerText) }
                if (state.isSlow && active) {
                    item {
                        Text(
                            "Bluetooth ile gidiyor, yavaş. Wi-Fi'yi kapatıp aç ve telefonla aynı ağa bağla.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                        )
                    }
                    item {
                        KButton(spec, onClick = { openWifi(ctx) }, tonal = true, label = { Text("Wi-Fi ayarları") })
                    }
                }
                for (t in state.transfers) {
                    item(key = t.id) { FilePill(spec, t) }
                }
            }
        }
        AnimatedVisibility(visible = showBar, enter = fadeIn(), exit = fadeOut()) {
            BezelProgress(progress = progress, modifier = Modifier.fillMaxSize())
        }
    }
}

// ---------- ekranlar ----------

@Composable
private fun HomeScreen(
    name: String,
    wifiOn: Boolean,
    onWifi: () -> Unit,
    onSend: () -> Unit,
    onReceive: () -> Unit,
    onFiles: () -> Unit,
    onName: () -> Unit,
) {
    ListScreen { spec ->
        item { KHeader(spec, "K-Share") }
        item {
            KButton(
                spec, onClick = onWifi, tonal = true,
                secondary = { Text("Dokun: Wi-Fi'yi yenile") },
                label = { Text(if (wifiOn) "Wi-Fi açık" else "Wi-Fi kapalı") },
            )
        }
        item {
            KButton(
                spec, onClick = onSend,
                icon = { Icon(Icons.Filled.Share, contentDescription = null) },
                secondary = { Text("Telefona yolla") },
                label = { Text("Gönder") },
            )
        }
        item {
            KButton(
                spec, onClick = onReceive, tonal = true,
                icon = { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null) },
                secondary = { Text("Telefondan al") },
                label = { Text("Al") },
            )
        }
        item {
            KButton(
                spec, onClick = onFiles, tonal = true,
                icon = { Icon(Icons.Filled.Menu, contentDescription = null) },
                secondary = { Text("Tüm dosyalar") },
                label = { Text("Dosyalar") },
            )
        }
        item {
            KButton(
                spec, onClick = onName, tonal = true,
                icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                secondary = { Text(name, maxLines = 1) },
                label = { Text("Cihaz adı") },
            )
        }
    }
}

@Composable
private fun PickScreen(
    selected: List<Uri>,
    onToggle: (Uri) -> Unit,
    onNext: () -> Unit,
) {
    val ctx = LocalContext.current
    val files = remember { loadRecentFiles(ctx) }
    ListScreen(
        edgeButton = {
            EdgeButton(onClick = onNext, enabled = selected.isNotEmpty()) { Text("Devam (${selected.size})") }
        },
    ) { spec ->
        item { KHeader(spec, "Dosya seç") }
        if (files.isEmpty()) {
            item {
                Text(
                    "Dosya bulunamadı. Medya iznini kontrol et ya da Dosyalar'dan gönder.",
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        for (f in files) {
            item {
                val sel = f.uri in selected
                KButton(
                    spec, onClick = { onToggle(f.uri) }, tonal = !sel,
                    icon = { if (sel) Icon(Icons.Filled.Check, contentDescription = null) },
                    secondary = { Text(formatSize(f.size)) },
                    label = { Text(f.name, maxLines = 1) },
                )
            }
        }
    }
}

@Composable
private fun PeersScreen(
    state: ShareState,
    onPick: (Peer) -> Unit,
    onRetry: () -> Unit,
    onDone: () -> Unit,
) {
    var chosen by remember { mutableStateOf<Peer?>(null) }
    var timedOut by remember { mutableStateOf(false) }
    var searchKey by remember { mutableIntStateOf(0) }
    val latest by rememberUpdatedState(state)

    // 10 saniyede cihaz çıkmazsa "bulunamadı"
    LaunchedEffect(searchKey) {
        timedOut = false
        delay(10_000)
        if (latest.peers.isEmpty()) timedOut = true
    }

    val phase = when {
        state.stage == Stage.Done -> WPhase.Done
        state.stage == Stage.Connecting -> WPhase.Connecting
        state.stage == Stage.Transferring ->
            if (state.transfers.isEmpty()) WPhase.Connecting else WPhase.Sending
        state.peers.isNotEmpty() -> WPhase.Found
        timedOut -> WPhase.NotFound
        else -> WPhase.Searching
    }

    if (phase == WPhase.Found && state.peers.size > 1) {
        ListScreen { spec ->
            item { KHeader(spec, "Cihaz seç") }
            for (p in state.peers) {
                item {
                    KButton(spec, onClick = { chosen = p; onPick(p) }, label = { Text(p.name, maxLines = 1) })
                }
            }
        }
    } else {
        WearPeerStage(
            phase = phase,
            peerName = (chosen ?: state.peers.firstOrNull())?.name,
            progress = state.overall,
            slow = state.isSlow && phase == WPhase.Sending,
            error = state.error,
            onTap = { state.peers.firstOrNull()?.let { chosen = it; onPick(it) } },
            onRetry = { chosen = null; searchKey++; onRetry() },
            onDone = onDone,
        )
    }
}

@Composable
private fun ReceiveScreen(state: ShareState, name: String, onAccept: () -> Unit, onDecline: () -> Unit) {
    val inc = state.incoming
    val hasTransfers = state.transfers.isNotEmpty()
    if (inc != null) {
        IncomingView(inc, onAccept, onDecline)
    } else {
        Box(Modifier.fillMaxSize()) {
            // Dosya gelmeye başlayınca animasyon küçülüp kaybolur
            AnimatedVisibility(
                visible = !hasTransfers,
                enter = fadeIn(),
                exit = fadeOut(tween(250)) + scaleOut(animationSpec = tween(350), targetScale = 0.3f),
            ) { LoaderView("Görünürsün\n$name") }
            // ...ve yerine dosya pill'leri gelir
            AnimatedVisibility(
                visible = hasTransfers,
                enter = fadeIn(tween(350, delayMillis = 150)) +
                    scaleIn(animationSpec = tween(350, delayMillis = 150), initialScale = 0.85f),
                exit = fadeOut(),
            ) { TransferView(state) }
        }
    }
}

@Composable
private fun IncomingView(inc: IncomingRequest, onAccept: () -> Unit, onDecline: () -> Unit) {
    ListScreen { spec ->
        item {
            Column(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ExpressiveLoader(Modifier.size(72.dp))
                Spacer(Modifier.height(8.dp))
                Text("${inc.name} dosya göndermek istiyor", textAlign = TextAlign.Center)
                Text("Kod: ${inc.code}", style = MaterialTheme.typography.labelMedium)
            }
        }
        item { KButton(spec, onClick = onAccept, label = { Text("Kabul et") }) }
        item { KButton(spec, onClick = onDecline, tonal = true, label = { Text("Reddet") }) }
    }
}

@Composable
private fun FilesScreen(onSendUri: (Uri) -> Unit) {
    val ctx = LocalContext.current
    val root = remember { FileBrowser.root }
    var access by remember { mutableStateOf(FileBrowser.hasAllFilesAccess()) }
    var dir by remember { mutableStateOf(root) }
    var detail by remember { mutableStateOf<File?>(null) }
    var tick by remember { mutableIntStateOf(0) }

    LifecycleResumeEffect(Unit) {
        access = FileBrowser.hasAllFilesAccess()
        tick++
        onPauseOrDispose { }
    }
    BackHandler(enabled = detail != null || dir != root) {
        if (detail != null) detail = null else dir = dir.parentFile ?: root
    }
    val entries by produceState<List<FileEntry>?>(initialValue = null, dir, tick) {
        value = withContext(Dispatchers.IO) { FileBrowser.list(dir) }
    }

    val d = detail
    if (d != null) {
        val isApk = d.name.endsWith(".apk", ignoreCase = true)
        ListScreen { spec ->
            item { KHeader(spec, "Dosya") }
            item {
                Text(d.name, textAlign = TextAlign.Center, maxLines = 3, modifier = Modifier.fillMaxWidth())
            }
            item {
                KButton(
                    spec,
                    onClick = {
                        FileActions.open(ctx, d)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
                    },
                    icon = { Icon(Icons.Filled.Check, contentDescription = null) },
                    label = { Text(if (isApk) "Yükle" else "Aç") },
                )
            }
            item {
                KButton(
                    spec, onClick = { onSendUri(Uri.fromFile(d)) }, tonal = true,
                    icon = { Icon(Icons.Filled.Share, contentDescription = null) },
                    label = { Text("Telefona gönder") },
                )
            }
            item {
                KButton(
                    spec, onClick = { FileBrowser.delete(d); detail = null; tick++ }, tonal = true,
                    icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                    label = { Text("Sil") },
                )
            }
        }
    } else {
        ListScreen { spec ->
            item { KHeader(spec, if (dir == root) "Depolama" else dir.name) }
            if (!access) {
                item {
                    KButton(
                        spec,
                        onClick = {
                            if (!FileBrowser.requestAccess(ctx)) {
                                Toast.makeText(
                                    ctx,
                                    "Bu saatte izin ekranı yok. K-Share klasörü yine de çalışır.",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        },
                        tonal = true,
                        icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                        secondary = { Text("Tüm dosyaları gör") },
                        label = { Text("Erişim ver") },
                    )
                }
            }
            if (dir == root) {
                item {
                    KButton(
                        spec,
                        onClick = { dir = File(root, "Download/K-Share") },
                        icon = { Icon(Icons.Filled.Menu, contentDescription = null) },
                        secondary = { Text("Alınan dosyalar") },
                        label = { Text("K-Share klasörü") },
                    )
                }
            }
            val list = entries
            if (list == null) {
                item { Text("Yükleniyor…", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            } else if (list.isEmpty()) {
                item { Text("Boş ya da erişim yok", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            } else {
                for (e in list) {
                    item(key = e.file.path) {
                        KButton(
                            spec,
                            onClick = { if (e.isDir) dir = e.file else detail = e.file },
                            tonal = true,
                            secondary = { Text(if (e.isDir) "Klasör" else FileStore.sizeText(e.size), maxLines = 1) },
                            label = { Text(e.name, maxLines = 1) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NameScreen(current: String, onSave: (String) -> Unit, onReset: () -> Unit) {
    var text by remember { mutableStateOf(current) }
    ListScreen(
        edgeButton = { EdgeButton(onClick = { onSave(text) }) { Text("Kaydet") } },
    ) { spec ->
        item { KHeader(spec, "Cihaz adı") }
        item {
            BasicTextField(
                value = text,
                onValueChange = { text = it.take(32) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        item { KButton(spec, onClick = onReset, tonal = true, label = { Text("Sıfırla") }) }
    }
}
