@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.kshare.phone

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kshare.core.FileStore
import com.kshare.core.KSharePermissions
import com.kshare.core.KShareViewModel
import com.kshare.core.Peer
import com.kshare.core.SavedFile
import com.kshare.core.ShareState
import com.kshare.core.Stage
import com.kshare.core.Tab

@Composable
fun PhoneApp(vm: KShareViewModel) {
    val ctx = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val tab by vm.tab.collectAsStateWithLifecycle()
    val files by vm.files.collectAsStateWithLifecycle()
    val deviceName by vm.deviceNameFlow.collectAsStateWithLifecycle()
    var showName by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<SavedFile?>(null) }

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
            vm.refreshFiles()
        } else if (granted) {
            if (tab == Tab.Send) vm.startSending() else vm.startReceiving()
        }
    }
    LaunchedEffect(state.received.size) { vm.refreshFiles() }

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
                            Tab.Files -> "Alınan dosyalar"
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
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 8.dp,
                bottom = pad.calculateBottomPadding() + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { TabToggle(tab) { vm.setTab(it) } }

            if (!granted && tab != Tab.Files) {
                item {
                    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Yakındaki cihazları bulmak için izin gerekli", style = MaterialTheme.typography.titleMedium)
                            Button(onClick = { permLauncher.launch(KSharePermissions.required()) }) { Text("İzin ver") }
                        }
                    }
                }
            }
            if (tab != Tab.Files) {
                state.error?.let { err ->
                    item { Text(err, color = MaterialTheme.colorScheme.error) }
                }
            }

            when (tab) {
                Tab.Send -> sendItems(state, selected, onPeer = { vm.sendTo(it) }, onAgain = { vm.startSending() })
                Tab.Receive -> receiveItems(state, deviceName)
                Tab.Files -> fileItems(
                    files,
                    onOpen = { openFile(ctx, it) },
                    onShare = { shareFile(ctx, it) },
                    onDelete = { toDelete = it },
                )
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

    toDelete?.let { f ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Silinsin mi?") },
            text = { Text(f.name) },
            confirmButton = { Button(onClick = { vm.deleteFile(f); toDelete = null }) { Text("Sil") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("İptal") } },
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
    if (state.stage == Stage.Connecting || state.stage == Stage.Transferring || state.stage == Stage.Done) {
        item { TransferCard(state, onAgain) }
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
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.stage == Stage.Transferring) {
                    Text(state.progress?.fileName ?: "Alınıyor…", style = MaterialTheme.typography.titleMedium)
                    LinearWavyProgressIndicator(
                        progress = { state.progress?.fraction ?: 0f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Searching("Görünürsün: $deviceName")
                }
            }
        }
    }
    if (state.received.isNotEmpty()) {
        item { Text("Alınanlar", style = MaterialTheme.typography.titleMedium) }
        items(state.received, key = { it.time.toString() + it.name }) { f ->
            ElevatedCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                Text(f.name, Modifier.padding(16.dp))
            }
        }
    }
}

private fun LazyListScope.fileItems(
    files: List<SavedFile>,
    onOpen: (SavedFile) -> Unit,
    onShare: (SavedFile) -> Unit,
    onDelete: (SavedFile) -> Unit,
) {
    if (files.isEmpty()) {
        item {
            Text(
                "Henüz alınmış dosya yok. Alınan dosyalar İndirilenler/K-Share klasörüne kaydedilir.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    items(files, key = { it.uri.toString() }) { f ->
        ElevatedCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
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
                        Text(
                            f.name.substringAfterLast('.', "?").take(4).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Column {
                        Text(f.name, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                        Text(FileStore.sizeText(f.size), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { onOpen(f) }) { Text("Aç") }
                    TextButton(onClick = { onShare(f) }) { Text("Paylaş") }
                    TextButton(
                        onClick = { onDelete(f) },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Sil") }
                }
            }
        }
    }
}

private fun openFile(ctx: Context, f: SavedFile) {
    val mime = ctx.contentResolver.getType(f.uri) ?: "*/*"
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(f.uri, mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        ctx.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(ctx, "Bu dosyayı açacak uygulama yok", Toast.LENGTH_SHORT).show()
    }
}

private fun shareFile(ctx: Context, f: SavedFile) {
    val mime = ctx.contentResolver.getType(f.uri) ?: "*/*"
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, f.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(intent, null))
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

@Composable
private fun TransferCard(state: ShareState, onAgain: () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.stage == Stage.Done) {
                Text("Gönderildi (${state.sentCount} dosya)", style = MaterialTheme.typography.titleMedium)
                Button(onClick = onAgain) { Text("Yeni gönderim") }
            } else {
                Text(
                    if (state.stage == Stage.Connecting) "Bağlanıyor…" else state.progress?.fileName ?: "Gönderiliyor…",
                    style = MaterialTheme.typography.titleMedium,
                )
                LinearWavyProgressIndicator(
                    progress = { state.progress?.fraction ?: 0f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
