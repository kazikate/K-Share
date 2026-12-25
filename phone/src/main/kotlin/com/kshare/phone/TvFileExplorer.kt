@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kshare.core.FileStore
import com.kshare.core.Thumbs
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class TvFileSort { Name, Date, Size }
private enum class TvFileFilter { All, Media, Apk }
private enum class TvExplorerPanel { None, Sort, Filter }
private enum class TvDirNavAnim { Deeper, Up, Switch }

private data class TvFileEntry(
    val file: File,
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val sizeText: String,
    val lastModified: Long,
    val uri: Uri,
    val isApk: Boolean,
)

@Composable
internal fun TvFileExplorerScreen(
    selectedUris: List<Uri>,
    onToggleSelect: (Uri) -> Unit,
    onSendSelected: (List<Uri>) -> Unit,
    onRememberFocus: (FocusRequester) -> Unit,
    onOpenFile: (Uri, String, List<Pair<Uri, String>>) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme

    val rootDir = remember { Environment.getExternalStorageDirectory() }
    val downloadDir = remember { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) }
    val kshareDir = remember { File(downloadDir, "K-Share") }

    var currentDir by remember { mutableStateOf(kshareDir) }
    var navAnim by remember { mutableStateOf(TvDirNavAnim.Switch) }
    var sortMode by remember { mutableStateOf(TvFileSort.Name) }
    var filterMode by remember { mutableStateOf(TvFileFilter.All) }
    var openPanel by remember { mutableStateOf(TvExplorerPanel.None) }
    var lastOpenPanel by remember { mutableStateOf(TvExplorerPanel.Sort) }
    var entries by remember { mutableStateOf<List<TvFileEntry>>(emptyList()) }
    var loadedDirPath by remember { mutableStateOf("") }
    var reloadTick by remember { mutableIntStateOf(0) }
    var scrollToTopPending by remember { mutableStateOf(false) }

    val selectedUriSet = remember(selectedUris) { selectedUris.toHashSet() }
    val folderHistory = remember { mutableMapOf<String, Pair<Int, String?>>() }
    var pendingFocusPath by remember { mutableStateOf<String?>(null) }
    var pendingScrollIndex by remember { mutableIntStateOf(0) }
    var focusFirstAfterLoad by remember { mutableStateOf(false) }

    val transitionFocusAnchor = remember { FocusRequester() }
    val locKShareFocus = remember { FocusRequester() }
    val locDownloadFocus = remember { FocusRequester() }
    val locStorageFocus = remember { FocusRequester() }
    val sendBoxFocus = remember { FocusRequester() }
    val upButtonFocus = remember { FocusRequester() }
    val sortButtonFocus = remember { FocusRequester() }
    val filterButtonFocus = remember { FocusRequester() }
    val panelFirstFocus = remember { FocusRequester() }
    val dirFocusMap = remember { mutableMapOf<String, FocusRequester>() }
    val dirRestoreFocusMap = remember { mutableMapOf<String, FocusRequester>() }

    val activeDirPath = currentDir.absolutePath
    val activeListFocus = remember(activeDirPath) { dirFocusMap.getOrPut(activeDirPath) { FocusRequester() } }

    LaunchedEffect(openPanel) {
        if (openPanel != TvExplorerPanel.None) lastOpenPanel = openPanel
    }

    val canGoUp = currentDir.parentFile != null && activeDirPath != rootDir.absolutePath
    val hasActiveEntries = entries.isNotEmpty() && loadedDirPath == activeDirPath

    fun navigateInto(dir: File, currentScrollIdx: Int) {
        runCatching { transitionFocusAnchor.requestFocus() }
        navAnim = TvDirNavAnim.Deeper
        folderHistory[activeDirPath] = currentScrollIdx to dir.absolutePath
        pendingFocusPath = null
        pendingScrollIndex = 0
        focusFirstAfterLoad = true
        currentDir = dir
    }

    fun navigateUp() {
        val parent = currentDir.parentFile ?: return
        runCatching { transitionFocusAnchor.requestFocus() }
        navAnim = TvDirNavAnim.Up
        val saved = folderHistory[parent.absolutePath]
        pendingScrollIndex = saved?.first ?: 0
        pendingFocusPath = saved?.second
        focusFirstAfterLoad = saved?.second == null
        currentDir = parent
    }

    fun jumpToShortcut(dir: File) {
        if (dir.absolutePath == activeDirPath) return
        navAnim = TvDirNavAnim.Switch
        pendingFocusPath = null
        pendingScrollIndex = 0
        focusFirstAfterLoad = false
        currentDir = dir
    }

    fun closePanelReturningFocus(targetButton: FocusRequester) {
        openPanel = TvExplorerPanel.None
        scope.launch {
            delay(40)
            runCatching { targetButton.requestFocus() }
        }
    }

    BackHandler(enabled = openPanel != TvExplorerPanel.None || canGoUp) {
        if (openPanel != TvExplorerPanel.None) {
            val target = if (openPanel == TvExplorerPanel.Sort) sortButtonFocus else filterButtonFocus
            closePanelReturningFocus(target)
        } else {
            navigateUp()
        }
    }

    LaunchedEffect(activeDirPath, sortMode, filterMode, reloadTick) {
        val dir = currentDir
        val loaded = withContext(Dispatchers.IO) {
            if (dir == kshareDir && !dir.exists()) dir.mkdirs()
            val raw = dir.listFiles()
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

            val mapped = raw.map { f ->
                val isDir = f.isDirectory
                val len = if (isDir) 0L else f.length()
                TvFileEntry(
                    file = f,
                    path = f.absolutePath,
                    name = f.name,
                    isDirectory = isDir,
                    size = len,
                    sizeText = if (isDir) "" else FileStore.sizeText(len),
                    lastModified = f.lastModified(),
                    uri = Uri.fromFile(f),
                    isApk = !isDir && isInstallablePackage(f.name),
                )
            }

            val comparator = when (sortMode) {
                TvFileSort.Name -> compareBy<TvFileEntry> { !it.isDirectory }.thenBy { it.name.lowercase() }
                TvFileSort.Size -> compareBy<TvFileEntry> { !it.isDirectory }.thenByDescending { it.size }
                TvFileSort.Date -> compareBy<TvFileEntry> { !it.isDirectory }.thenByDescending { it.lastModified }
            }
            mapped.sortedWith(comparator)
        }
        entries = loaded
        loadedDirPath = activeDirPath
    }

    val siblingFiles = remember(entries) {
        entries.filter { !it.isDirectory }.map { it.uri to it.name }
    }

    val rightFromLocations = when {
        hasActiveEntries -> activeListFocus
        canGoUp -> upButtonFocus
        else -> sortButtonFocus
    }
    val downFromTopBar = when {
        openPanel != TvExplorerPanel.None -> panelFirstFocus
        hasActiveEntries -> activeListFocus
        else -> FocusRequester.Cancel
    }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Sol Sütun: Konumlar + Bağımsız Gönder Kutusu
        Column(
            modifier = Modifier
                .width(205.dp)
                .fillMaxHeight(),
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
                    verticalArrangement = Arrangement.spacedBy(8.dp),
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
                        selected = activeDirPath == kshareDir.absolutePath,
                        modifier = Modifier
                            .focusRequester(locKShareFocus)
                            .focusProperties {
                                up = FocusRequester.Cancel
                                down = locDownloadFocus
                                right = rightFromLocations
                            },
                        onClick = { jumpToShortcut(kshareDir) },
                    )
                    TvFolderShortcutItem(
                        label = tvUiTr("İndirilenler", "Downloads"),
                        selected = activeDirPath == downloadDir.absolutePath,
                        modifier = Modifier
                            .focusRequester(locDownloadFocus)
                            .focusProperties {
                                up = locKShareFocus
                                down = locStorageFocus
                                right = rightFromLocations
                            },
                        onClick = { jumpToShortcut(downloadDir) },
                    )
                    TvFolderShortcutItem(
                        label = tvUiTr("Depolama", "Storage"),
                        selected = activeDirPath == rootDir.absolutePath,
                        modifier = Modifier
                            .focusRequester(locStorageFocus)
                            .focusProperties {
                                up = locDownloadFocus
                                down = if (selectedUris.isNotEmpty()) sendBoxFocus else FocusRequester.Cancel
                                right = rightFromLocations
                            },
                        onClick = { jumpToShortcut(rootDir) },
                    )
                }
            }

            AnimatedVisibility(
                visible = selectedUris.isNotEmpty(),
                enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
                exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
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
                                        right = rightFromLocations
                                    },
                            )
                        }
                    }
                }
            }
        }

        // Sağ Sütun: Görünmez odak çapası + Üst Bar + Animasyonlu Dosya Listesi
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            Box(
                modifier = Modifier
                    .size(1.dp)
                    .focusRequester(transitionFocusAnchor)
                    .focusable(),
            )

            Column(
                modifier = Modifier.fillMaxSize(),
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
                                        .focusProperties {
                                            up = FocusRequester.Cancel
                                            left = locKShareFocus
                                            down = downFromTopBar
                                        },
                                )
                            }
                            Text(
                                text = activeDirPath,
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
                                modifier = Modifier
                                    .focusRequester(sortButtonFocus)
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        if (!canGoUp) left = locKShareFocus
                                        down = downFromTopBar
                                    },
                            )
                            TvActionPill(
                                label = tvUiTr("Filtrele", "Filter"),
                                containerColor = if (openPanel == TvExplorerPanel.Filter || filterMode != TvFileFilter.All) scheme.primary else scheme.surfaceContainerHigh,
                                contentColor = if (openPanel == TvExplorerPanel.Filter || filterMode != TvFileFilter.All) scheme.onPrimary else scheme.onSurface,
                                onClick = {
                                    openPanel = if (openPanel == TvExplorerPanel.Filter) TvExplorerPanel.None else TvExplorerPanel.Filter
                                },
                                modifier = Modifier
                                    .focusRequester(filterButtonFocus)
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        down = downFromTopBar
                                    },
                            )
                            TvActionPill(
                                label = tvUiTr("Yenile", "Refresh"),
                                icon = Icons.Filled.Refresh,
                                containerColor = scheme.secondaryContainer,
                                contentColor = scheme.onSecondaryContainer,
                                onClick = { reloadTick++ },
                                modifier = Modifier.focusProperties {
                                    up = FocusRequester.Cancel
                                    right = FocusRequester.Cancel
                                    down = downFromTopBar
                                },
                            )
                        }

                        AnimatedVisibility(
                            visible = openPanel != TvExplorerPanel.None,
                            enter = expandVertically(
                                animationSpec = motion.defaultSpatialSpec(),
                                expandFrom = Alignment.Top,
                            ) + fadeIn(motion.defaultEffectsSpec()),
                            exit = shrinkVertically(
                                animationSpec = motion.fastSpatialSpec(),
                                shrinkTowards = Alignment.Top,
                            ) + fadeOut(motion.fastEffectsSpec()),
                        ) {
                            Box(Modifier.padding(top = 10.dp)) {
                                AnimatedContent(
                                    targetState = lastOpenPanel,
                                    transitionSpec = {
                                        fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
                                    },
                                    label = "explorerPanelContent",
                                ) { panel ->
                                    if (panel == TvExplorerPanel.Sort) {
                                        TvExpressiveSegmentBar(
                                            labels = listOf(
                                                tvUiTr("Ada göre", "Name"),
                                                tvUiTr("Tarihe göre", "Date"),
                                                tvUiTr("Boyuta göre", "Size"),
                                            ),
                                            selectedIndex = sortMode.ordinal,
                                            firstFocus = panelFirstFocus,
                                            leftFocus = locKShareFocus,
                                            downFocus = if (hasActiveEntries) activeListFocus else FocusRequester.Cancel,
                                            onSelect = { idx ->
                                                scrollToTopPending = true
                                                sortMode = TvFileSort.entries[idx]
                                                closePanelReturningFocus(sortButtonFocus)
                                            },
                                        )
                                    } else {
                                        TvExpressiveSegmentBar(
                                            labels = listOf(
                                                tvUiTr("Tümü", "All"),
                                                tvUiTr("Medya", "Media"),
                                                "APK",
                                            ),
                                            selectedIndex = filterMode.ordinal,
                                            firstFocus = panelFirstFocus,
                                            leftFocus = locKShareFocus,
                                            downFocus = if (hasActiveEntries) activeListFocus else FocusRequester.Cancel,
                                            onSelect = { idx ->
                                                scrollToTopPending = true
                                                filterMode = TvFileFilter.entries[idx]
                                                closePanelReturningFocus(filterButtonFocus)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                AnimatedContent(
                    targetState = activeDirPath,
                    transitionSpec = {
                        val slideSpec = motion.defaultSpatialSpec<IntOffset>()
                        when (navAnim) {
                            TvDirNavAnim.Deeper ->
                                (slideInHorizontally(slideSpec) { it / 8 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
                                    (slideOutHorizontally(slideSpec) { -it / 8 } + fadeOut(motion.fastEffectsSpec()))
                            TvDirNavAnim.Up ->
                                (slideInHorizontally(slideSpec) { -it / 8 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
                                    (slideOutHorizontally(slideSpec) { it / 8 } + fadeOut(motion.fastEffectsSpec()))
                            TvDirNavAnim.Switch ->
                                (slideInVertically(slideSpec) { it / 12 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
                                    (slideOutVertically(slideSpec) { -it / 12 } + fadeOut(motion.fastEffectsSpec()))
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    label = "tvDirTransition",
                ) { dirPath ->
                    val listState = rememberLazyListState()
                    val dirEntries = if (dirPath == loadedDirPath) entries else emptyList()
                    val dirListFocus = remember(dirPath) { dirFocusMap.getOrPut(dirPath) { FocusRequester() } }
                    val dirRestoreFocus = remember(dirPath) { dirRestoreFocusMap.getOrPut(dirPath) { FocusRequester() } }

                    LaunchedEffect(dirPath, loadedDirPath, entries, scrollToTopPending) {
                        if (dirPath != activeDirPath || loadedDirPath != dirPath) return@LaunchedEffect

                        if (scrollToTopPending) {
                            listState.scrollToItem(0)
                            scrollToTopPending = false
                        }

                        if (entries.isEmpty()) {
                            if (canGoUp && focusFirstAfterLoad) {
                                delay(40)
                                runCatching { upButtonFocus.requestFocus() }
                            }
                            pendingFocusPath = null
                            focusFirstAfterLoad = false
                        } else if (pendingFocusPath != null) {
                            val idx = entries.indexOfFirst { it.path == pendingFocusPath }
                            if (idx >= 0) {
                                listState.scrollToItem(pendingScrollIndex.coerceIn(0, entries.lastIndex))
                                delay(45)
                                runCatching { dirRestoreFocus.requestFocus() }
                            } else {
                                listState.scrollToItem(0)
                                delay(45)
                                runCatching { dirListFocus.requestFocus() }
                            }
                            pendingFocusPath = null
                            focusFirstAfterLoad = false
                        } else if (focusFirstAfterLoad) {
                            listState.scrollToItem(0)
                            delay(45)
                            runCatching { dirListFocus.requestFocus() }
                            focusFirstAfterLoad = false
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (dirPath != activeDirPath) Modifier.focusProperties { canFocus = false }
                                else Modifier,
                            ),
                    ) {
                        if (dirEntries.isEmpty() && loadedDirPath == dirPath) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = scheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxSize(),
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
                            val firstVisIdx = listState.firstVisibleItemIndex.coerceIn(0, (dirEntries.size - 1).coerceAtLeast(0))

                            SheetScrollFadeBox(
                                listState = listState,
                                fadeColor = scheme.background,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                LazyColumn(
                                    state = listState,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                ) {
                                    itemsIndexed(dirEntries, key = { _, item -> item.path }) { idx, item ->
                                        val isLastItem = idx == dirEntries.lastIndex
                                        val isSelected = item.uri in selectedUriSet
                                        val prevSelected = idx > 0 && dirEntries[idx - 1].uri in selectedUriSet
                                        val nextSelected = idx < dirEntries.lastIndex && dirEntries[idx + 1].uri in selectedUriSet

                                        val topR by animateDpAsState(
                                            targetValue = if (isSelected && prevSelected) 6.dp else 20.dp,
                                            animationSpec = motion.fastSpatialSpec(),
                                            label = "fmTopR",
                                        )
                                        val botR by animateDpAsState(
                                            targetValue = if (isSelected && nextSelected) 6.dp else 20.dp,
                                            animationSpec = motion.fastSpatialSpec(),
                                            label = "fmBotR",
                                        )
                                        val bottomGap by animateDpAsState(
                                            targetValue = if (isSelected && nextSelected) 2.dp else 8.dp,
                                            animationSpec = motion.fastSpatialSpec(),
                                            label = "fmGap",
                                        )
                                        val cardShape = RoundedCornerShape(
                                            topStart = topR.coerceAtLeast(0.dp),
                                            topEnd = topR.coerceAtLeast(0.dp),
                                            bottomStart = botR.coerceAtLeast(0.dp),
                                            bottomEnd = botR.coerceAtLeast(0.dp),
                                        )

                                        val visibleRow = (idx - listState.firstVisibleItemIndex).coerceAtLeast(0)
                                        val nearestLeftFocus = when {
                                            visibleRow == 0 -> locKShareFocus
                                            visibleRow == 1 -> locDownloadFocus
                                            visibleRow == 2 -> locStorageFocus
                                            selectedUris.isNotEmpty() -> sendBoxFocus
                                            else -> locStorageFocus
                                        }

                                        val isRestoreTarget = pendingFocusPath != null && item.path == pendingFocusPath
                                        val itemRequestersMod = Modifier
                                            .then(if (idx == firstVisIdx) Modifier.focusRequester(dirListFocus) else Modifier)
                                            .then(if (isRestoreTarget) Modifier.focusRequester(dirRestoreFocus) else Modifier)

                                        val itemAnimMod = Modifier
                                            .animateItem(
                                                fadeInSpec = motion.defaultEffectsSpec(),
                                                fadeOutSpec = motion.fastEffectsSpec(),
                                                placementSpec = motion.defaultSpatialSpec(),
                                            )
                                            .fillMaxWidth()
                                            .padding(bottom = bottomGap.coerceAtLeast(0.dp))

                                        if (item.isDirectory) {
                                            TvFocusableCard(
                                                onClick = { navigateInto(item.file, listState.firstVisibleItemIndex) },
                                                shape = cardShape,
                                                containerColor = scheme.surfaceContainerLow,
                                                focusedContainerColor = scheme.primaryContainer,
                                                modifier = itemAnimMod
                                                    .then(itemRequestersMod)
                                                    .focusProperties {
                                                        left = nearestLeftFocus
                                                        right = FocusRequester.Cancel
                                                        if (isLastItem) down = FocusRequester.Cancel
                                                    },
                                            ) { focused ->
                                                val tint = if (focused) scheme.onPrimaryContainer else scheme.onSurface
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                ) {
                                                    TvFileAvatar(item = item, selected = false)
                                                    Column(Modifier.weight(1f)) {
                                                        Text(
                                                            text = item.name,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = tint,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Text(
                                                            text = tvUiTr("Klasör", "Folder"),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = tint.copy(alpha = 0.76f),
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            val rowFocus = remember(item.path) { FocusRequester() }
                                            val openBtnFocus = remember(item.path) { FocusRequester() }
                                            val deleteBtnFocus = remember(item.path) { FocusRequester() }

                                            Box(modifier = itemAnimMod) {
                                                TvFocusableCard(
                                                    onClick = { onToggleSelect(item.uri) },
                                                    shape = cardShape,
                                                    containerColor = if (isSelected) scheme.primaryContainer.copy(alpha = 0.62f) else scheme.surfaceContainerLow,
                                                    focusedContainerColor = scheme.primaryContainer,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .focusRequester(rowFocus)
                                                        .then(itemRequestersMod)
                                                        .focusProperties {
                                                            left = nearestLeftFocus
                                                            right = openBtnFocus
                                                            if (isLastItem) down = FocusRequester.Cancel
                                                        },
                                                ) { focused ->
                                                    val tint = if (focused || isSelected) scheme.onPrimaryContainer else scheme.onSurface
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 110.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                    ) {
                                                        TvFileAvatar(item = item, selected = isSelected)
                                                        Column(Modifier.weight(1f)) {
                                                            Text(
                                                                text = item.name,
                                                                style = MaterialTheme.typography.titleSmall,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = tint,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                            Text(
                                                                text = item.sizeText +
                                                                    if (isSelected) tvUiTr(" · Seçildi", " · Selected") else "",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = tint.copy(alpha = 0.76f),
                                                            )
                                                        }
                                                    }
                                                }

                                                Row(
                                                    modifier = Modifier
                                                        .align(Alignment.CenterEnd)
                                                        .zIndex(2f)
                                                        .padding(end = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    TvFocusableCard(
                                                        onClick = {
                                                            onRememberFocus(openBtnFocus)
                                                            onOpenFile(item.uri, item.name, siblingFiles)
                                                        },
                                                        shape = CircleShape,
                                                        containerColor = scheme.secondary,
                                                        focusedContainerColor = scheme.primary,
                                                        modifier = Modifier
                                                            .size(40.dp)
                                                            .focusRequester(openBtnFocus)
                                                            .focusProperties {
                                                                left = rowFocus
                                                                right = deleteBtnFocus
                                                                if (isLastItem) down = FocusRequester.Cancel
                                                            },
                                                    ) { focused ->
                                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = if (item.isApk) Icons.Filled.Build else Icons.Filled.PlayArrow,
                                                                contentDescription = null,
                                                                tint = if (focused) scheme.onPrimary else scheme.onSecondary,
                                                                modifier = Modifier.size(20.dp),
                                                            )
                                                        }
                                                    }

                                                    TvFocusableCard(
                                                        onClick = {
                                                            if (runCatching { item.file.delete() }.getOrDefault(false)) {
                                                                reloadTick++
                                                            } else {
                                                                Toast.makeText(ctx, tvUiTr("Silinemedi", "Could not delete"), Toast.LENGTH_SHORT).show()
                                                            }
                                                        },
                                                        shape = CircleShape,
                                                        containerColor = scheme.errorContainer,
                                                        focusedContainerColor = scheme.error,
                                                        modifier = Modifier
                                                            .size(40.dp)
                                                            .focusRequester(deleteBtnFocus)
                                                            .focusProperties {
                                                                left = openBtnFocus
                                                                right = FocusRequester.Cancel
                                                                if (isLastItem) down = FocusRequester.Cancel
                                                            },
                                                    ) { focused ->
                                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = Icons.Filled.Delete,
                                                                contentDescription = null,
                                                                tint = if (focused) scheme.onError else scheme.onErrorContainer,
                                                                modifier = Modifier.size(19.dp),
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
                }
            }
        }
    }
}

@Composable
private fun TvFileAvatar(
    item: TvFileEntry,
    selected: Boolean,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val thumb by produceState<Bitmap?>(
        initialValue = if (item.isDirectory) null else Thumbs.cached(item.uri, 128),
        item.path,
    ) {
        if (!item.isDirectory && value == null) {
            delay(80)
            value = Thumbs.loadAsync(ctx, item.uri, item.name, 128)
        }
    }

    val bmp = thumb
    val isApkWithIcon = item.isApk && bmp != null && !selected
    val cookieShape = MaterialShapes.Cookie9Sided.toShape()
    val normalShape = RoundedCornerShape(14.dp)
    val shape = if (selected) cookieShape else normalShape

    val container by animateColorAsState(
        targetValue = when {
            selected -> scheme.primary
            isApkWithIcon -> Color.Transparent
            item.isDirectory -> scheme.tertiaryContainer
            else -> scheme.primaryContainer
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "tvFileAvatarBg",
    )
    val onContainer = if (item.isDirectory) scheme.onTertiaryContainer else scheme.onPrimaryContainer
    val checkScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = motion.fastSpatialSpec(),
        label = "tvFileCheckPop",
    )

    Box(
        modifier = Modifier
            .size(44.dp)
            .then(if (isApkWithIcon) Modifier else Modifier.clip(shape))
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        when {
            selected -> {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = scheme.onPrimary,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { scaleX = checkScale; scaleY = checkScale },
                )
            }
            bmp != null -> {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = if (item.isApk) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            item.isDirectory -> {
                FolderGlyph(24.dp, onContainer)
            }
            else -> {
                Text(
                    text = item.name.substringAfterLast('.', "?").take(4).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = onContainer,
                )
            }
        }
    }
}

@Composable
private fun TvExpressiveSegmentBar(
    labels: List<String>,
    selectedIndex: Int,
    firstFocus: FocusRequester,
    leftFocus: FocusRequester,
    downFocus: FocusRequester,
    onSelect: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = selectedIndex == index
            val startR by animateDpAsState(
                targetValue = when {
                    selected -> 24.dp
                    index == 0 -> 20.dp
                    else -> 8.dp
                },
                animationSpec = motion.fastSpatialSpec(),
                label = "fmSegStartR",
            )
            val endR by animateDpAsState(
                targetValue = when {
                    selected -> 24.dp
                    index == labels.lastIndex -> 20.dp
                    else -> 8.dp
                },
                animationSpec = motion.fastSpatialSpec(),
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
                    .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier)
                    .focusProperties {
                        if (index == 0) left = leftFocus
                        if (index == labels.lastIndex) right = FocusRequester.Cancel
                        down = downFocus
                    },
            ) { focused ->
                val fg by animateColorAsState(
                    targetValue = when {
                        selected -> scheme.onPrimary
                        focused -> scheme.onPrimaryContainer
                        else -> scheme.onSurfaceVariant
                    },
                    animationSpec = motion.fastEffectsSpec(),
                    label = "fmSegFg",
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selected) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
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
    val motion = MaterialTheme.motionScheme
    TvFocusableCard(
        onClick = onClick,
        shape = CircleShape,
        containerColor = if (selected) scheme.primaryContainer else Color.Transparent,
        focusedContainerColor = if (selected) scheme.primary else scheme.primaryContainer.copy(alpha = 0.72f),
        modifier = modifier.fillMaxWidth(),
    ) { focused ->
        val tint by animateColorAsState(
            targetValue = when {
                focused && selected -> scheme.onPrimary
                focused -> scheme.onPrimaryContainer
                selected -> scheme.onPrimaryContainer
                else -> scheme.onSurfaceVariant
            },
            animationSpec = motion.fastEffectsSpec(),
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
