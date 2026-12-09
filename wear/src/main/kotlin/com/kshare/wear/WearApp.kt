package com.kshare.wear

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.*
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.kshare.core.FileStore
import com.kshare.core.KSharePermissions
import com.kshare.core.KShareViewModel
import com.kshare.core.Peer
import com.kshare.core.SavedFile
import com.kshare.core.ShareState
import com.kshare.core.Stage

private enum class Screen { Home, Pick, Peers, Receive, Saved, Name }

@Composable
fun WearApp(vm: KShareViewModel) {
    val ctx = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val files by vm.files.collectAsStateWithLifecycle()
    val name by vm.deviceNameFlow.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf(Screen.Home) }
    var granted by remember { mutableStateOf(KSharePermissions.granted(ctx)) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted = KSharePermissions.granted(ctx) }

    LaunchedEffect(Unit) {
        if (!granted) permLauncher.launch(KSharePermissions.required() + mediaPermissions())
    }
    LaunchedEffect(screen, granted) {
        if (!granted) return@LaunchedEffect
        when (screen) {
            Screen.Peers -> vm.startSending()
            Screen.Receive -> vm.startReceiving()
            else -> Unit
        }
    }
    LaunchedEffect(state.received.size) { vm.refreshFiles() }
    BackHandler(enabled = screen != Screen.Home) {
        vm.stop()
        screen = Screen.Home
    }

    AppScaffold {
        when (screen) {
            Screen.Home -> HomeScreen(
                name = name,
                onSend = { screen = Screen.Pick },
                onReceive = { screen = Screen.Receive },
                onFiles = { screen = Screen.Saved },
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
                onDone = { vm.stop(); screen = Screen.Home },
            )
            Screen.Receive -> ReceiveScreen(
                state = state,
                name = name,
                onAccept = vm::accept,
                onDecline = vm::decline,
            )
            Screen.Saved -> SavedScreen(
                files = files,
                onRefresh = vm::refreshFiles,
                onSend = { f -> vm.selectOnly(f.uri); screen = Screen.Peers },
                onDelete = vm::deleteFile,
            )
            Screen.Name -> NameScreen(
                current = name,
                onSave = { vm.setDeviceName(it); screen = Screen.Home },
                onReset = { vm.resetDeviceName(); screen = Screen.Home },
            )
        }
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
    val body: @Composable (PaddingValues) -> Unit = { padding ->
        TransformingLazyColumn(state = listState, contentPadding = padding) { content(this, spec) }
    }
    if (edgeButton != null) {
        ScreenScaffold(scrollState = listState, edgeButton = edgeButton) { body(it) }
    } else {
        ScreenScaffold(scrollState = listState) { body(it) }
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

/** Ortada dönen şekil + dosya adı; istenirse ekran çerçevesinde ilerleme çubuğu. */
@Composable
private fun TransferView(title: String, fraction: Float?, showBezel: Boolean) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            ExpressiveLoader(Modifier.size(104.dp))
            Spacer(Modifier.height(10.dp))
            Text(title, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (fraction != null) {
                Text("%${(fraction * 100).toInt()}", style = MaterialTheme.typography.labelMedium)
            }
        }
        if (showBezel && fraction != null) {
            CircularProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxSize().padding(2.dp))
        }
    }
}

// ---------- ekranlar ----------

