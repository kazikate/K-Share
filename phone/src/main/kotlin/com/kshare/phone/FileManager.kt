@file:OptIn(
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
)

package com.kshare.phone

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kshare.core.DeleteResult
import com.kshare.core.FileActions
import com.kshare.core.FileBrowser
import com.kshare.core.FileEntry
import com.kshare.core.FileStore
import com.kshare.core.KShareViewModel
import com.kshare.core.Thumbs
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun FileManager(
    vm: KShareViewModel,
    contentPadding: PaddingValues,
    refreshKey: Int,
    header: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    val root = remember { FileBrowser.root }
    val cookie = MaterialShapes.Cookie9Sided.toShape()
    var access by remember { mutableStateOf(FileBrowser.hasAllFilesAccess()) }
    var dir by remember { mutableStateOf(root) }
    var tick by remember { mutableIntStateOf(0) }
    var deleting by remember { mutableStateOf<List<FileEntry>?>(null) }
    var renaming by remember { mutableStateOf<FileEntry?>(null) }
    var selection by remember { mutableStateOf(setOf<String>()) }
    var menu by remember { mutableStateOf(false) }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        selection = emptySet()
        tick++
    }

    LifecycleResumeEffect(Unit) {
        access = FileBrowser.hasAllFilesAccess()
        tick++
        onPauseOrDispose { }
    }
    BackHandler(enabled = dir != root) { dir = dir.parentFile ?: root }
    BackHandler(enabled = selection.isNotEmpty()) { selection = emptySet() }

    val entries by produceState<List<FileEntry>?>(initialValue = null, dir, tick, refreshKey) {
        value = withContext(Dispatchers.IO) { FileBrowser.list(dir) }
    }
    val picked = entries.orEmpty().filter { it.file.path in selection }
    val sendable = picked.filter { !it.isDir }

    fun toggle(path: String) {
        selection = if (path in selection) selection - path else selection + path
    }

    fun selectAllOrNone() {
        val all = entries.orEmpty().map { it.file.path }.toSet()
        selection = if (all.isNotEmpty() && selection.containsAll(all)) emptySet() else all
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { header() }

            if (!access) {
                item {
                    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                stringResource(R.string.files_access_needed),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Button(onClick = {
                                if (!FileBrowser.requestAccess(ctx)) {
                                    Toast.makeText(ctx, ctx.getString(R.string.error_open_settings), Toast.LENGTH_SHORT).show()
                                }
                            }) { Text(stringResource(R.string.action_grant_access)) }
                        }
                    }
                }
            }

            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        stringResource(R.string.chip_storage) to root,
                        stringResource(R.string.chip_downloads) to File(root, "Download"),
                        "K-Share" to File(root, "Download/K-Share"),
                        stringResource(R.string.chip_camera) to File(root, "DCIM"),
                        stringResource(R.string.chip_documents) to File(root, "Documents"),
                    ).forEach { (label, f) ->
                        FilterChip(selected = dir == f, onClick = { dir = f; selection = emptySet() }, label = { Text(label) })
                    }
                }
            }
            item {
                Text(
                    if (selection.isNotEmpty()) {
                        stringResource(R.string.files_selected_count, selection.size)
                    } else {
                        dir.absolutePath.removePrefix(root.absolutePath).ifEmpty { "/" }
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (dir != root) {
                item {
                    Card(
                        onClick = { dir = dir.parentFile ?: root; selection = emptySet() },
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.files_parent_folder), Modifier.padding(16.dp)) }
                }
            }

            val list = entries
            if (list == null) {
                item { LoadingIndicator(Modifier.size(40.dp)) }
            } else if (list.isEmpty()) {
                item { Text(stringResource(R.string.files_empty_or_no_access), style = MaterialTheme.typography.bodyMedium) }
            } else {
                items(list, key = { it.file.path }) { e ->
                    EntryRow(
                        e,
                        cookie,
                        selected = e.file.path in selection,
                        selecting = selection.isNotEmpty(),
                        onToggle = { toggle(e.file.path) },
                        onOpenDir = { dir = e.file },
                        onSend = { vm.setSelected(listOf(Uri.fromFile(e.file))) },
                        onDelete = { deleting = listOf(e) },
                        onRename = { renaming = e },
                    )
                }
            }
            item { Spacer(Modifier.height(88.dp)) }
        }

        SelectionBarPop(
            visible = selection.isNotEmpty(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box {
                    FilledIconButton(onClick = { menu = true }, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.cd_options))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_send_kshare_count, sendable.size)) },
                            enabled = sendable.isNotEmpty(),
                            onClick = {
                                menu = false
                                vm.setSelected(sendable.map { Uri.fromFile(it.file) })
                                selection = emptySet()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete_count, picked.size)) },
                            onClick = { menu = false; deleting = picked },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_clear_selection)) },
                            onClick = { menu = false; selection = emptySet() },
                        )
                    }
                }
                FilledTonalIconButton(onClick = { selectAllOrNone() }, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = stringResource(R.string.cd_select_all))
                }
            }
        }
    }

    deleting?.let { items ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = {
                Text(
                    if (items.size == 1) stringResource(R.string.delete_confirm_single)
                    else stringResource(R.string.delete_confirm_multi, items.size),
                )
            },
            text = {
                Text(
                    if (items.size == 1) items[0].name
                    else stringResource(R.string.delete_confirm_multi_body),
                )
            },
            confirmButton = {
                Button(onClick = {
                    when (val r = FileBrowser.deleteMany(ctx, items.map { it.file })) {
                        DeleteResult.Done -> {
                            selection = emptySet()
                            tick++
                        }
                        DeleteResult.Failed ->
                            Toast.makeText(ctx, ctx.getString(R.string.error_delete_failed), Toast.LENGTH_SHORT).show()
                        is DeleteResult.NeedsConsent ->
                            consent.launch(IntentSenderRequest.Builder(r.sender).build())
                    }
                    deleting = null
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    renaming?.let { e ->
        var text by remember(e) { mutableStateOf(e.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(stringResource(R.string.action_rename)) },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
            confirmButton = {
                Button(onClick = {
                    if (!FileBrowser.rename(e.file, text.trim())) {
                        Toast.makeText(ctx, ctx.getString(R.string.error_rename_failed), Toast.LENGTH_SHORT).show()
                    }
                    renaming = null
                    tick++
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { renaming = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun EntryRow(
    e: FileEntry,
    shape: Shape,
    selected: Boolean,
    selecting: Boolean,
    onToggle: () -> Unit,
    onOpenDir: () -> Unit,
    onSend: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    val isApk = e.name.endsWith(".apk", ignoreCase = true)

    fun open() {
        FileActions.open(ctx, e.file)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
    }

    val rowShape = MaterialTheme.shapes.large
    Surface(
        shape = rowShape,
        color = if (selected) scheme.secondaryContainer else scheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .combinedClickable(
                onClick = {
                    if (selecting) onToggle() else if (e.isDir) onOpenDir() else open()
                },
                onLongClick = onToggle,
            ),
    ) {
        Row(
            Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FileAvatar(e, shape, selected)
            Column(Modifier.weight(1f)) {
                Text(e.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (e.isDir) stringResource(R.string.file_folder) else FileStore.sizeText(e.size),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (!selecting) {
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.cd_menu))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (!e.isDir) {
                            DropdownMenuItem(
                                text = {
                                    Text(stringResource(if (isApk) R.string.action_install else R.string.action_open))
                                },
                                onClick = { menu = false; open() },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_share)) },
                                onClick = {
                                    menu = false
                                    FileActions.share(ctx, e.file)?.let { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_send_kshare)) },
                                onClick = { menu = false; onSend() },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_rename)) },
                            onClick = { menu = false; onRename() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete)) },
                            onClick = { menu = false; onDelete() },
                        )
                    }
                }
            } else {
                Spacer(Modifier.size(12.dp))
            }
        }
    }
}

