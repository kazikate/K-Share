@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.kshare.phone

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kshare.core.FileActions
import com.kshare.core.FileEntry
import com.kshare.core.FileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun segShape(pos: SheetSegPos): RoundedCornerShape = when (pos) {
    SheetSegPos.Single -> RoundedCornerShape(22.dp)
    SheetSegPos.Top -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    SheetSegPos.Middle -> RoundedCornerShape(6.dp)
    SheetSegPos.Bottom -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
}

@Composable
private fun SheetOptionRow(
    title: String,
    pos: SheetSegPos,
    subtitle: String? = null,
    selected: Boolean = false,
    destructive: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = segShape(pos)
    val bg = when {
        destructive -> scheme.errorContainer.copy(alpha = 0.55f)
        selected -> scheme.secondaryContainer
        else -> scheme.surfaceContainerHigh
    }
    val fg = when {
        destructive -> scheme.onErrorContainer
        selected -> scheme.onSecondaryContainer
        else -> scheme.onSurface
    }
    Surface(
        shape = shape,
        color = bg,
        contentColor = fg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (leading != null) leading()
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = fg.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                trailing()
            } else if (selected) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
internal fun ExternalAppsSheet(
    onLaunch: (Intent) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val apps by produceState<List<ExternalPickerApp>?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { queryExternalPickerApps(ctx) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        ) {
            Text(
                text = fmTr("Başka uygulamadan seç", "Pick from another app"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            Spacer(Modifier.height(12.dp))

            val list = apps
            if (list == null) {
                Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                    LoadingIndicator(Modifier.size(40.dp))
                }
            } else {
                val listState = rememberLazyListState()
                SheetScrollFadeBox(
                    listState = listState,
                    fadeColor = scheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        val total = list.size + 1
                        itemsIndexed(list, key = { _, a -> "${a.packageName}/${a.activityName}" }) { idx, app ->
                            val pos = when {
                                total == 1 -> SheetSegPos.Single
                                idx == 0 -> SheetSegPos.Top
                                else -> SheetSegPos.Middle
                            }
                            SheetOptionRow(
                                title = app.label,
                                pos = pos,
                                leading = {
                                    val bmp = app.icon
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(10.dp)),
                                        )
                                    }
                                },
                                onClick = { onLaunch(app.intent) },
                            )
                        }

                        item(key = "system_chooser_fallback") {
                            SheetOptionRow(
                                title = fmTr("Sistem Dosya Seçicisi", "System File Picker"),
                                pos = if (list.isEmpty()) SheetSegPos.Single else SheetSegPos.Bottom,
                                onClick = {
                                    val fallback = Intent(Intent.ACTION_GET_CONTENT).apply {
                                        type = "*/*"
                                        addCategory(Intent.CATEGORY_OPENABLE)
                                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                                    }
                                    onLaunch(Intent.createChooser(fallback, ctx.getString(R.string.action_pick_files)))
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FileActionSheet(
    e: FileEntry,
    onOpen: () -> Unit,
    onExtractZip: () -> Unit,
    onShare: () -> Unit,
    onSend: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isPkg = FileActions.isInstallable(e.name) || ApkBundleInstaller.isBundle(e.name)
    val isZip = !e.isDir && e.name.endsWith(".zip", ignoreCase = true)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        ) {
            Text(
                text = e.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (e.isDir) stringResource(R.string.file_folder) else FileStore.sizeText(e.size),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(16.dp))

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (!e.isDir) {
                    SheetOptionRow(
                        title = stringResource(R.string.action_send_kshare),
                        pos = SheetSegPos.Top,
                        selected = true,
                        trailing = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        onClick = onSend,
                    )
                    if (isZip) {
                        SheetOptionRow(
                            title = fmTr("Buraya çıkar (ZIP)", "Extract here (ZIP)"),
                            pos = SheetSegPos.Middle,
                            trailing = { FolderGlyph(20.dp, LocalContentColor.current) },
                            onClick = onExtractZip,
                        )
                    }
                    SheetOptionRow(
                        title = stringResource(if (isPkg) R.string.action_install else R.string.action_open),
                        pos = SheetSegPos.Middle,
                        onClick = onOpen,
                    )
                    SheetOptionRow(
                        title = stringResource(R.string.action_share),
                        pos = SheetSegPos.Middle,
                        trailing = { Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        onClick = onShare,
                    )
                    SheetOptionRow(
                        title = stringResource(R.string.action_rename),
                        pos = SheetSegPos.Middle,
                        trailing = { Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        onClick = onRename,
                    )
                    SheetOptionRow(
                        title = stringResource(R.string.action_delete),
                        pos = SheetSegPos.Bottom,
                        destructive = true,
                        trailing = { Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        onClick = onDelete,
                    )
                } else {
                    SheetOptionRow(
                        title = fmTr("ZIP olarak K-Share ile gönder", "Send folder as ZIP"),
                        pos = SheetSegPos.Top,
                        selected = true,
                        trailing = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        onClick = onSend,
                    )
                    SheetOptionRow(
                        title = stringResource(R.string.action_rename),
                        pos = SheetSegPos.Middle,
                        trailing = { Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        onClick = onRename,
                    )
                    SheetOptionRow(
                        title = stringResource(R.string.action_delete),
                        pos = SheetSegPos.Bottom,
                        destructive = true,
                        trailing = { Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        onClick = onDelete,
                    )
                }
            }
        }
    }
}

@Composable
internal fun FilterSheet(
    current: FileFilter,
    onSelect: (FileFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val all = FileFilter.entries

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        ) {
            Text(
                text = fmTr("Dosya türüne göre filtrele", "Filter by file type"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                all.forEachIndexed { idx, f ->
                    val pos = when (idx) {
                        0 -> SheetSegPos.Top
                        all.lastIndex -> SheetSegPos.Bottom
                        else -> SheetSegPos.Middle
                    }
                    SheetOptionRow(
                        title = f.label(),
                        pos = pos,
                        selected = f == current,
                        onClick = { onSelect(f) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun SortSheet(
    field: SortField,
    ascending: Boolean,
    onApply: (SortField, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selField by remember { mutableStateOf(field) }
    var selAsc by remember { mutableStateOf(ascending) }
    val all = SortField.entries

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
        ) {
            Text(
                text = fmTr("Sıralama", "Sort by"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                all.forEachIndexed { idx, f ->
                    val pos = when (idx) {
                        0 -> SheetSegPos.Top
                        all.lastIndex -> SheetSegPos.Bottom
                        else -> SheetSegPos.Middle
                    }
                    SheetOptionRow(
                        title = f.label(),
                        pos = pos,
                        selected = f == selField,
                        onClick = { selField = f },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilterChip(
                    selected = selAsc,
                    onClick = { selAsc = true },
                    label = { Text(fmTr("Artan (A→Z / Küçük)", "Ascending")) },
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = !selAsc,
                    onClick = { selAsc = false },
                    label = { Text(fmTr("Azalan (Z→A / Yeni)", "Descending")) },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = { onApply(selField, selAsc) },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(fmTr("Uygula", "Apply"), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
internal fun RenameSheet(
    entry: FileEntry,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by remember(entry) { mutableStateOf(entry.name) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.action_rename),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                ) {
                    Text(stringResource(R.string.action_cancel), fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { onSave(text.trim()) },
                    enabled = text.trim().isNotEmpty(),
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(52.dp),
                ) {
                    Text(stringResource(R.string.action_save), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun DeleteConfirmSheet(
    items: List<FileEntry>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
        ) {
            Text(
                text = if (items.size == 1) stringResource(R.string.delete_confirm_single)
                else stringResource(R.string.delete_confirm_multi, items.size),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (items.size == 1) items[0].name else stringResource(R.string.delete_confirm_multi_body),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                ) {
                    Text(stringResource(R.string.action_cancel), fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onConfirm,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.error,
                        contentColor = scheme.onError,
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(52.dp),
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_delete), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
