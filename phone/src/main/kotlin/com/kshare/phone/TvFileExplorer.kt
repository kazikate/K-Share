@file:OptIn(ExperimentalComposeUiApi::class)

package com.kshare.phone

import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kshare.core.FileStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private enum class TvFileSort { Name, Size, Date }
private enum class TvFileFilter { All, Media, Apk }

@Composable
internal fun TvFileExplorerScreen(
    selectedUris: List<Uri>,
    onToggleSelect: (Uri) -> Unit,
    onSendSelected: (List<Uri>) -> Unit,
    onOpenFile: (Uri, String, List<Pair<Uri, String>>) -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme

    val rootDir = remember { Environment.getExternalStorageDirectory() }
    val downloadDir = remember { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) }
    val kshareDir = remember { File(downloadDir, "K-Share").apply { mkdirs() } }

    var currentDir by remember { mutableStateOf(kshareDir) }
    var sortMode by remember { mutableStateOf(TvFileSort.Name) }
    var filterMode by remember { mutableStateOf(TvFileFilter.All) }
    var entries by remember { mutableStateOf<List<File>>(emptyList()) }
    var reloadTick by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    // Klasör bazlı önceki konum & odak hafızası: path -> (scrollIndex, focusedFilePath)
    val folderHistory = remember { mutableMapOf<String, Pair<Int, String?>>() }
    var pendingFocusPath by remember { mutableStateOf<String?>(null) }
    var pendingScrollIndex by remember { mutableIntStateOf(0) }
    var focusFirstAfterLoad by remember { mutableStateOf(false) }

    val locKShareFocus = remember { FocusRequester() }
    val locDownloadFocus = remember { FocusRequester() }
    val locStorageFocus = remember { FocusRequester() }
    val sendBoxFocus = remember { FocusRequester() }
    val upButtonFocus = remember { FocusRequester() }
    val targetItemFocus = remember { FocusRequester() }

    val canGoUp = currentDir.parentFile != null && currentDir.absolutePath != rootDir.absolutePath

    fun navigateInto(dir: File) {
        folderHistory[currentDir.absolutePath] = listState.firstVisibleItemIndex to dir.absolutePath
        pendingFocusPath = null
        pendingScrollIndex = 0
        focusFirstAfterLoad = true
        currentDir = dir
    }

    fun navigateUp() {
        val parent = currentDir.parentFile ?: return
        val saved = folderHistory[parent.absolutePath]
        pendingScrollIndex = saved?.first ?: 0
        pendingFocusPath = saved?.second
        focusFirstAfterLoad = saved?.second == null
        currentDir = parent
    }

    fun jumpToShortcut(dir: File) {
        pendingFocusPath = null
        pendingScrollIndex = 0
        focusFirstAfterLoad = false
        currentDir = dir
    }

    BackHandler(enabled = canGoUp) {
        navigateUp()
    }

    LaunchedEffect(currentDir, sortMode, filterMode, reloadTick) {
        val loaded = withContext(Dispatchers.IO) {
            val raw = currentDir.listFiles()
                ?.filter { !it.name.startsWith(".") }
                ?.filter { f ->
                    if (f.isDirectory) return@filter true
                    when (filterMode) {
                        TvFileFilter.All -> true
                        TvFileFilter.Media -> isImageFile(f.name) || isVideoFile(f.name)
                        TvFileFilter.Apk -> isInstallablePackage(f.name)
                    }
                }
                .orEmpty()

            val comparator = when (sortMode) {
                TvFileSort.Name -> compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() }
                TvFileSort.Size -> compareBy<File> { !it.isDirectory }.thenByDescending { it.length() }
                TvFileSort.Date -> compareBy<File> { !it.isDirectory }.thenByDescending { it.lastModified() }
            }
            raw.sortedWith(comparator)
        }
        entries = loaded

        if (pendingFocusPath != null) {
            val idx = loaded.indexOfFirst { it.absolutePath == pendingFocusPath }
            if (idx >= 0) {
                listState.scrollToItem(pendingScrollIndex.coerceIn(0, loaded.lastIndex))
                delay(60)
                runCatching { targetItemFocus.requestFocus() }
            } else {
                listState.scrollToItem(0)
            }
            pendingFocusPath = null
            focusFirstAfterLoad = false
        } else if (focusFirstAfterLoad) {
            listState.scrollToItem(0)
            delay(60)
            if (loaded.isNotEmpty()) {
                runCatching { targetItemFocus.requestFocus() }
            } else if (canGoUp) {
                runCatching { upButtonFocus.requestFocus() }
            }
            focusFirstAfterLoad = false
        }
    }

    val siblingFiles = remember(entries) {
        entries.filter { !it.isDirectory }.map { Uri.fromFile(it) to it.name }
    }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Sol Sütun: Konumlar Kutusu + Bağımsız M3 Animasyonlu Gönder Kutusu
        Column(
            modifier = Modifier
                .width(205.dp)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = scheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = tvUiTr("Konumlar", "Locations"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )

                    TvFolderShortcutItem(
                        label = "K-Share",
                        selected = currentDir == kshareDir,
                        modifier = Modifier
                            .focusRequester(locKShareFocus)
                            .focusProperties {
                                up = FocusRequester.Cancel
                                down = locDownloadFocus
                            },
                        onClick = { jumpToShortcut(kshareDir) },
                    )
                    TvFolderShortcutItem(
                        label = tvUiTr("İndirilenler", "Downloads"),
                        selected = currentDir == downloadDir,
                        modifier = Modifier
                            .focusRequester(locDownloadFocus)
                            .focusProperties {
                                up = locKShareFocus
                                down = locStorageFocus
                            },
                        onClick = { jumpToShortcut(downloadDir) },
                    )
                    TvFolderShortcutItem(
                        label = tvUiTr("Depolama", "Storage"),
                        selected = currentDir == rootDir,
                        modifier = Modifier
                            .focusRequester(locStorageFocus)
                            .focusProperties {
                                up = locDownloadFocus
                                down = if (selectedUris.isNotEmpty()) sendBoxFocus else FocusRequester.Cancel
                            },
                        onClick = { jumpToShortcut(rootDir) },
                    )
                }
            }

            // Konumlardan bağımsız Gönder kutusu (M3 Expressive animasyonlu)
            AnimatedVisibility(
                visible = selectedUris.isNotEmpty(),
                enter = expandVertically(spring(dampingRatio = 0.74f, stiffness = 360f)) +
                    fadeIn() +
                    scaleIn(spring(dampingRatio = 0.74f, stiffness = 360f), initialScale = 0.9f),
                exit = shrinkVertically() + fadeOut() + scaleOut(targetScale = 0.9f),
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = scheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(Modifier.padding(10.dp)) {
                        TvActionPill(
                            label = tvUiTr("Gönder (${selectedUris.size})", "Send (${selectedUris.size})"),
                            customGlyph = { c -> TvSendGlyph(18.dp, c) },
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary,
                            onClick = { onSendSelected(selectedUris) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(sendBoxFocus)
                                .focusProperties {
                                    up = locStorageFocus
                                    down = FocusRequester.Cancel
                                },
                        )
                    }
                }
            }
        }

        // Sağ Sütun: Üst Çubuk + Dosya Listesi
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (canGoUp) {
                        TvActionPill(
                            label = tvUiTr("Yukarı", "Up"),
                            icon = Icons.Filled.KeyboardArrowUp,
                            containerColor = scheme.secondaryContainer,
                            contentColor = scheme.onSecondaryContainer,
                            onClick = { navigateUp() },
                            modifier = Modifier
                                .focusRequester(upButtonFocus)
                                .focusProperties { left = locKShareFocus },
                        )
                    }
                    Text(
                        text = currentDir.absolutePath,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TvActionPill(
                        label = when (sortMode) {
                            TvFileSort.Name -> tvUiTr("Ad", "Name")
                            TvFileSort.Size -> tvUiTr("Boyut", "Size")
                            TvFileSort.Date -> tvUiTr("Tarih", "Date")
                        },
                        containerColor = scheme.surfaceContainerHigh,
                        contentColor = scheme.onSurface,
                        onClick = {
                            sortMode = when (sortMode) {
                                TvFileSort.Name -> TvFileSort.Date
                                TvFileSort.Date -> TvFileSort.Size
                                TvFileSort.Size -> TvFileSort.Name
                            }
                        },
                        modifier = if (!canGoUp) Modifier.focusProperties { left = locKShareFocus } else Modifier,
                    )
                    TvActionPill(
                        label = when (filterMode) {
                            TvFileFilter.All -> tvUiTr("Tümü", "All")
                            TvFileFilter.Media -> tvUiTr("Medya", "Media")
                            TvFileFilter.Apk -> "APK"
                        },
                        containerColor = if (filterMode == TvFileFilter.All) scheme.surfaceContainerHigh else scheme.primaryContainer,
                        contentColor = if (filterMode == TvFileFilter.All) scheme.onSurface else scheme.onPrimaryContainer,
                        onClick = {
                            filterMode = when (filterMode) {
                                TvFileFilter.All -> TvFileFilter.Media
                                TvFileFilter.Media -> TvFileFilter.Apk
                                TvFileFilter.Apk -> TvFileFilter.All
                            }
                        },
                    )
                    TvActionPill(
                        label = tvUiTr("Yenile", "Refresh"),
                        icon = Icons.Filled.Refresh,
                        containerColor = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                        onClick = { reloadTick++ },
                    )
                }
            }

            if (entries.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = scheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = tvUiTr("Bu klasör boş veya filtreye uyan dosya yok.", "Folder is empty or no matching files."),
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                val morphSpring = spring<Dp>(dampingRatio = 0.72f, stiffness = 460f)
                SheetScrollFadeBox(
                    listState = listState,
                    fadeColor = scheme.background,
                    modifier = Modifier.weight(1f),
                ) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        itemsIndexed(entries, key = { _, f -> f.absolutePath }) { idx, file ->
                            val uri = remember(file.absolutePath) { Uri.fromFile(file) }
                            val isSelected = uri in selectedUris
                            val prevSelected = idx > 0 && Uri.fromFile(entries[idx - 1]) in selectedUris
                            val nextSelected = idx < entries.lastIndex && Uri.fromFile(entries[idx + 1]) in selectedUris

                            val topR by animateDpAsState(
                                targetValue = if (isSelected && prevSelected) 6.dp else 20.dp,
                                animationSpec = morphSpring,
                                label = "fmTopR",
                            )
                            val botR by animateDpAsState(
                                targetValue = if (isSelected && nextSelected) 6.dp else 20.dp,
                                animationSpec = morphSpring,
                                label = "fmBotR",
                            )
                            val bottomGap by animateDpAsState(
                                targetValue = if (isSelected && nextSelected) 2.dp else 8.dp,
                                animationSpec = morphSpring,
                                label = "fmGap",
                            )
                            val cardShape = RoundedCornerShape(
                                topStart = topR.coerceAtLeast(0.dp),
                                topEnd = topR.coerceAtLeast(0.dp),
                                bottomStart = botR.coerceAtLeast(0.dp),
                                bottomEnd = botR.coerceAtLeast(0.dp),
                            )
                            val isApk = !file.isDirectory && isInstallablePackage(file.name)

                            // Konumlar/Gönder sütununda görsel olarak en yakın butona geç
                            val visibleRow = (idx - listState.firstVisibleItemIndex).coerceAtLeast(0)
                            val nearestLeftFocus = when {
                                visibleRow == 0 -> locKShareFocus
                                visibleRow == 1 -> locDownloadFocus
                                visibleRow == 2 -> locStorageFocus
                                selectedUris.isNotEmpty() -> sendBoxFocus
                                else -> locStorageFocus
                            }

                            val isTargetItem = (pendingFocusPath != null && file.absolutePath == pendingFocusPath) ||
                                (pendingFocusPath == null && idx == 0)

                            Surface(
                                shape = cardShape,
                                color = if (isSelected) scheme.primaryContainer.copy(alpha = 0.62f) else scheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = bottomGap.coerceAtLeast(0.dp)),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    TvFocusableCard(
                                        onClick = {
                                            if (file.isDirectory) navigateInto(file) else onToggleSelect(uri)
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        containerColor = scheme.surfaceContainerHigh.copy(alpha = 0.5f),
                                        focusedContainerColor = scheme.primaryContainer,
                                        modifier = Modifier
                                            .weight(1f)
                                            .then(if (isTargetItem) Modifier.focusRequester(targetItemFocus) else Modifier)
                                            .focusProperties { left = nearestLeftFocus },
                                    ) { focused ->
                                        val tint = if (focused) scheme.onPrimaryContainer else scheme.onSurface
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            if (isSelected) {
                                                Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                                            } else {
                                                TvFolderGlyph(20.dp, tint)
                                            }
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    text = file.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = tint,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = if (file.isDirectory) {
                                                        tvUiTr("Klasör", "Folder")
                                                    } else {
                                                        FileStore.sizeText(file.length()) +
                                                            if (isSelected) tvUiTr(" · Seçildi", " · Selected") else ""
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = tint.copy(alpha = 0.75f),
                                                )
                                            }
                                        }
                                    }

                                    if (!file.isDirectory) {
                                        TvActionPill(
                                            label = if (isApk) tvUiTr("Kur", "Install") else tvUiTr("Aç", "Open"),
                                            icon = Icons.Filled.PlayArrow,
                                            containerColor = scheme.primaryContainer,
                                            contentColor = scheme.onPrimaryContainer,
                                            onClick = { onOpenFile(uri, file.name, siblingFiles) },
                                        )
                                        TvActionPill(
                                            label = tvUiTr("Sil", "Delete"),
                                            icon = Icons.Filled.Delete,
                                            containerColor = scheme.errorContainer,
                                            contentColor = scheme.onErrorContainer,
                                            onClick = {
                                                if (runCatching { file.delete() }.getOrDefault(false)) {
                                                    reloadTick++
                                                } else {
                                                    Toast.makeText(ctx, tvUiTr("Silinemedi", "Could not delete"), Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvFolderShortcutItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    TvFocusableCard(
        onClick = onClick,
        shape = CircleShape,
        containerColor = if (selected) scheme.primaryContainer else Color.Transparent,
        focusedContainerColor = if (selected) scheme.primary else scheme.primaryContainer.copy(alpha = 0.65f),
        modifier = modifier.fillMaxWidth(),
    ) { focused ->
        val tint = when {
            focused && selected -> scheme.onPrimary
            focused -> scheme.onPrimaryContainer
            selected -> scheme.onPrimaryContainer
            else -> scheme.onSurfaceVariant
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TvFolderGlyph(18.dp, tint)
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