@Composable
private fun FileAvatar(e: FileEntry, shape: Shape, selected: Boolean) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val uri = remember(e.file.path) { Uri.fromFile(e.file) }
    val thumb by produceState<Bitmap?>(
        initialValue = if (e.isDir) null else Thumbs.cached(uri, 128),
        e.file.path,
    ) {
        if (!e.isDir && value == null) {
            delay(120)
            value = Thumbs.loadAsync(ctx, uri, e.name, 128)
        }
    }
    val container = when {
        selected -> scheme.primary
        e.isDir -> scheme.tertiaryContainer
        else -> scheme.primaryContainer
    }
    val onContainer = if (e.isDir) scheme.onTertiaryContainer else scheme.onPrimaryContainer
    Box(
        Modifier
            .size(48.dp)
            .clip(shape)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = thumb
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.onPrimary)
        } else if (bmp != null) {
            Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else if (e.isDir) {
            FolderGlyph(26.dp, onContainer)
        } else {
            Text(
                e.name.substringAfterLast('.', "?").take(4).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = onContainer,
            )
        }
    }
}

@Composable
private fun FolderGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val h = size.height
        val r = CornerRadius(w * 0.09f, w * 0.09f)
        drawRoundRect(color, Offset(w * 0.06f, h * 0.18f), Size(w * 0.42f, h * 0.30f), r)
        drawRoundRect(color, Offset(w * 0.06f, h * 0.30f), Size(w * 0.88f, h * 0.54f), r)
    }
}

@Composable
private fun SelectionBarPop(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enter: EnterTransition = fadeIn() + scaleIn(initialScale = 0.4f),
    exit: ExitTransition = fadeOut() + scaleOut(targetScale = 0.4f),
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(visible = visible, modifier = modifier, enter = enter, exit = exit) { content() }
}
