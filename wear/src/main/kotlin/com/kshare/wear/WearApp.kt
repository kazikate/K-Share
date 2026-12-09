package com.kshare.wear

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.kshare.core.KSharePermissions
import com.kshare.core.KShareViewModel
import com.kshare.core.ShareState
import com.kshare.core.Stage

private enum class Screen { Home, Files, Peers, Receive }

@Composable
fun WearApp(vm: KShareViewModel) {
    val ctx = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf(Screen.Home) }
    var granted by remember { mutableStateOf(KSharePermissions.granted(ctx)) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted = KSharePermissions.granted(ctx) }

    LaunchedEffect(Unit) {
        if (!granted) permLauncher.launch(KSharePermissions.required() + mediaPermissions())
    }
    LaunchedEffect(screen, granted) {
        if (granted) {
            when (screen) {
                Screen.Peers -> vm.startSending()
                Screen.Receive -> vm.startReceiving()
                else -> Unit
            }
        }
    }
    BackHandler(enabled = screen != Screen.Home) {
        vm.stop()
        screen = Screen.Home
    }

    AppScaffold {
        when (screen) {
            Screen.Home -> HomeScreen(
                onSend = { screen = Screen.Files },
                onReceive = { screen = Screen.Receive },
            )
            Screen.Files -> FilesScreen(
                selectedCount = selected.size,
                isSelected = { it in selected },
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
                deviceName = vm.deviceName,
                onAccept = vm::accept,
                onDecline = vm::decline,
            )
        }
    }
}

@Composable
private fun ListScreen(
    edgeButton: (@Composable BoxScope.() -> Unit)? = null,
    content: TransformingLazyColumnScope.() -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    if (edgeButton != null) {
        ScreenScaffold(scrollState = listState, edgeButton = edgeButton) { padding ->
            TransformingLazyColumn(state = listState, contentPadding = padding, content = content)
        }
    } else {
        ScreenScaffold(scrollState = listState) { padding ->
            TransformingLazyColumn(state = listState, contentPadding = padding, content = content)
        }
    }
}

@Composable
private fun HomeScreen(onSend: () -> Unit, onReceive: () -> Unit) {
    ListScreen {
        item { ListHeader { Text("K-Share") } }
        item {
            Button(
                onClick = onSend,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Gönder") },
                secondaryLabel = { Text("Telefona yolla") },
            )
        }
        item {
            Button(
                onClick = onReceive,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.filledTonalButtonColors(),
                label = { Text("Al") },
                secondaryLabel = { Text("Telefondan al") },
            )
        }
    }
}

@Composable
private fun FilesScreen(
    selectedCount: Int,
    isSelected: (android.net.Uri) -> Boolean,
    onToggle: (android.net.Uri) -> Unit,
    onNext: () -> Unit,
) {
    val ctx = LocalContext.current
    val files = remember { loadRecentFiles(ctx) }
    ListScreen(
        edgeButton = {
            EdgeButton(onClick = onNext, enabled = selectedCount > 0) { Text("Devam ($selectedCount)") }
        },
    ) {
        item { ListHeader { Text("Dosya seç") } }
        if (files.isEmpty()) {
            item { Text("Dosya bulunamadı. Medya iznini kontrol et.", textAlign = TextAlign.Center) }
        }
        for (f in files) {
            item {
                val sel = isSelected(f.uri)
                Button(
                    onClick = { onToggle(f.uri) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = if (sel) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                    icon = { if (sel) Icon(Icons.Filled.Check, contentDescription = null) },
                    label = { Text(f.name, maxLines = 1) },
                    secondaryLabel = { Text(formatSize(f.size)) },
                )
            }
        }
    }
}

@Composable
private fun PeersScreen(state: ShareState, onPick: (com.kshare.core.Peer) -> Unit, onDone: () -> Unit) {
    when (state.stage) {
        Stage.Connecting, Stage.Transferring -> StatusScreen(
            title = if (state.stage == Stage.Connecting) "Bağlanıyor…" else state.progress?.fileName ?: "Gönderiliyor…",
            progress = state.progress?.fraction,
        )
        Stage.Done -> ListScreen(
            edgeButton = { EdgeButton(onClick = onDone) { Text("Bitti") } },
        ) {
            item { ListHeader { Text("Gönderildi") } }
            item { Text("${state.sentCount} dosya", textAlign = TextAlign.Center) }
        }
        else -> ListScreen {
            item { ListHeader { Text("Cihaz seç") } }
            if (state.peers.isEmpty()) {
                item { Text("Aranıyor… Telefonda K-Share'i “Al” modunda aç.", textAlign = TextAlign.Center) }
            }
            for (p in state.peers) {
                item {
                    Button(
                        onClick = { onPick(p) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(p.name, maxLines = 1) },
                    )
                }
            }
            state.error?.let { err -> item { Text(err, textAlign = TextAlign.Center) } }
        }
    }
}

@Composable
private fun ReceiveScreen(state: ShareState, deviceName: String, onAccept: () -> Unit, onDecline: () -> Unit) {
    ListScreen {
        item { ListHeader { Text("Al") } }
        val inc = state.incoming
        if (inc != null) {
            item { Text("${inc.name} dosya göndermek istiyor\nKod: ${inc.code}", textAlign = TextAlign.Center) }
            item {
                Button(onClick = onAccept, modifier = Modifier.fillMaxWidth(), label = { Text("Kabul et") })
            }
            item {
                Button(
                    onClick = onDecline,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    label = { Text("Reddet") },
                )
            }
        } else if (state.stage == Stage.Transferring) {
            val p = state.progress
            item {
                Text(
                    if (p != null) "${p.fileName} %${(p.fraction * 100).toInt()}" else "Alınıyor…",
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            item { Text("Görünürsün:\n$deviceName", textAlign = TextAlign.Center) }
        }
        state.error?.let { err -> item { Text(err, textAlign = TextAlign.Center) } }
        for (f in state.received) {
            item { Text("✓ ${f.name}", maxLines = 2, modifier = Modifier.padding(horizontal = 8.dp)) }
        }
    }
}

@Composable
private fun StatusScreen(title: String, progress: Float?) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (progress != null) {
            CircularProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxSize().padding(4.dp))
        }
        Text(title, textAlign = TextAlign.Center, maxLines = 3, modifier = Modifier.padding(24.dp))
    }
}
