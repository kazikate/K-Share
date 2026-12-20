@file:OptIn(
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class,
)

package com.kshare.phone

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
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
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kshare.core.DeleteResult
import com.kshare.core.FileActions
import com.kshare.core.FileBrowser
import com.kshare.core.FileEntry
import com.kshare.core.FileStore
import com.kshare.core.Thumbs
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class FileFilter { All, Images, Videos, Audio, Documents, Apks }
private enum class SortField { Name, Date, Size }
private enum class SheetSegPos { Single, Top, Middle, Bottom }

private data class FilterSortKey(
    val query: String,
    val filter: FileFilter,
    val sortField: SortField,
    val sortAsc: Boolean,
)

private data class ExternalPickerApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: Bitmap?,
    val intent: Intent,
)

private fun tr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

private val ImageExts = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "svg")
private val VideoExts = setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v")
private val AudioExts = setOf("mp3", "m4a", "wav", "flac", "ogg", "opus", "aac")
private val DocExts = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "zip", "rar", "7z")
private val ApkExts = setOf("apk", "apks", "xapk", "apkm")

private fun FileFilter.matches(e: FileEntry): Boolean {
    if (this == FileFilter.All || e.isDir) return true
    val ext = e.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when (this) {
        FileFilter.All -> true
        FileFilter.Images -> ext in ImageExts
        FileFilter.Videos -> ext in VideoExts
        FileFilter.Audio -> ext in AudioExts
        FileFilter.Documents -> ext in DocExts
        FileFilter.Apks -> ext in ApkExts
    }
}

private fun FileFilter.label(): String = when (this) {
    FileFilter.All -> tr("Tümü", "All")
    FileFilter.Images -> tr("Görseller", "Images")
    FileFilter.Videos -> tr("Videolar", "Videos")
    FileFilter.Audio -> tr("Ses", "Audio")
    FileFilter.Documents -> tr("Belgeler & Arşiv", "Docs & Archives")
    FileFilter.Apks -> tr("Uygulamalar (APK)", "Apps (APK)")
}

private fun SortField.label(): String = when (this) {
    SortField.Name -> tr("Ada göre", "Name")
    SortField.Date -> tr("Tarihe göre", "Date")
    SortField.Size -> tr("Boyuta göre", "Size")
}

