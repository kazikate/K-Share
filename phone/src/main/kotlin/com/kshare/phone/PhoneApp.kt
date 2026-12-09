@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.kshare.phone

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kshare.core.FileStore
import com.kshare.core.KSharePermissions
import com.kshare.core.KShareViewModel
import com.kshare.core.Peer
import com.kshare.core.ShareState
import com.kshare.core.Stage
import com.kshare.core.Tab
import com.kshare.core.TransferItem

@Composable
fun PhoneApp(vm: KShareViewModel) {
    val ctx = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val tab by vm.tab.collectAsStateWithLifecycle()
    val deviceName by vm.deviceNameFlow.collectAsStateWithLifecycle()
    var showName by remember { mutableStateOf(false) }

    var granted by remember { mutableStateOf(KSharePermissions.granted(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted = KSharePermissions.granted(ctx) }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> if (uris.isNotEmpty()) vm.setSelected(uris) }

    LaunchedEffect(Unit) { if (!granted) permLauncher.launch(KSharePermissions.required()) }
    LaunchedEffect(granted, tab) {
        if (tab == Tab.Files) {
            vm.stop()
        } else if (granted) {
            if (tab == Tab.Send) vm.startSending() else vm.startReceiving()
        }
    }

    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("K-Share") },
                subtitle = {
                    Text(
                        when (tab) {
                            Tab.Send -> "Yakındaki cihaza gönder"
                            Tab.Receive -> "Görünürsün: $deviceName"
                            Tab.Files -> "Dosya yöneticisi"
                        },
                    )
                },
                actions = {
                    IconButton(onClick = { showName = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Cihaz adı")
                    }
                },
                scrollBehavior = scroll,
            )
        },
        floatingActionButton = {
            if (tab == Tab.Send) {
                ExtendedFloatingActionButton(
                    onClick = { picker.launch(arrayOf("*/*")) },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = {
                        Text(if (selected.isEmpty()) "Dosya seç" else "${selected.size} dosya seçildi")
                    },
                )
            }
        },
    ) { pad ->
        if (tab == Tab.Files) {
            FileManager(
                vm = vm,
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 8.dp,
                    bottom = pad.calculateBottomPadding() + 16.dp,
                ),
            ) { TabToggle(tab) { vm.setTab(it) } }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 8.dp,
                    bottom = pad.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { TabToggle(tab) { vm.setTab(it) } }

                if (!granted) {
                    item {
                        Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Yakındaki cihazları bulmak için izin gerekli", style = MaterialTheme.typography.titleMedium)
                                Button(onClick = { permLauncher.launch(KSharePermissions.required()) }) { Text("İzin ver") }
                            }
                        }
                    }
                }
                state.error?.let { err ->
                    item { Text(err, color = MaterialTheme.colorScheme.error) }
                }

                when (tab) {
                    Tab.Send -> sendItems(state, selected, onPeer = { vm.sendTo(it) }, onAgain = { vm.startSending() })
                    Tab.Receive -> receiveItems(state, deviceName)
                    Tab.Files -> Unit
                }
            }
        }
    }

    state.incoming?.let { req ->
        AlertDialog(
            onDismissRequest = vm::decline,
            title = { Text("${req.name} dosya göndermek istiyor") },
            text = { Text("Eşleşme kodu: ${req.code}") },
            confirmButton = { Button(onClick = vm::accept) { Text("Kabul et") } },
            dismissButton = { TextButton(onClick = vm::decline) { Text("Reddet") } },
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

private fun LazyListScope.sendItems(
    state: ShareState,
    selected: List<Uri>,
    onPeer: (Peer) -> Unit,
    onAgain: () -> Unit,
) {
    val inTransfer = state.stage == Stage.Connecting || state.stage == Stage.Transferring || state.stage == Stage.Done
    if (inTransfer) {
        if (state.stage == Stage.Connecting) item { Searching("Bağlanıyor…") }
        items(state.transfers, key = { it.id }) { TransferRow(it) }
        if (state.stage == Stage.Done) {
            item {
                Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Gönderildi (${state.sentCount} dosya)", style = MaterialTheme.typography.titleMedium)
                        Button(onClick = onAgain) { Text("Yeni gönderim") }
                    }
                }
            }
        }
    } else {
        item { Text("Yakındaki cihazlar", style = MaterialTheme.typography.titleMedium) }
        if (state.peers.isEmpty()) {
            item { Searching("Aranıyor… Diğer cihazda K-Share'i “Al” modunda aç.") }
        }
        if (selected.isEmpty()) {
            item { Text("Önce göndermek için dosya seç.", style = MaterialTheme.typography.bodyMedium) }
        }
        items(state.peers, key = { it.id }) { peer ->
            PeerCard(peer, enabled = selected.isNotEmpty()) { onPeer(peer) }
        }
    }
}

private fun LazyListScope.receiveItems(state: ShareState, deviceName: String) {
    item {
        Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.padding(20.dp)) {
                Searching("Görünürsün: $deviceName")
            }
        }
    }
    if (state.transfers.isNotEmpty()) {
        item { Text("Alınanlar", style = MaterialTheme.typography.titleMedium) }
        items(state.transfers, key = { it.id }) { TransferRow(it) }
    }
}

@Composable
private fun TransferRow(t: TransferItem) {
    val p by animateFloatAsState(targetValue = t.fraction, animationSpec = tween(300), label = "progress")
    ElevatedCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            LinearWavyProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
            Text(
                if (t.total > 0) {
                    "${FileStore.sizeText(if (t.finished) t.total else t.done)} / ${FileStore.sizeText(t.total)}  •  %${(t.fraction * 100).toInt()}"
                } else {
                    "Bekleniyor…"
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
        title = { Text("Cihaz adı") },
        text = {
            Column {
                Text("Diğer cihazlarda bu adla görünürsün.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value = text, onValueChange = { text = it.take(32) }, singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onSave(text) }) { Text("Kaydet") } },
        dismissButton = {
            Row {
                TextButton(onClick = onReset) { Text("Sıfırla") }
                TextButton(onClick = onDismiss) { Text("İptal") }
            }
        },
    )
}

@Composable
private fun TabToggle(tab: Tab, onChange: (Tab) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Tab.Send to "Gönder", Tab.Receive to "Al", Tab.Files to "Dosyalar").forEach { (t, label) ->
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
private fun PeerCard(peer: Peer, enabled: Boolean, onClick: () -> Unit) {
    ElevatedCard(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(MaterialShapes.Cookie9Sided.toShape())
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Share, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column {
                Text(peer.name, style = MaterialTheme.typography.titleMedium)
                Text("Dokun ve gönder", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