@Composable
private fun HomeScreen(
    name: String,
    onSend: () -> Unit,
    onReceive: () -> Unit,
    onFiles: () -> Unit,
    onName: () -> Unit,
) {
    ListScreen { spec ->
        item { KHeader(spec, "K-Share") }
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
    selected: List<android.net.Uri>,
    onToggle: (android.net.Uri) -> Unit,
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
                    "Dosya bulunamadı. Medya iznini kontrol et.",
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
private fun PeersScreen(state: ShareState, onPick: (Peer) -> Unit, onDone: () -> Unit) {
    when (state.stage) {
        Stage.Connecting, Stage.Transferring -> TransferView(
            title = if (state.stage == Stage.Connecting) "Bağlanıyor…" else state.progress?.fileName ?: "Gönderiliyor…",
            fraction = state.progress?.fraction,
            showBezel = true,
        )
        Stage.Done -> ListScreen(
            edgeButton = { EdgeButton(onClick = onDone) { Text("Bitti") } },
        ) { spec ->
            item { KHeader(spec, "Gönderildi") }
            item {
                Text("${state.sentCount} dosya", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
        else -> ListScreen { spec ->
            item { KHeader(spec, "Cihaz seç") }
            if (state.peers.isEmpty()) {
                item {
                    Text(
                        "Aranıyor… Telefonda K-Share'i “Al” modunda aç.",
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            for (p in state.peers) {
                item { KButton(spec, onClick = { onPick(p) }, label = { Text(p.name, maxLines = 1) }) }
            }
            state.error?.let { err ->
                item { Text(err, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            }
        }
    }
}

@Composable
private fun ReceiveScreen(state: ShareState, name: String, onAccept: () -> Unit, onDecline: () -> Unit) {
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val scrolled by remember { derivedStateOf { listState.canScrollBackward } }

    val inc = state.incoming
    val busy = state.stage == Stage.Transferring
    val fraction = state.progress?.fraction
    val title = when {
        inc != null -> "${inc.name} dosya göndermek istiyor"
        busy -> state.progress?.fileName ?: "Alınıyor…"
        else -> "Görünürsün\n$name"
    }
    val heroHeight = (LocalConfiguration.current.screenHeightDp * 0.8f).dp

    Box(Modifier.fillMaxSize()) {
        ScreenScaffold(scrollState = listState) { padding ->
            TransformingLazyColumn(state = listState, contentPadding = padding) {
                item {
                    Column(
                        Modifier.fillMaxWidth().height(heroHeight),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        ExpressiveLoader(Modifier.size(120.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(
                            title,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                        if (inc != null) {
                            Text("Kod: ${inc.code}", style = MaterialTheme.typography.labelMedium)
                        } else if (busy && fraction != null) {
                            Text("%${(fraction * 100).toInt()}", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                if (inc != null) {
                    item { KButton(spec, onClick = onAccept, label = { Text("Kabul et") }) }
                    item { KButton(spec, onClick = onDecline, tonal = true, label = { Text("Reddet") }) }
                }
                if (busy && state.progress != null) {
                    item {
                        KButton(
                            spec, onClick = {}, tonal = true,
                            secondary = { Text("%${((fraction ?: 0f) * 100).toInt()}") },
                            label = { Text(state.progress?.fileName ?: "", maxLines = 1) },
                        )
                    }
                }
                if (state.received.isNotEmpty()) {
                    item { KHeader(spec, "Alınanlar") }
                    for (f in state.received) {
                        item {
                            KButton(
                                spec, onClick = {}, tonal = true,
                                icon = { Icon(Icons.Filled.Check, contentDescription = null) },
                                label = { Text(f.name, maxLines = 1) },
                            )
                        }
                    }
                }
                state.error?.let { err ->
                    item { Text(err, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
                }
            }
        }
        AnimatedVisibility(
            visible = scrolled && busy && fraction != null,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            CircularProgressIndicator(
                progress = { fraction ?: 0f },
                modifier = Modifier.fillMaxSize().padding(2.dp),
            )
        }
    }
}

@Composable
private fun SavedScreen(
    files: List<SavedFile>,
    onRefresh: () -> Unit,
    onSend: (SavedFile) -> Unit,
    onDelete: (SavedFile) -> Unit,
) {
    var detail by remember { mutableStateOf<SavedFile?>(null) }
    LaunchedEffect(Unit) { onRefresh() }
    BackHandler(enabled = detail != null) { detail = null }

    val d = detail
    if (d == null) {
        ListScreen { spec ->
            item { KHeader(spec, "Dosyalar") }
            if (files.isEmpty()) {
                item {
                    Text("Alınmış dosya yok", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            }
            for (f in files) {
                item {
                    KButton(
                        spec, onClick = { detail = f }, tonal = true,
                        secondary = { Text(FileStore.sizeText(f.size)) },
                        label = { Text(f.name, maxLines = 1) },
                    )
                }
            }
        }
    } else {
        ListScreen { spec ->
            item { KHeader(spec, "Dosya") }
            item {
                Text(d.name, textAlign = TextAlign.Center, maxLines = 3, modifier = Modifier.fillMaxWidth())
            }
            item {
                KButton(
                    spec, onClick = { onSend(d) },
                    icon = { Icon(Icons.Filled.Share, contentDescription = null) },
                    label = { Text("Telefona gönder") },
                )
            }
            item {
                KButton(
                    spec, onClick = { onDelete(d); detail = null }, tonal = true,
                    icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                    label = { Text("Sil") },
                )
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