private suspend fun filterAndSortEntries(
    source: List<FileEntry>,
    query: String,
    filter: FileFilter,
    sortField: SortField,
    sortAsc: Boolean,
): List<FileEntry> = withContext(Dispatchers.IO) {
    val q = query.trim().lowercase(Locale.getDefault())
    val filtered = if (filter == FileFilter.All && q.isEmpty()) {
        source
    } else {
        source.filter { e ->
            filter.matches(e) && (q.isEmpty() || e.name.lowercase(Locale.getDefault()).contains(q))
        }
    }
    when (sortField) {
        SortField.Name -> {
            val keyed = filtered.map { it to it.name.lowercase(Locale.getDefault()) }
            val cmp = compareByDescending<Pair<FileEntry, String>> { it.first.isDir }
                .then(if (sortAsc) compareBy { it.second } else compareByDescending { it.second })
            keyed.sortedWith(cmp).map { it.first }
        }
        SortField.Date -> {
            val keyed = filtered.map { it to it.file.lastModified() }
            val cmp = compareByDescending<Pair<FileEntry, Long>> { it.first.isDir }
                .then(if (sortAsc) compareBy { it.second } else compareByDescending { it.second })
            keyed.sortedWith(cmp).map { it.first }
        }
        SortField.Size -> {
            val cmp = compareByDescending<FileEntry> { it.isDir }
                .then(if (sortAsc) compareBy { it.size } else compareByDescending { it.size })
            filtered.sortedWith(cmp)
        }
    }
}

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
    val barColor = if (scheme.background.luminance() < 0.5f) Color.Black else scheme.background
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
                    tr("Klasör boş veya sıkıştırılamadı.", "Folder is empty or could not be zipped."),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    fun extractZipEntry(entry: FileEntry) {
        if (busy) return
        extractingName = entry.name
        scope.launch {
            val outDir = withContext(Dispatchers.IO) { extractZipHere(entry.file) }
            extractingName = null
            if (outDir != null) {
                if (Build.VERSION.SDK_INT >= 30) {
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                }
                tick++
                Toast.makeText(
                    ctx,
                    tr("\"${outDir.name}\" klasörüne çıkarıldı.", "Extracted to \"${outDir.name}\"."),
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                if (Build.VERSION.SDK_INT >= 30) {
                    view.performHapticFeedback(HapticFeedbackConstants.REJECT)
                }
                Toast.makeText(
                    ctx,
                    tr("ZIP dosyası çıkarılamadı.", "Failed to extract ZIP archive."),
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

                // Sabit M3 Expressive hızlı klasör kartları
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp),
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

                // Aktif filtre / sıralama rozetleri
                AnimatedVisibility(
                    visible = filter != FileFilter.All || sortField != SortField.Name || !sortAsc,
                    enter = expandVertically(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
                    exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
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

                // ZIP çıkarma durum çubuğu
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
                            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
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
                                text = tr(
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
                        top = pad.calculateTopPadding() + 8.dp,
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
                                            tr("Eşleşen dosya yok", "No matching files")
                                        } else {
                                            tr("Bu klasör boş", "This folder is empty")
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onSurface,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = if (isFiltering) {
                                            tr(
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

                // M3 Expressive Frosted Glass HorizontalFloatingToolbar + Sağda Arama/Kapatma FAB'ı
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
                                                text = tr("Dosya ara…", "Search files…"),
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
                                        label = tr("Filtrele", "Filter"),
                                        icon = { tint -> FilterGlyph(18.dp, tint) },
                                        onClick = { showFilterSheet = true },
                                    )
                                    ToolbarPillButton(
                                        active = sortField != SortField.Name || !sortAsc,
                                        label = tr("Sırala", "Sort"),
                                        icon = { tint -> SortGlyph(18.dp, tint) },
                                        onClick = { showSortSheet = true },
                                    )
                                    ToolbarPillButton(
                                        active = false,
                                        label = tr("Diğer", "Other"),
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
                                contentDescription = tr("Ara", "Search"),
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

private fun extractZipHere(zipFile: File): File? {
    if (!zipFile.exists() || !zipFile.isFile) return null
    val parent = zipFile.parentFile ?: return null
    val baseName = zipFile.nameWithoutExtension.ifBlank { "extracted" }
    var targetDir = File(parent, baseName)
    var suffix = 1
    while (targetDir.exists()) {
        targetDir = File(parent, "${baseName}_$suffix")
        suffix++
    }
    if (!targetDir.mkdirs()) return null
    val canonicalRoot = targetDir.canonicalPath + File.separator
    val buffer = ByteArray(65_536)

    return try {
        var extractedAny = false
        ZipInputStream(BufferedInputStream(FileInputStream(zipFile), 65_536)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val outFile = File(targetDir, entry.name)
                if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                    zis.closeEntry()
                    continue
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        while (true) {
                            val n = zis.read(buffer)
                            if (n <= 0) break
                            fos.write(buffer, 0, n)
                        }
                    }
                    extractedAny = true
                }
                zis.closeEntry()
            }
        }
        if (extractedAny) {
            targetDir
        } else {
            targetDir.deleteRecursively()
            null
        }
    } catch (_: Exception) {
        targetDir.deleteRecursively()
        null
    }
}

private fun zipFolderToCache(ctx: Context, folder: File): Uri? {
    if (!folder.exists() || !folder.isDirectory) return null
    val files = folder.walkTopDown().filter { it.isFile }.toList()
    if (files.isEmpty()) return null
    return runCatching {
        val outDir = File(ctx.cacheDir, "shared_zips").apply { mkdirs() }
        val safeName = folder.name.replace(Regex("[^a-zA-Z0-9._-]+"), "_").trim('_').ifEmpty { "folder" }
        val outFile = File(outDir, "$safeName.zip")
        val buffer = ByteArray(65_536)
        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            val basePath = folder.absolutePath.trimEnd(File.separatorChar) + File.separatorChar
            for (f in files) {
                val rel = f.absolutePath.removePrefix(basePath).replace(File.separatorChar, '/')
                zos.putNextEntry(ZipEntry("${folder.name}/$rel"))
                FileInputStream(f).use { ins ->
                    while (true) {
                        val n = ins.read(buffer)
                        if (n <= 0) break
                        zos.write(buffer, 0, n)
                    }
                }
                zos.closeEntry()
            }
        }
        Uri.fromFile(outFile)
    }.getOrNull()
}

@Composable
private fun ExpressiveFolderChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 460f),
        label = "chipScale",
    )
    val corner by animateDpAsState(
        targetValue = when {
            pressed -> 10.dp
            selected -> 12.dp
            else -> 20.dp
        },
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
        label = "chipCorner",
    )
    val bg by animateColorAsState(
        targetValue = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
        animationSpec = motion.fastEffectsSpec(),
        label = "chipBg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        animationSpec = motion.fastEffectsSpec(),
        label = "chipFg",
    )
    val borderCol by animateColorAsState(
        targetValue = if (selected) Color.Transparent else scheme.outlineVariant.copy(alpha = 0.65f),
        animationSpec = motion.fastEffectsSpec(),
        label = "chipBorder",
    )

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = bg,
        contentColor = fg,
        border = BorderStroke(1.dp, borderCol),
        modifier = Modifier
            .height(36.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ExternalAppsSheet(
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
                text = tr("Başka uygulamadan seç", "Pick from another app"),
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
                                title = tr("Sistem Dosya Seçicisi", "System File Picker"),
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

private fun queryExternalPickerApps(ctx: Context): List<ExternalPickerApp> {
    val pm = ctx.packageManager
    val probes = listOf(
        Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "*/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        },
        Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        },
        Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "audio/*"
            addCategory(Intent.CATEGORY_OPENABLE)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        },
    )

    val seen = HashSet<String>()
    val result = ArrayList<ExternalPickerApp>()

    for (probe in probes) {
        val matches = pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
        for (ri in matches) {
            val ai = ri.activityInfo ?: continue
            if (ai.packageName == ctx.packageName) continue
            if (!seen.add(ai.packageName)) continue

            val label = ri.loadLabel(pm)?.toString()?.ifBlank { ai.packageName } ?: ai.packageName
            val bmp = runCatching { pickerDrawableToBitmap(ri.loadIcon(pm), 96) }.getOrNull()
            val targeted = Intent(probe).apply {
                component = ComponentName(ai.packageName, ai.name)
            }
            result += ExternalPickerApp(
                packageName = ai.packageName,
                activityName = ai.name,
                label = label,
                icon = bmp,
                intent = targeted,
            )
        }
    }
    return result.sortedBy { it.label.lowercase(Locale.getDefault()) }
}

private fun pickerDrawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
    }
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    drawable.setBounds(0, 0, sizePx, sizePx)
    drawable.draw(canvas)
    return bmp
}

@Composable
private fun SpringCircleButton(
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    border: BorderStroke? = null,
    size: Dp = 56.dp,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.85f else 1f,
        animationSpec = spring(dampingRatio = 0.40f, stiffness = 420f),
        label = "circleBtnScale",
    )
    val corner by animateDpAsState(
        targetValue = if (pressed) 16.dp else size / 2,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 420f),
        label = "circleBtnCorner",
    )
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = containerColor,
        contentColor = contentColor,
        border = border,
        shadowElevation = 8.dp,
        modifier = Modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun ToolbarPillButton(
    active: Boolean,
    label: String,
    icon: @Composable (Color) -> Unit,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 440f),
        label = "pillScale",
    )
    val corner by animateDpAsState(
        targetValue = if (pressed) 14.dp else 26.dp,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = 440f),
        label = "pillCorner",
    )
    val bg by animateColorAsState(
        targetValue = if (active) scheme.secondaryContainer else Color.Transparent,
        animationSpec = motion.fastEffectsSpec(),
        label = "pillBg",
    )
    val fg by animateColorAsState(
        targetValue = if (active) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        animationSpec = motion.fastEffectsSpec(),
        label = "pillFg",
    )
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = bg,
        contentColor = fg,
        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            icon(fg)
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun EntryRow(
    e: FileEntry,
    shape: Shape,
    isFirst: Boolean,
    selected: Boolean,
    prevSelected: Boolean,
    nextSelected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val morphSpring = spring<Dp>(dampingRatio = 0.72f, stiffness = 440f)
    val topGap by animateDpAsState(
        targetValue = when {
            isFirst -> 0.dp
            selected && prevSelected -> 2.dp
            else -> 8.dp
        },
        animationSpec = morphSpring,
        label = "rowGap",
    )
    val topR by animateDpAsState(
        targetValue = if (selected && prevSelected) 6.dp else 22.dp,
        animationSpec = morphSpring,
        label = "rowTopR",
    )
    val bottomR by animateDpAsState(
        targetValue = if (selected && nextSelected) 6.dp else 22.dp,
        animationSpec = morphSpring,
        label = "rowBotR",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 460f),
        label = "rowPressScale",
    )
    val rowBg by animateColorAsState(
        targetValue = if (selected) scheme.secondaryContainer else scheme.surfaceContainer,
        animationSpec = motion.fastEffectsSpec(),
        label = "rowBg",
    )
    val rowShape = RoundedCornerShape(
        topStart = topR.coerceAtLeast(0.dp),
        topEnd = topR.coerceAtLeast(0.dp),
        bottomStart = bottomR.coerceAtLeast(0.dp),
        bottomEnd = bottomR.coerceAtLeast(0.dp),
    )

    Surface(
        shape = rowShape,
        color = rowBg,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = topGap.coerceAtLeast(0.dp))
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .clip(rowShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Row(
            Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FileAvatar(e, shape, selected)
            Column(Modifier.weight(1f)) {
                Text(
                    text = e.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (e.isDir) stringResource(R.string.file_folder) else FileStore.sizeText(e.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (!selecting) {
                IconButton(onClick = onMenu) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.cd_menu))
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
    val motion = MaterialTheme.motionScheme
    val uri = remember(e.file.path) { Uri.fromFile(e.file) }
    val thumb by produceState<Bitmap?>(
        initialValue = if (e.isDir) null else Thumbs.cached(uri, 128),
        e.file.path,
    ) {
        if (!e.isDir && value == null) {
            delay(100)
            value = Thumbs.loadAsync(ctx, uri, e.name, 128)
        }
    }
    val container by animateColorAsState(
        targetValue = when {
            selected -> scheme.primary
            e.isDir -> scheme.tertiaryContainer
            else -> scheme.primaryContainer
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "avatarBg",
    )
    val onContainer = if (e.isDir) scheme.onTertiaryContainer else scheme.onPrimaryContainer
    val checkScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 420f),
        label = "checkPop",
    )

    Box(
        Modifier
            .size(48.dp)
            .clip(shape)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = thumb
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = scheme.onPrimary,
                modifier = Modifier.graphicsLayer { scaleX = checkScale; scaleY = checkScale },
            )
        } else if (bmp != null) {
            Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else if (e.isDir) {
            FolderGlyph(26.dp, onContainer)
        } else {
            Text(
                e.name.substringAfterLast('.', "?").take(4).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = onContainer,
            )
        }
    }
}

// ---------- M3 Expressive Bottom Sheet Bileşenleri ----------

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
private fun FileActionSheet(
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
                            title = tr("Buraya çıkar (ZIP)", "Extract here (ZIP)"),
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
                        title = tr("ZIP olarak K-Share ile gönder", "Send folder as ZIP"),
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
private fun FilterSheet(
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
                text = tr("Dosya türüne göre filtrele", "Filter by file type"),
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
private fun SortSheet(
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
                text = tr("Sıralama", "Sort by"),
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
                    label = { Text(tr("Artan (A→Z / Küçük)", "Ascending")) },
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = !selAsc,
                    onClick = { selAsc = false },
                    label = { Text(tr("Azalan (Z→A / Yeni)", "Descending")) },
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
                Text(tr("Uygula", "Apply"), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun RenameSheet(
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
private fun DeleteConfirmSheet(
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

// ---------- Özel M3 Vektör İkonları ----------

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
private fun FilterGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val h = size.height
        val sw = w * 0.11f
        drawLine(color, Offset(w * 0.14f, h * 0.28f), Offset(w * 0.86f, h * 0.28f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.26f, h * 0.52f), Offset(w * 0.74f, h * 0.52f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.40f, h * 0.76f), Offset(w * 0.60f, h * 0.76f), sw, StrokeCap.Round)
    }
}

@Composable
private fun SortGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val h = size.height
        val sw = w * 0.105f
        val st = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.78f), Offset(w * 0.32f, h * 0.22f), sw, StrokeCap.Round)
        drawPath(
            Path().apply {
                moveTo(w * 0.16f, h * 0.38f)
                lineTo(w * 0.32f, h * 0.22f)
                lineTo(w * 0.48f, h * 0.38f)
            },
            color,
            style = st,
        )
        drawLine(color, Offset(w * 0.68f, h * 0.22f), Offset(w * 0.68f, h * 0.78f), sw, StrokeCap.Round)
        drawPath(
            Path().apply {
                moveTo(w * 0.52f, h * 0.62f)
                lineTo(w * 0.68f, h * 0.78f)
                lineTo(w * 0.84f, h * 0.62f)
            },
            color,
            style = st,
        )
    }
}

@Composable
private fun ExternalAppsGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val h = size.height
        val cell = w * 0.34f
        val r = CornerRadius(w * 0.08f, w * 0.08f)
        drawRoundRect(color, Offset(w * 0.12f, h * 0.12f), Size(cell, cell), r)
        drawRoundRect(color, Offset(w * 0.54f, h * 0.12f), Size(cell, cell), r)
        drawRoundRect(color, Offset(w * 0.12f, h * 0.54f), Size(cell, cell), r)
        drawRoundRect(color, Offset(w * 0.54f, h * 0.54f), Size(cell, cell), r)
    }
}
