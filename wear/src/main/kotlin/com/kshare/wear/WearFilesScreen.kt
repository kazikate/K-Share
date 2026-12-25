package com.kshare.wear

import android.net.Uri
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.kshare.core.DeleteResult
import com.kshare.core.FileActions
import com.kshare.core.FileBrowser
import com.kshare.core.FileEntry
import com.kshare.core.FileStore
import com.kshare.core.InstallSource
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class FNav(
    val stack: List<File>,
    val detail: File? = null,
    val actions: Boolean = false,
) {
    val dir: File get() = stack.last()
}

@Composable
internal fun FilesScreen(
    pickMode: Boolean = false,
    onSendUris: (List<Uri>) -> Unit,
    onInstall: (InstallSource) -> Unit,
    onPreviewText: (WearTextSource) -> Unit,
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val root = remember { FileBrowser.root }
    var access by remember { mutableStateOf(FileBrowser.hasAllFilesAccess()) }
    var nav by remember { mutableStateOf(FNav(listOf(root))) }
    var tick by remember { mutableIntStateOf(0) }
    var selection by remember { mutableStateOf(setOf<String>()) }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        selection = emptySet()
        nav = nav.copy(detail = null, actions = false)
        tick++
    }

    LifecycleResumeEffect(Unit) {
        access = FileBrowser.hasAllFilesAccess()
        tick++
        onPauseOrDispose { }
    }
    BackHandler(enabled = nav.actions || nav.detail != null || nav.stack.size > 1) {
        nav = when {
            nav.actions -> nav.copy(actions = false)
            nav.detail != null -> nav.copy(detail = null)
            else -> FNav(nav.stack.dropLast(1))
        }
    }
    BackHandler(enabled = !pickMode && selection.isNotEmpty() && !nav.actions) {
        selection = emptySet()
    }

    val entries by produceState<List<FileEntry>?>(initialValue = null, nav.dir, tick) {
        value = withContext(Dispatchers.IO) { FileBrowser.list(nav.dir) }
    }
    val currentFiles = remember(entries) { entries.orEmpty().filter { !it.isDir } }
    val picked = entries.orEmpty().filter { it.file.path in selection }
    val sendableInDir = picked.filter { !it.isDir }
    val pickedFilesAllDirs = remember(selection) {
        selection.map(::File).filter { it.exists() && it.isFile }
    }

    fun toggle(path: String) {
        selection = if (path in selection) selection - path else selection + path
    }

    fun selectAllOrNone() {
        val targetPaths = if (pickMode) {
            currentFiles.map { it.file.path }.toSet()
        } else {
            entries.orEmpty().map { it.file.path }.toSet()
        }
        if (targetPaths.isEmpty()) return
        selection = if (selection.containsAll(targetPaths)) {
            selection - targetPaths
        } else {
            selection + targetPaths
        }
    }

    fun deleteSelected() {
        when (val r = FileBrowser.deleteMany(ctx, picked.map { it.file })) {
            DeleteResult.Done -> {
                selection = emptySet()
                nav = nav.copy(detail = null, actions = false)
                tick++
            }
            DeleteResult.Failed ->
                Toast.makeText(ctx, ctx.getString(R.string.error_delete_failed), Toast.LENGTH_SHORT).show()
            is DeleteResult.NeedsConsent -> consent.launch(IntentSenderRequest.Builder(r.sender).build())
        }
    }

    Box(Modifier.fillMaxSize()) {
        SlideSwitch(
            target = nav,
            depth = { n ->
                (n.stack.size - 1) * 3 +
                    (if (n.detail != null) 1 else 0) + (if (n.actions) 1 else 0)
            },
        ) { n ->
            val d = n.detail
            when {
                n.actions -> ListScreen { spec ->
                    item { KHeader(spec, stringResource(R.string.files_selected_count, picked.size)) }
                    item {
                        KButton(
                            spec,
                            onClick = {
                                if (sendableInDir.isEmpty()) {
                                    Toast.makeText(
                                        ctx,
                                        ctx.getString(R.string.error_cannot_send_folder),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    onSendUris(sendableInDir.map { Uri.fromFile(it.file) })
                                }
                            },
                            icon = { Icon(Icons.Filled.Share, contentDescription = null) },
                            secondary = {
                                Text(
                                    if (sendableInDir.size == 1) stringResource(R.string.file_count_one)
                                    else stringResource(R.string.file_count_many, sendableInDir.size),
                                )
                            },
                            label = { Text(stringResource(R.string.action_send_to_phone)) },
                        )
                    }
                    item {
                        KButton(
                            spec, onClick = { deleteSelected() }, tonal = true,
                            icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                            label = { Text(stringResource(R.string.action_delete)) },
                        )
                    }
                    item {
                        KButton(
                            spec,
                            onClick = { selection = emptySet(); nav = nav.copy(actions = false) },
                            tonal = true,
                            label = { Text(stringResource(R.string.action_clear_selection)) },
                        )
                    }
                }
                d != null -> {
                    val isPkg = FileActions.isInstallable(d.name)
                    val isTxt = isWearTextFile(d.name)
                    ListScreen { spec ->
                        item { KHeader(spec, stringResource(R.string.header_file)) }
                        item {
                            Text(d.name, textAlign = TextAlign.Center, maxLines = 3, modifier = Modifier.fillMaxWidth())
                        }
                        if (isTxt) {
                            item {
                                KButton(
                                    spec,
                                    onClick = { onPreviewText(WearTextSource(name = d.name, file = d)) },
                                    icon = { CopyGlyph() },
                                    label = { Text(wearTr("Oku ve Kopyala", "Read & Copy")) },
                                )
                            }
                            item {
                                KButton(
                                    spec,
                                    onClick = {
                                        scope.launch {
                                            val content = readWearText(ctx, WearTextSource(name = d.name, file = d))
                                            if (!content.isNullOrEmpty()) {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                copyWearText(ctx, content)
                                            }
                                        }
                                    },
                                    tonal = true,
                                    icon = { Icon(Icons.Filled.Check, contentDescription = null) },
                                    label = { Text(wearTr("Panoya Kopyala", "Copy to Clipboard")) },
                                )
                            }
                        } else {
                            item {
                                KButton(
                                    spec,
                                    onClick = {
                                        if (isPkg) {
                                            onInstall(InstallSource(name = d.name, file = d))
                                        } else {
                                            FileActions.open(ctx, d)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
                                        }
                                    },
                                    icon = { Icon(Icons.Filled.Check, contentDescription = null) },
                                    label = { Text(stringResource(if (isPkg) R.string.action_install else R.string.action_open)) },
                                )
                            }
                        }
                        item {
                            KButton(
                                spec, onClick = { onSendUris(listOf(Uri.fromFile(d))) }, tonal = true,
                                icon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                label = { Text(stringResource(R.string.action_send_to_phone)) },
                            )
                        }
                        item {
                            KButton(
                                spec,
                                onClick = {
                                    when (val r = FileBrowser.deleteOrRequest(ctx, d)) {
                                        DeleteResult.Done -> {
                                            nav = n.copy(detail = null)
                                            tick++
                                        }
                                        DeleteResult.Failed ->
                                            Toast.makeText(
                                                ctx,
                                                ctx.getString(R.string.error_delete_failed),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        is DeleteResult.NeedsConsent ->
                                            consent.launch(IntentSenderRequest.Builder(r.sender).build())
                                    }
                                },
                                tonal = true,
                                icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                                label = { Text(stringResource(R.string.action_delete)) },
                            )
                        }
                    }
                }
                else -> ListScreen { spec ->
                    item {
                        val headerText = when {
                            pickMode && pickedFilesAllDirs.isNotEmpty() ->
                                stringResource(R.string.files_selected_count, pickedFilesAllDirs.size)
                            pickMode && n.dir == root -> stringResource(R.string.pick_files)
                            n.dir == root -> stringResource(R.string.header_storage)
                            else -> n.dir.name
                        }
                        KHeader(spec, headerText)
                    }
                    if (!access) {
                        item {
                            KButton(
                                spec,
                                onClick = {
                                    if (!FileBrowser.requestAccess(ctx)) {
                                        Toast.makeText(
                                            ctx,
                                            ctx.getString(R.string.error_no_access_screen),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                },
                                tonal = true,
                                icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                                secondary = { Text(stringResource(R.string.action_grant_access_sub)) },
                                label = { Text(stringResource(R.string.action_grant_access)) },
                            )
                        }
                    }
                    if (n.dir == root) {
                        item {
                            KButton(
                                spec,
                                onClick = { nav = FNav(n.stack + File(root, "Download/K-Share")) },
                                icon = { FolderGlyph() },
                                secondary = { Text(stringResource(R.string.kshare_folder_sub)) },
                                label = { Text(stringResource(R.string.kshare_folder)) },
                            )
                        }
                    }
                    val list = entries
                    if (list == null) {
                        item {
                            Text(
                                stringResource(R.string.loading),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else if (list.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.empty_or_no_access),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        for (e in list) {
                            item(key = e.file.path) {
                                val sel = e.file.path in selection
                                KButton(
                                    spec,
                                    onClick = {
                                        when {
                                            pickMode -> {
                                                if (e.isDir) {
                                                    nav = FNav(n.stack + e.file)
                                                } else {
                                                    toggle(e.file.path)
                                                }
                                            }
                                            selection.isNotEmpty() -> toggle(e.file.path)
                                            else -> nav = if (e.isDir) FNav(n.stack + e.file) else n.copy(detail = e.file)
                                        }
                                    },
                                    onLongClick = {
                                        if (pickMode) {
                                            if (!e.isDir) toggle(e.file.path)
                                        } else {
                                            toggle(e.file.path)
                                        }
                                    },
                                    tonal = !sel,
                                    icon = {
                                        when {
                                            sel -> Icon(Icons.Filled.Check, contentDescription = null)
                                            e.isDir -> FolderGlyph()
                                        }
                                    },
                                    secondary = {
                                        Text(
                                            if (e.isDir) stringResource(R.string.file_folder) else FileStore.sizeText(e.size),
                                            maxLines = 1,
                                        )
                                    },
                                    label = { Text(e.name, maxLines = 1) },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (pickMode) {
            val allCurrentSelected = currentFiles.isNotEmpty() &&
                currentFiles.all { it.file.path in selection }
            val canSend = pickedFilesAllDirs.isNotEmpty()
            Pop(
                visible = nav.detail == null && !nav.actions && (currentFiles.isNotEmpty() || canSend),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
                enter = fadeIn() + scaleIn(animationSpec = spring(dampingRatio = 0.5f, stiffness = 400f), initialScale = 0.3f),
                exit = fadeOut() + scaleOut(targetScale = 0.3f),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Sol: Tümünü Seç
                    RoundIconButton(
                        Icons.Filled.CheckCircle,
                        stringResource(R.string.cd_select_all),
                        if (allCurrentSelected) scheme.primaryContainer else scheme.secondaryContainer,
                        if (allCurrentSelected) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                        onClick = { selectAllOrNone() },
                        size = 52.dp,
                    )
                    // Sağ: Direkt Gönder
                    Box(modifier = Modifier.graphicsLayer { alpha = if (canSend) 1f else 0.38f }) {
                        SendFab(
                            onClick = {
                                if (canSend) {
                                    onSendUris(pickedFilesAllDirs.map { Uri.fromFile(it) })
                                } else {
                                    Toast.makeText(
                                        ctx,
                                        wearTr("Göndermek için dosya seç", "Select files to send"),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                        )
                    }
                }
            }
        } else {
            Pop(
                visible = selection.isNotEmpty() && nav.detail == null && !nav.actions,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
                enter = fadeIn() + scaleIn(animationSpec = spring(dampingRatio = 0.5f, stiffness = 400f), initialScale = 0.3f),
                exit = fadeOut() + scaleOut(targetScale = 0.3f),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    RoundIconButton(
                        Icons.Filled.MoreVert,
                        stringResource(R.string.cd_options),
                        scheme.primary,
                        scheme.onPrimary,
                        onClick = { nav = nav.copy(actions = true) },
                        size = 52.dp,
                    )
                    RoundIconButton(
                        Icons.Filled.CheckCircle,
                        stringResource(R.string.cd_select_all),
                        scheme.secondaryContainer,
                        scheme.onSecondaryContainer,
                        onClick = { selectAllOrNone() },
                        size = 52.dp,
                    )
                }
            }
        }
    }
}
