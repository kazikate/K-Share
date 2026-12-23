@file:OptIn(
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
)

package com.kshare.phone

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingToolbarColors
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kshare.core.DeleteResult
import com.kshare.core.FileActions
import com.kshare.core.FileBrowser
import com.kshare.core.FileEntry
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun FileManager(
    onPickFiles: (List<Uri>) -> Unit,
    onLaunchExternal: (Intent) -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val root = remember { FileBrowser.root }
    val cookie = MaterialShapes.Cookie9Sided.toShape()
    val hazeState = remember { HazeState() }
    val barColor = scheme.background
    val prefs = remember {
        ctx.applicationContext.getSharedPreferences("kshare_file_manager", Context.MODE_PRIVATE)
    }

    var access by remember { mutableStateOf(FileBrowser.hasAllFilesAccess()) }
    var stack by remember { mutableStateOf(listOf(root)) }
    var navForward by remember { mutableStateOf(true) }
    val dir = stack.last()

    var tick by remember { mutableIntStateOf(0) }
    var selection by remember { mutableStateOf(setOf<String>()) }
    var zipping by remember { mutableStateOf(false) }
    var extractingName by remember { mutableStateOf<String?>(null) }
    val busy = zipping || extractingName != null

    val dirCache = remember { mutableStateMapOf<String, List<FileEntry>>() }
    val visibleCache = remember { mutableStateMapOf<String, Pair<FilterSortKey, List<FileEntry>>>() }

    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(FileFilter.All) }
    var sortField by remember {
        mutableStateOf(
            SortField.entries.getOrElse(prefs.getInt("sort_field", SortField.Name.ordinal)) { SortField.Name },
        )
    }
    var sortAsc by remember { mutableStateOf(prefs.getBoolean("sort_asc", true)) }

    var showFilterSheet by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showExternalSheet by remember { mutableStateOf(false) }
    var actionEntry by remember { mutableStateOf<FileEntry?>(null) }
    var deleting by remember { mutableStateOf<List<FileEntry>?>(null) }
    var renaming by remember { mutableStateOf<FileEntry?>(null) }

    val searchFocus = remember { FocusRequester() }
    val currentKey = FilterSortKey(query, filter, sortField, sortAsc)

    val quickFolders = remember(root) {
        listOf(
            R.string.chip_storage to root,
            R.string.chip_downloads to File(root, "Download"),
            null to File(root, "Download/K-Share"),
            R.string.chip_camera to File(root, "DCIM"),
            R.string.chip_documents to File(root, "Documents"),
        )
    }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        selection = emptySet()
        tick++
    }

    LifecycleResumeEffect(Unit) {
        access = FileBrowser.hasAllFilesAccess()
        tick++
        onPauseOrDispose { }
    }

    LaunchedEffect(dir.path, tick) {
        val loaded = withContext(Dispatchers.IO) { FileBrowser.list(dir) }.orEmpty()
        dirCache[dir.path] = loaded
    }

    val rawEntries = dirCache[dir.path]
    LaunchedEffect(dir.path, rawEntries, currentKey) {
        val src = rawEntries ?: return@LaunchedEffect
        val computed = filterAndSortEntries(
            source = src,
            query = currentKey.query,
            filter = currentKey.filter,
            sortField = currentKey.sortField,
            sortAsc = currentKey.sortAsc,
        )
        visibleCache[dir.path] = currentKey to computed
    }

    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            delay(100)
            runCatching { searchFocus.requestFocus() }
        } else {
            query = ""
        }
    }

    fun navigateToSubfolder(target: File) {
        if (target == dir) return
        selection = emptySet()
        navForward = true
        stack = if (target == root) listOf(root) else stack + target
    }

    fun navigateToQuickFolder(target: File, targetIndex: Int) {
        if (target == dir) return
        val curIndex = quickFolders.indexOfFirst { it.second == dir }
        navForward = if (curIndex >= 0) targetIndex >= curIndex else target != root
        selection = emptySet()
        stack = if (target == root) listOf(root) else listOf(root, target)
    }

    fun goUp() {
        selection = emptySet()
        if (stack.size > 1) {
            navForward = false
            stack = stack.dropLast(1)
        } else {
            onBack()
        }
    }

    BackHandler(enabled = !busy) {
        when {
            selection.isNotEmpty() -> selection = emptySet()
            searchOpen -> searchOpen = false
            stack.size > 1 -> goUp()
            else -> onBack()
        }
    }

    fun sendEntries(entries: List<FileEntry>) {
        if (entries.isEmpty() || busy) return
        val hasDir = entries.any { it.isDir }
        if (!hasDir) {
            onPickFiles(entries.map { Uri.fromFile(it.file) })
            return
        }
        zipping = true
        scope.launch {
            val uris = withContext(Dispatchers.IO) {
                entries.mapNotNull { entry ->
                    if (entry.isDir) zipFolderToCache(ctx, entry.file) else Uri.fromFile(entry.file)
                }
            }
            zipping = false
            if (uris.isNotEmpty()) {
                onPickFiles(uris)
            } else {
                Toast.makeText(
                    ctx,
                    fmTr("Klasör boş veya sıkıştırılamadı.", "Folder is empty or could not be zipped."),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    fun extractZipEntry(entry: FileEntry) {
        if (busy) return
        extractingName = entry.name
        scope.launch {
            val outDir = withContext(Dispatchers.IO) { ZipSafety.extractZipHere(entry.file) }
            extractingName = null
            if (outDir != null) {
                if (Build.VERSION.SDK_INT >= 30) {
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                }
                tick++
                Toast.makeText(
                    ctx,
                    fmTr("\"${outDir.name}\" klasörüne çıkarıldı.", "Extracted to \"${outDir.name}\"."),
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                if (Build.VERSION.SDK_INT >= 30) {
                    view.performHapticFeedback(HapticFeedbackConstants.REJECT)
                }
                Toast.makeText(
                    ctx,
                    fmTr("ZIP dosyası çıkarılamadı.", "Failed to extract ZIP archive."),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    val currentVisible = visibleCache[dir.path]?.second
    val picked = remember(rawEntries, selection) {
        rawEntries.orEmpty().filter { it.file.path in selection }
    }
    val allVisiblePaths = remember(currentVisible) {
        currentVisible.orEmpty().map { it.file.path }.toSet()
    }
    val allSelected = allVisiblePaths.isNotEmpty() && selection.containsAll(allVisiblePaths)

    fun toggle(path: String) {
        selection = if (path in selection) selection - path else selection + path
    }

    fun selectAllOrNone() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        selection = if (allSelected) emptySet() else allVisiblePaths
    }

    Scaffold(
        containerColor = scheme.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .frostedBar(
                        hazeState = hazeState,
                        color = barColor,
                        strength = 1f,
                        tintAlpha = 0.58f,
                        blurRadius = 26.dp,
                        progressive = true,
                    ),
            ) {
                TopAppBar(
                    title = {
                        val titleKey = Triple(selection.size, dir == root, dir.name)
                        Column(modifier = Modifier.padding(start = 6.dp)) {
                            AnimatedContent(
                                targetState = titleKey,
                                transitionSpec = {
                                    val countUp = targetState.first >= initialState.first
                                    val slideSpec = spring<IntOffset>(dampingRatio = 0.78f, stiffness = 460f)
                                    val fadeSpec = motion.fastEffectsSpec<Float>()
                                    if (countUp) {
                                        (slideInVertically(slideSpec) { it / 2 } + fadeIn(fadeSpec)) togetherWith
                                            (slideOutVertically(slideSpec) { -it / 2 } + fadeOut(fadeSpec))
                                    } else {
                                        (slideInVertically(slideSpec) { -it / 2 } + fadeIn(fadeSpec)) togetherWith
                                            (slideOutVertically(slideSpec) { it / 2 } + fadeOut(fadeSpec))
                                    }
                                },
                                label = "fileManagerTitle",
                            ) { (selCount, isRoot, dirName) ->
                                Text(
                                    text = when {
                                        selCount > 0 -> stringResource(R.string.files_selected_count, selCount)
                                        isRoot -> stringResource(R.string.action_pick_files)
                                        else -> dirName
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            AnimatedVisibility(
                                visible = selection.isEmpty(),
                                enter = expandVertically(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
                                exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
                            ) {
                                Text(
                                    text = dir.absolutePath.removePrefix(root.absolutePath).ifEmpty { "/" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        FilledTonalIconButton(
                            enabled = !busy,
                            onClick = {
                                if (selection.isNotEmpty()) selection = emptySet() else goUp()
                            },
                            modifier = Modifier.padding(start = 8.dp),
                        ) {
                            AnimatedContent(
                                targetState = selection.isNotEmpty(),
                                transitionSpec = {
                                    (scaleIn(spring(dampingRatio = 0.6f, stiffness = 420f), initialScale = 0.65f) +
                                        fadeIn(motion.fastEffectsSpec())) togetherWith
                                        (scaleOut(motion.fastSpatialSpec(), targetScale = 0.65f) +
                                            fadeOut(motion.fastEffectsSpec()))
                                },
                                label = "navIconSwitch",
                            ) { selectingNow ->
                                Icon(
                                    imageVector = if (selectingNow) Icons.Filled.Close else Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    quickFolders.forEachIndexed { idx, (resId, folder) ->
                        val label = if (resId != null) stringResource(resId) else "K-Share"
                        ExpressiveFolderChip(
                            label = label,
                            selected = dir == folder,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                navigateToQuickFolder(folder, idx)
                            },
                        )
                    }
                }

                AnimatedVisibility(
                    visible = filter != FileFilter.All || sortField != SortField.Name || !sortAsc,
                    enter = expandVertically(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
                    exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (filter != FileFilter.All) {
                            InputChip(
                                selected = true,
                                onClick = { filter = FileFilter.All },
                                label = { Text(filter.label()) },
                                trailingIcon = {
                                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                            )
                        }
                        if (sortField != SortField.Name || !sortAsc) {
                            AssistChip(
                                onClick = { showSortSheet = true },
                                label = { Text("${sortField.label()} · ${if (sortAsc) "↑" else "↓"}") },
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = extractingName != null,
                    enter = expandVertically(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
                    exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = scheme.primaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            LoadingIndicator(
                                modifier = Modifier.size(18.dp),
                                color = scheme.onPrimaryContainer,
                            )
                            Text(
                                text = fmTr(
                                    "Çıkarılıyor: ${extractingName.orEmpty()}",
                                    "Extracting: ${extractingName.orEmpty()}",
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))
            }
        },
    ) { pad ->
        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = dir.path,
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = hazeState),
                transitionSpec = {
                    val slideSpec = spring<IntOffset>(dampingRatio = 0.80f, stiffness = 420f)
                    val fadeSpec = motion.fastEffectsSpec<Float>()
                    if (navForward) {
                        (slideInHorizontally(slideSpec) { it / 4 } + fadeIn(fadeSpec)) togetherWith
                            (slideOutHorizontally(slideSpec) { -it / 4 } + fadeOut(fadeSpec))
                    } else {
                        (slideInHorizontally(slideSpec) { -it / 4 } + fadeIn(fadeSpec)) togetherWith
                            (slideOutHorizontally(slideSpec) { it / 4 } + fadeOut(fadeSpec))
                    }
                },
                label = "folderTransition",
            ) { activePath ->
                val list = visibleCache[activePath]?.second
                val listState = rememberLazyListState()
                val currentSelection by rememberUpdatedState(selection)
                val currentOrderedPaths by rememberUpdatedState(list.orEmpty().map { it.file.path })
                val currentBusy by rememberUpdatedState(busy)
                var autoScrollSpeed by remember { mutableFloatStateOf(0f) }

                LaunchedEffect(filter, sortField, sortAsc) {
                    if (activePath == dir.path && listState.firstVisibleItemIndex > 0) {
                        listState.scrollToItem(0)
                    }
                }

                LaunchedEffect(autoScrollSpeed) {
                    if (autoScrollSpeed == 0f) return@LaunchedEffect
                    while (true) {
                        listState.scrollBy(autoScrollSpeed)
                        delay(16)
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(activePath) {
                            var anchorIdx = -1
                            var lastIdx = -1
                            var dragAdding = true
                            var baseSel = emptySet<String>()

                            fun hitIndex(yPx: Float): Int {
                                val info = listState.layoutInfo
                                val visible = info.visibleItemsInfo.filter { it.key is String && (it.key as String) in currentOrderedPaths }
                                if (visible.isEmpty()) return -1
                                val y = yPx.toInt() - info.beforeContentPadding
                                val hit = visible.firstOrNull { y in it.offset..(it.offset + it.size) }
                                    ?: visible.minByOrNull { abs((it.offset + it.size / 2) - y) }
                                val path = hit?.key as? String ?: return -1
                                return currentOrderedPaths.indexOf(path)
                            }

                            detectDragGesturesAfterLongPress(
                                onDragStart = { offset ->
                                    if (currentBusy) return@detectDragGesturesAfterLongPress
                                    val idx = hitIndex(offset.y)
                                    if (idx < 0) return@detectDragGesturesAfterLongPress
                                    val path = currentOrderedPaths[idx]
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    anchorIdx = idx
                                    lastIdx = idx
                                    baseSel = currentSelection
                                    dragAdding = path !in baseSel
                                    selection = if (dragAdding) baseSel + path else baseSel - path
                                },
                                onDragCancel = {
                                    anchorIdx = -1
                                    lastIdx = -1
                                    autoScrollSpeed = 0f
                                },
                                onDragEnd = {
                                    anchorIdx = -1
                                    lastIdx = -1
                                    autoScrollSpeed = 0f
                                },
                                onDrag = { change, _ ->
                                    if (currentBusy || anchorIdx < 0) return@detectDragGesturesAfterLongPress
                                    change.consume()
                                    val y = change.position.y
                                    val h = size.height.toFloat()
                                    autoScrollSpeed = when {
                                        y < 180f -> -18f
                                        y > h - 220f -> 18f
                                        else -> 0f
                                    }
                                    val idx = hitIndex(y)
                                    if (idx >= 0 && idx != lastIdx) {
                                        lastIdx = idx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val lo = minOf(anchorIdx, idx)
                                        val hi = maxOf(anchorIdx, idx)
                                        val rangePaths = currentOrderedPaths.subList(lo, hi + 1)
                                        selection = if (dragAdding) baseSel + rangePaths else baseSel - rangePaths
                                    }
                                },
                            )
                        },
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = (pad.calculateTopPadding() - 14.dp).coerceAtLeast(0.dp),
                        bottom = pad.calculateBottomPadding() + if (selection.isNotEmpty()) 176.dp else 112.dp,
                    ),
                ) {
                    if (!access) {
                        item {
                            Card(
                                Modifier.fillMaxWidth().padding(bottom = 10.dp),
                                shape = MaterialTheme.shapes.extraLarge,
                            ) {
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

                    if (list != null && list.isEmpty()) {
                        item(key = "empty_folder_card") {
                            val isFiltering = query.isNotBlank() || filter != FileFilter.All
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                color = scheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(cookie)
                                            .background(if (isFiltering) scheme.secondaryContainer else scheme.primaryContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (isFiltering) {
                                            Icon(
                                                imageVector = Icons.Filled.Search,
                                                contentDescription = null,
                                                tint = scheme.onSecondaryContainer,
                                                modifier = Modifier.size(28.dp),
                                            )
                                        } else {
                                            FolderGlyph(30.dp, scheme.onPrimaryContainer)
                                        }
                                    }
                                    Text(
                                        text = if (isFiltering) {
                                            fmTr("Eşleşen dosya yok", "No matching files")
                                        } else {
                                            fmTr("Bu klasör boş", "This folder is empty")
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onSurface,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = if (isFiltering) {
                                            fmTr(
                                                "Arama metnini veya dosya türü filtresini temizleyip tekrar dene.",
                                                "Try clearing your search query or file type filter.",
                                            )
                                        } else {
                                            stringResource(R.string.files_empty_or_no_access)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    } else if (list != null) {
                        itemsIndexed(list, key = { _, e -> e.file.path }) { idx, e ->
                            val isSel = e.file.path in selection
                            val prevSel = idx > 0 && list[idx - 1].file.path in selection
                            val nextSel = idx < list.lastIndex && list[idx + 1].file.path in selection
                            EntryRow(
                                e = e,
                                shape = cookie,
                                isFirst = idx == 0,
                                selected = isSel,
                                prevSelected = prevSel,
                                nextSelected = nextSel,
                                selecting = selection.isNotEmpty(),
                                onClick = {
                                    if (busy) return@EntryRow
                                    if (selection.isNotEmpty()) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        toggle(e.file.path)
                                    } else if (e.isDir) {
                                        navigateToSubfolder(e.file)
                                    } else {
                                        onPickFiles(listOf(Uri.fromFile(e.file)))
                                    }
                                },
                                onMenu = { if (!busy) actionEntry = e },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(220),
                                    placementSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                                    fadeOutSpec = tween(160),
                                ),
                            )
                        }
                    }
                }
            }

            BottomFadeScrim(Modifier.align(Alignment.BottomCenter).imePadding())

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AnimatedVisibility(
                    visible = selection.isNotEmpty(),
                    enter = slideInVertically(spring(dampingRatio = 0.48f, stiffness = 380f)) { it } +
                        scaleIn(spring(dampingRatio = 0.48f, stiffness = 380f), initialScale = 0.55f) +
                        fadeIn(motion.fastEffectsSpec()),
                    exit = slideOutVertically(motion.fastSpatialSpec()) { it } +
                        scaleOut(motion.fastSpatialSpec(), targetScale = 0.55f) +
                        fadeOut(motion.fastEffectsSpec()),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val selAllBg by animateColorAsState(
                            targetValue = if (allSelected) scheme.primaryContainer else scheme.secondaryContainer,
                            animationSpec = motion.fastEffectsSpec(),
                            label = "selAllBg",
                        )
                        val selAllFg by animateColorAsState(
                            targetValue = if (allSelected) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                            animationSpec = motion.fastEffectsSpec(),
                            label = "selAllFg",
                        )
                        SpringCircleButton(
                            onClick = { if (!busy) selectAllOrNone() },
                            containerColor = selAllBg,
                            contentColor = selAllFg,
                            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
                            size = 56.dp,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = stringResource(R.string.cd_select_all),
                                modifier = Modifier.size(26.dp),
                            )
                        }

                        SpringCircleButton(
                            onClick = { if (!busy) deleting = picked },
                            containerColor = scheme.errorContainer,
                            contentColor = scheme.onErrorContainer,
                            border = BorderStroke(1.dp, scheme.error.copy(alpha = 0.28f)),
                            size = 56.dp,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.action_delete),
                                modifier = Modifier.size(24.dp),
                            )
                        }

                        Box {
                            SpringCircleButton(
                                onClick = { sendEntries(picked) },
                                containerColor = scheme.primary,
                                contentColor = scheme.onPrimary,
                                size = 56.dp,
                            ) {
                                if (zipping) {
                                    LoadingIndicator(Modifier.size(26.dp), color = scheme.onPrimary)
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = stringResource(R.string.tab_send),
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                            if (!zipping && picked.isNotEmpty()) {
                                Badge(
                                    containerColor = scheme.tertiary,
                                    contentColor = scheme.onTertiary,
                                    modifier = Modifier.align(Alignment.TopEnd),
                                ) {
                                    Text(picked.size.toString())
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HorizontalFloatingToolbar(
                        expanded = false,
                        colors = FloatingToolbarColors(
                            toolbarContainerColor = Color.Transparent,
                            toolbarContentColor = scheme.onSurface,
                            fabContainerColor = scheme.primaryContainer,
                            fabContentColor = scheme.onPrimaryContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f, fill = searchOpen)
                            .height(54.dp)
                            .clip(CircleShape)
                            .frostedBar(
                                hazeState = hazeState,
                                color = scheme.surfaceContainerHigh,
                                strength = 1f,
                                tintAlpha = 0.56f,
                                blurRadius = 20.dp,
                            )
                            .border(1.2.dp, scheme.outlineVariant.copy(alpha = 0.78f), CircleShape),
                    ) {
                        AnimatedContent(
                            targetState = searchOpen,
                            transitionSpec = {
                                (scaleIn(spring(dampingRatio = 0.56f, stiffness = 400f), initialScale = 0.88f) + fadeIn(motion.fastEffectsSpec())) togetherWith
                                    (scaleOut(motion.fastSpatialSpec(), targetScale = 0.88f) + fadeOut(motion.fastEffectsSpec()))
                            },
                            label = "toolbarSearchMorph",
                        ) { isSearch ->
                            if (isSearch) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = null,
                                        tint = scheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                        if (query.isEmpty()) {
                                            Text(
                                                text = fmTr("Dosya ara…", "Search files…"),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = scheme.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                        BasicTextField(
                                            value = query,
                                            onValueChange = { query = it },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                                            cursorBrush = SolidColor(scheme.primary),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .focusRequester(searchFocus),
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ToolbarPillButton(
                                        active = filter != FileFilter.All,
                                        label = fmTr("Filtrele", "Filter"),
                                        icon = { tint -> FilterGlyph(18.dp, tint) },
                                        onClick = { showFilterSheet = true },
                                    )
                                    ToolbarPillButton(
                                        active = sortField != SortField.Name || !sortAsc,
                                        label = fmTr("Sırala", "Sort"),
                                        icon = { tint -> SortGlyph(18.dp, tint) },
                                        onClick = { showSortSheet = true },
                                    )
                                    ToolbarPillButton(
                                        active = false,
                                        label = fmTr("Diğer", "Other"),
                                        icon = { tint -> ExternalAppsGlyph(18.dp, tint) },
                                        onClick = { showExternalSheet = true },
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.width(10.dp))

                    val searchBg by animateColorAsState(
                        targetValue = if (searchOpen) scheme.errorContainer else scheme.primaryContainer,
                        animationSpec = motion.fastEffectsSpec(),
                        label = "searchFabBg",
                    )
                    val searchFg by animateColorAsState(
                        targetValue = if (searchOpen) scheme.onErrorContainer else scheme.onPrimaryContainer,
                        animationSpec = motion.fastEffectsSpec(),
                        label = "searchFabFg",
                    )
                    val searchCorner by animateDpAsState(
                        targetValue = if (searchOpen) 18.dp else 30.dp,
                        animationSpec = spring(dampingRatio = 0.5f, stiffness = 400f),
                        label = "searchFabCorner",
                    )
                    FloatingActionButton(
                        onClick = { searchOpen = !searchOpen },
                        shape = RoundedCornerShape(searchCorner.coerceAtLeast(0.dp)),
                        containerColor = searchBg,
                        contentColor = searchFg,
                        modifier = Modifier.size(60.dp),
                    ) {
                        AnimatedContent(
                            targetState = searchOpen,
                            transitionSpec = {
                                (scaleIn(spring(dampingRatio = 0.5f, stiffness = 420f), initialScale = 0.55f) + fadeIn(motion.fastEffectsSpec())) togetherWith
                                    (scaleOut(motion.fastSpatialSpec(), targetScale = 0.55f) + fadeOut(motion.fastEffectsSpec()))
                            },
                            label = "searchIconMorph",
                        ) { open ->
                            Icon(
                                imageVector = if (open) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = fmTr("Ara", "Search"),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        FilterSheet(
            current = filter,
            onSelect = { filter = it; showFilterSheet = false },
            onDismiss = { showFilterSheet = false },
        )
    }

    if (showSortSheet) {
        SortSheet(
            field = sortField,
            ascending = sortAsc,
            onApply = { f, asc ->
                sortField = f
                sortAsc = asc
                prefs.edit()
                    .putInt("sort_field", f.ordinal)
                    .putBoolean("sort_asc", asc)
                    .apply()
                showSortSheet = false
            },
            onDismiss = { showSortSheet = false },
        )
    }

    if (showExternalSheet) {
        ExternalAppsSheet(
            onLaunch = { intent ->
                showExternalSheet = false
                onLaunchExternal(intent)
            },
            onDismiss = { showExternalSheet = false },
        )
    }

    actionEntry?.let { e ->
        FileActionSheet(
            e = e,
            onOpen = {
                actionEntry = null
                when {
                    ApkBundleInstaller.isPackage(e.name) -> {
                        scope.launch {
                            ApkBundleInstaller.installFile(ctx, e.file)?.let { err ->
                                Toast.makeText(ctx, err, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                    isPhoneTextFile(e.name) -> {
                        PhoneTextViewerBus.open(PhoneTextSource(name = e.name, file = e.file))
                    }
                    else -> {
                        FileActions.open(ctx, e.file)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
                    }
                }
            },
            onExtractZip = {
                actionEntry = null
                extractZipEntry(e)
            },
            onShare = {
                actionEntry = null
                FileActions.share(ctx, e.file)?.let { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() }
            },
            onSend = {
                actionEntry = null
                sendEntries(listOf(e))
            },
            onRename = {
                actionEntry = null
                renaming = e
            },
            onDelete = {
                actionEntry = null
                deleting = listOf(e)
            },
            onDismiss = { actionEntry = null },
        )
    }

    deleting?.let { items ->
        DeleteConfirmSheet(
            items = items,
            onConfirm = {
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
            },
            onDismiss = { deleting = null },
        )
    }

    renaming?.let { e ->
        RenameSheet(
            entry = e,
            onSave = { newName ->
                if (!FileBrowser.rename(e.file, newName)) {
                    Toast.makeText(ctx, ctx.getString(R.string.error_rename_failed), Toast.LENGTH_SHORT).show()
                }
                renaming = null
                tick++
            },
            onDismiss = { renaming = null },
        )
    }
}
