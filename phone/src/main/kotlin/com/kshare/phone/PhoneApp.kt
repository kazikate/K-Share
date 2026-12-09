@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.kshare.phone

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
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
import com.kshare.core.KSharePermissions
import com.kshare.core.KShareViewModel
import com.kshare.core.Peer
import com.kshare.core.ShareState
import com.kshare.core.Stage

@Composable
fun PhoneApp(vm: KShareViewModel) {
    val ctx = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val sending by vm.sendMode.collectAsStateWithLifecycle()

    var granted by remember { mutableStateOf(KSharePermissions.granted(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted = KSharePermissions.granted(ctx) }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> if (uris.isNotEmpty()) vm.setSelected(uris) }

    LaunchedEffect(Unit) { if (!granted) permLauncher.launch(KSharePermissions.required()) }
    LaunchedEffect(granted, sending) {
        if (granted) if (sending) vm.startSending() else vm.startReceiving()
    }

    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("K-Share") },
                subtitle = {
                    Text(if (sending) "Yakındaki cihaza gönder" else "Yakındaki cihazlardan al")
                },
                scrollBehavior = scroll,
            )
        },
        floatingActionButton = {
            if (sending) {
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
            item { ModeToggle(sending) { vm.setSendMode(it) } }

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

            if (sending) {
                if (state.stage == Stage.Connecting || state.stage == Stage.Transferring || state.stage == Stage.Done) {
                    item { TransferCard(state) { vm.startSending() } }
                } else {
                    item { Text("Yakındaki cihazlar", style = MaterialTheme.typography.titleMedium) }
                    if (state.peers.isEmpty()) {
                        item { Searching("Aranıyor… Diğer cihazda K-Share'i “Al” modunda aç.") }
                    }
                    if (selected.isEmpty()) {
                        item { Text("Önce göndermek için dosya seç.", style = MaterialTheme.typography.bodyMedium) }
                    }
                    items(state.peers, key = { it.id }) { peer ->
                        PeerCard(peer, enabled = selected.isNotEmpty()) { vm.sendTo(peer) }
                    }
                }
            } else {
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
                                Searching("Görünürsün: ${vm.deviceName}")
                            }
                        }
                    }
                }
                if (state.received.isNotEmpty()) {
                    item { Text("Alınanlar (İndirilenler/K-Share)", style = MaterialTheme.typography.titleMedium) }
                    items(state.received, key = { it.time.toString() + it.name }) { f ->
                        ElevatedCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                            Text(f.name, Modifier.padding(16.dp))
                        }
                    }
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
}

@Composable
private fun ModeToggle(sending: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ToggleButton(checked = sending, onCheckedChange = { onChange(true) }, modifier = Modifier.weight(1f)) {
            Text("Gönder")
        }
        ToggleButton(checked = !sending, onCheckedChange = { onChange(false) }, modifier = Modifier.weight(1f)) {
            Text("Al")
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
