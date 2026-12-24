@file:OptIn(ExperimentalComposeUiApi::class)

package com.kshare.phone

import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

private enum class TvFileSort { Name, Date, Size }
private enum class TvFileFilter { All, Media, Apk }
private enum class TvExplorerPanel { None, Sort, Filter }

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
    var openPanel by remember { mutableStateOf(TvExplorerPanel.None) }
    var entries by remember { mutableStateOf<List<File>>(emptyList()) }
    var reloadTick by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    val folderHistory = remember { mutableMapOf<String, Pair<Int, String?>>() }
    var pendingFocusPath by remember { mutableStateOf<String?>(null) }
    var pendingScrollIndex by remember { mutableIntStateOf(0) }
    var focusFirstAfterLoad by remember { mutableStateOf(false) }
    // Klasör geçişinde sol Konumlar paneline anlık odak kaçışını engeller
    var lockLeftPanel by remember { mutableStateOf(false) }

    val locKShareFocus = remember { FocusRequester() }
    val locDownloadFocus = remember { FocusRequester() }
    val locStorageFocus = remember { FocusRequester() }
    val sendBoxFocus = remember { FocusRequester() }
    val upButtonFocus = remember { FocusRequester() }
    val targetItemFocus = remember { FocusRequester() }

    val canGoUp = currentDir.parentFile != null && currentDir.absolutePath != rootDir.absolutePath

    fun navigateInto(dir: File) {
        lockLeftPanel = true
        folderHistory[currentDir.absolutePath] = listState.firstVisibleItemIndex to dir.absolutePath
        pendingFocusPath = null
        pendingScrollIndex = 0
        focusFirstAfterLoad = true
        currentDir = dir
    }

    fun navigateUp() {
        val parent = currentDir.parentFile ?: return
        lockLeftPanel = true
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

    BackHandler(enabled = openPanel != TvExplorerPanel.None || canGoUp) {
        if (openPanel != TvExplorerPanel.None) {
            openPanel = TvExplorerPanel.None
        } else {
            navigateUp()
        }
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

        if (loaded.isEmpty()) {
            if (canGoUp && (focusFirstAfterLoad || lockLeftPanel)) {
                delay(40)
                runCatching { upButtonFocus.requestFocus() }
            }
            pendingFocusPath = null
            focusFirstAfterLoad = false
            lockLeftPanel = false
        } else if (pendingFocusPath != null) {
            val idx = loaded.indexOfFirst { it.absolutePath == pendingFocusPath }
            if (idx >= 0) {
                listState.scrollToItem(pendingScrollIndex.coerceIn(0, loaded.lastIndex))
                delay(50)
                runCatching { targetItemFocus.requestFocus() }
            } else {
                listState.scrollToItem(0)
            }
            pendingFocusPath = null
            focusFirstAfterLoad = false
            lockLeftPanel = false
        } else if (focusFirstAfterLoad) {
            listState.scrollToItem(0)
            delay(50)
            runCatching { targetItemFocus.requestFocus() }
            focusFirstAfterLoad = false
            lockLeftPanel = false
        } else {
            lockLeftPanel = false
        }
    }

    val siblingFiles = remember(entries) {
        entries.filter { !it.isDirectory }.map { Uri.fromFile(it) to it.name }
    }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Sol Sütun: Konumlar + Boşluğu Kendi İçinde Olan Bağımsız Gönder Kutusu (Tak diye oturmaz)
        Column(
            modifier = Modifier
                .width(205.dp)
                .fillMaxHeight()
                .focusProperties {
                    canFocus = !lockLeftPanel
                    enter = { if (lockLeftPanel) FocusRequester.Cancel else FocusRequester.Default }
                },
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

            // Üst boşluk AnimatedVisibility içinde -> tamamen pürüzsüz açılıp kapanır
            AnimatedVisibility(
                visible = selectedUris.isNotEmpty(),
                enter = expandVertically(spring(dampingRatio = 0.80f, stiffness = 340f)) + fadeIn(tween(180)),
                exit = shrinkVertically(spring(dampingRatio = 0.84f, stiffness = 360f)) + fadeOut(tween(140)),
            ) {
                Box(modifier = Modifier.padding(top = 12.dp)) {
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
        }

        // Sağ Sütun: Genişleyen Üst Pill (Sort/Filter) + Dosya Listesi
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                            label = tvUiTr("Sırala", "Sort"),
                            containerColor = if (openPanel == TvExplorerPanel.Sort) scheme.primary else scheme.surfaceContainerHigh,
                            contentColor = if (openPanel == TvExplorerPanel.Sort) scheme.onPrimary else scheme.onSurface,
                            onClick = {
                                openPanel = if (openPanel == TvExplorerPanel.Sort) TvExplorerPanel.None else TvExplorerPanel.Sort
                            },
                            modifier = if (!canGoUp) Modifier.focusProperties { left = locKShareFocus } else Modifier,
                        )
                        TvActionPill(
                            label = tvUiTr("Filtrele", "Filter"),
                            containerColor = if (openPanel == TvExplorerPanel.Filter || filterMode != TvFileFilter.All) scheme.primary else scheme.surfaceContainerHigh,
                            contentColor = if (openPanel == TvExplorerPanel.Filter || filterMode != TvFileFilter.All) scheme.onPrimary else scheme.onSurface,
                            onClick = {
                                openPanel = if (openPanel == TvExplorerPanel.Filter) TvExplorerPanel.None else TvExplorerPanel.Filter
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

                    // Aşağı doğru M3 Expressive animasyonla açılan Sırala / Filtrele seçenekleri
                    AnimatedVisibility(
                        visible = openPanel != TvExplorerPanel.None,
                        enter = expandVertically(spring(dampingRatio = 0.78f, stiffness = 360f)) + fadeIn(tween(180)),
                        exit = shrinkVertically(spring(dampingRatio = 0.84f, stiffness = 400f)) + fadeOut(tween(120)),
                    ) {
                        Column(Modifier.padding(top = 10.dp)) {
                            if (openPanel == TvExplorerPanel.Sort) {
                                TvExpressiveSegmentBar(
                                    labels = listOf(
                                        tvUiTr("Ada göre", "Name"),
                                        tvUiTr("Tarihe göre", "Date"),
                                        tvUiTr("Boyuta göre", "Size"),
                                    ),
                                    selectedIndex = sortMode.ordinal,
                                    leftFocus = locKShareFocus,
                                    onSelect = { idx -> sortMode = TvFileSort.entries[idx] },
                                )
                            } else if (openPanel == TvExplorerPanel.Filter) {
                                TvExpressiveSegmentBar(
                                    labels = listOf(
                                        tvUiTr("Tümü", "All"),
                                        tvUiTr("Medya", "Media"),
                                        "APK",
                                    ),
                                    selectedIndex = filterMode.ordinal,
                                    leftFocus = locKShareFocus,
                                    onSelect = { idx -> filterMode = TvFileFilter.entries[idx] },
                                )
                            }
                        }
                    }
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
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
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

                            // Tek katmanlı simetrik satır (iç içe çift kart hatası yok)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = bottomGap.coerceAtLeast(0.dp)),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TvFocusableCard(
                                    onClick = {
                                        if (file.isDirectory) navigateInto(file) else onToggleSelect(uri)
                                    },
                                    shape = cardShape,
                                    containerColor = if (isSelected) scheme.primaryContainer.copy(alpha = 0.65f) else scheme.surfaceContainerLow,
                                    focusedContainerColor = scheme.primaryContainer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(if (isTargetItem) Modifier.focusRequester(targetItemFocus) else Modifier)
                                        .focusProperties { left = nearestLeftFocus },
                                ) { focused ->
                                    val tint = if (focused || isSelected) scheme.onPrimaryContainer else scheme.onSurface
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                                                color = tint.copy(alpha = 0.78f),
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

@Composable
private fun TvExpressiveSegmentBar(
    labels: List<String>,
    selectedIndex: Int,
    leftFocus: FocusRequester,
    onSelect: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shapeSpring = spring<Dp>(dampingRatio = 0.65f, stiffness = 420f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = selectedIndex == index
            val startR by animateDpAsState(
                targetValue = when {
                    selected -> 24.dp
                    index == 0 -> 20.dp
                    else -> 8.dp
                },
                animationSpec = shapeSpring,
                label = "fmSegStartR",
            )
            val endR by animateDpAsState(
                targetValue = when {
                    selected -> 24.dp
                    index == labels.lastIndex -> 20.dp
                    else -> 8.dp
                },
                animationSpec = shapeSpring,
                label = "fmSegEndR",
            )
            val segShape = RoundedCornerShape(
                topStart = startR.coerceAtLeast(0.dp),
                bottomStart = startR.coerceAtLeast(0.dp),
                topEnd = endR.coerceAtLeast(0.dp),
                bottomEnd = endR.coerceAtLeast(0.dp),
            )
            TvFocusableCard(
                onClick = { onSelect(index) },
                shape = segShape,
                containerColor = if (selected) scheme.primary else scheme.surfaceContainerHighest,
                focusedContainerColor = if (selected) scheme.primary else scheme.primaryContainer,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .then(if (index == 0) Modifier.focusProperties { left = leftFocus } else Modifier),
            ) { focused ->
                val fg by animateColorAsState(
                    targetValue = when {
                        selected -> scheme.onPrimary
                        focused -> scheme.onPrimaryContainer
                        else -> scheme.onSurfaceVariant
                    },
                    animationSpec = tween(160),
                    label = "fmSegFg",
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedVisibility(
                        visible = selected,
                        enter = fadeIn(tween(180)) + expandHorizontally(),
                        exit = fadeOut(tween(120)) + shrinkHorizontally(),
                    ) {
                        Row {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
    val containerBg by animateColorAsState(
        targetValue = if (selected) scheme.primaryContainer else Color.Transparent,
        animationSpec = tween(220),
        label = "locBg",
    )
    TvFocusableCard(
        onClick = onClick,
        shape = CircleShape,
        containerColor = containerBg,
        focusedContainerColor = if (selected) scheme.primary else scheme.primaryContainer.copy(alpha = 0.65f),
        modifier = modifier.fillMaxWidth(),
    ) { focused ->
        val tint by animateColorAsState(
            targetValue = when {
                focused && selected -> scheme.onPrimary
                focused -> scheme.onPrimaryContainer
                selected -> scheme.onPrimaryContainer
                else -> scheme.onSurfaceVariant
            },
            animationSpec = tween(180),
            label = "locTint",
        )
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
