package com.kshare.wear

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.kshare.core.InstallSource
import com.kshare.core.KSharePermissions
import com.kshare.core.KShareViewModel
import com.kshare.core.Stage

private enum class Screen { Home, Pick, Note, Peers, Qr, Receive, Files, Name }

private fun depthOf(s: Screen): Int = when (s) {
    Screen.Home -> 0
    Screen.Peers -> 2
    Screen.Qr -> 3
    else -> 1
}

@Composable
fun WearApp(
    vm: KShareViewModel,
    externalText: WearTextSource? = null,
    onConsumeExternalText: () -> Unit = {},
    onReady: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val name by vm.deviceNameFlow.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf(Screen.Home) }
    var granted by remember { mutableStateOf(KSharePermissions.granted(ctx)) }
    var resumeTick by remember { mutableIntStateOf(0) }
    var installSource by remember { mutableStateOf<InstallSource?>(null) }
    var textSource by remember { mutableStateOf<WearTextSource?>(null) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted = KSharePermissions.granted(ctx) }

    LaunchedEffect(Unit) { onReady() }

    LaunchedEffect(externalText) {
        if (externalText != null) {
            textSource = externalText
            onConsumeExternalText()
        }
    }

    LaunchedEffect(Unit) {
        if (!granted) permLauncher.launch(KSharePermissions.required() + mediaPermissions())
    }

    LifecycleResumeEffect(Unit) {
        resumeTick++
        onPauseOrDispose { }
    }
    LaunchedEffect(screen, granted, resumeTick) {
        if (!granted) return@LaunchedEffect
        val s = vm.state.value.stage
        if (screen == Screen.Peers && s != Stage.Discovering && s != Stage.Connecting && s != Stage.Transferring && s != Stage.Done) {
            vm.startSending()
        }
        if (screen == Screen.Receive && s != Stage.Advertising && s != Stage.Connecting && s != Stage.Transferring) {
            vm.startReceiving()
        }
    }

    BackHandler(enabled = screen != Screen.Home && screen != Screen.Qr && installSource == null && textSource == null) {
        vm.stop()
        screen = Screen.Home
    }

    AppScaffold(timeText = {}) {
        Box(Modifier.fillMaxSize()) {
            SlideSwitch(target = screen, depth = { depthOf(it) }) { s ->
                when (s) {
                    Screen.Home -> HomeScreen(
                        name = name,
                        onSend = { vm.clearSelected(); screen = Screen.Pick },
                        onSendNote = { vm.clearSelected(); screen = Screen.Note },
                        onReceive = { screen = Screen.Receive },
                        onFiles = { screen = Screen.Files },
                        onName = { screen = Screen.Name },
                    )
                    Screen.Pick -> FilesScreen(
                        pickMode = true,
                        onSendUris = { uris -> vm.setSelected(uris); screen = Screen.Peers },
                        onInstall = { installSource = it },
                        onPreviewText = { textSource = it },
                    )
                    Screen.Note -> NoteScreen(
                        onSend = { uri ->
                            vm.setSelected(listOf(uri))
                            screen = Screen.Peers
                        },
                    )
                    Screen.Peers -> PeersScreen(
                        state = state,
                        onPick = vm::sendTo,
                        onQr = { vm.stop(); screen = Screen.Qr },
                        onRetry = { vm.startSending() },
                        onDone = { vm.stop(); vm.clearSelected(); screen = Screen.Home },
                        onCancel = vm::cancel,
                        onBack = { vm.stop(); screen = Screen.Home },
                    )
                    Screen.Qr -> WearQrScreen(
                        uris = selected,
                        onClose = { screen = Screen.Peers },
                    )
                    Screen.Receive -> ReceiveScreen(
                        state = state,
                        name = name,
                        onAccept = vm::accept,
                        onDecline = vm::decline,
                        onCancel = vm::cancel,
                        onInstall = { installSource = it },
                        onPreviewText = { textSource = it },
                    )
                    Screen.Files -> FilesScreen(
                        pickMode = false,
                        onSendUris = { uris -> vm.setSelected(uris); screen = Screen.Peers },
                        onInstall = { installSource = it },
                        onPreviewText = { textSource = it },
                    )
                    Screen.Name -> NameScreen(
                        current = name,
                        onSave = { vm.setDeviceName(it); screen = Screen.Home },
                        onReset = { vm.resetDeviceName(); screen = Screen.Home },
                    )
                }
            }

            AnimatedVisibility(
                visible = installSource != null,
                enter = fadeIn(tween(240)) + scaleIn(
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = 320f),
                    initialScale = 0.86f,
                ),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.88f),
            ) {
                installSource?.let { src ->
                    WearInstallerScreen(
                        source = src,
                        onDismiss = { installSource = null },
                    )
                }
            }

            AnimatedVisibility(
                visible = textSource != null,
                enter = fadeIn(tween(240)) + scaleIn(
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = 320f),
                    initialScale = 0.86f,
                ),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.88f),
            ) {
                textSource?.let { src ->
                    WearTextViewerScreen(
                        source = src,
                        onDismiss = { textSource = null },
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(
    name: String,
    onSend: () -> Unit,
    onSendNote: () -> Unit,
    onReceive: () -> Unit,
    onFiles: () -> Unit,
    onName: () -> Unit,
) {
    ListScreen(topPadding = HomeTopGap) { spec ->
        item { KTitle(spec) }
        item {
            KButton(
                spec, onClick = onSend,
                icon = { SendGlyph() },
                secondary = { Text(stringResource(R.string.home_send_sub)) },
                label = { Text(stringResource(R.string.home_send)) },
            )
        }
        item {
            KButton(
                spec, onClick = onReceive, tonal = true,
                icon = { ReceiveGlyph() },
                secondary = { Text(stringResource(R.string.home_receive_sub)) },
                label = { Text(stringResource(R.string.home_receive)) },
            )
        }
        item {
            KButton(
                spec, onClick = onSendNote, tonal = true,
                icon = { NoteGlyph() },
                secondary = { Text(wearTr("Metin veya sesli dikte", "Text or voice note")) },
                label = { Text(wearTr("Not Gönder", "Send Note")) },
            )
        }
        item {
            KButton(
                spec, onClick = onFiles, tonal = true,
                icon = { FolderGlyph() },
                secondary = { Text(stringResource(R.string.home_files_sub)) },
                label = { Text(stringResource(R.string.home_files)) },
            )
        }
        item {
            KButton(
                spec, onClick = onName, tonal = true,
                icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                secondary = { Text(name, maxLines = 1) },
                label = { Text(stringResource(R.string.device_name)) },
            )
        }
    }
}

@Composable
private fun NameScreen(current: String, onSave: (String) -> Unit, onReset: () -> Unit) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var text by remember { mutableStateOf(current) }
    ListScreen(
        edgeButton = { EdgeButton(onClick = { onSave(text) }) { Text(stringResource(R.string.action_save)) } },
    ) { spec ->
        item { KHeader(spec, stringResource(R.string.device_name)) }
        item {
            BasicTextField(
                value = text,
                onValueChange = { text = it.take(32) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    },
                ),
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
        item {
            KButton(spec, onClick = onReset, tonal = true, label = { Text(stringResource(R.string.action_reset)) })
        }
    }
}
