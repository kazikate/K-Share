@file:OptIn(
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalMaterial3Api::class,
)

package com.kshare.phone

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kshare.core.FileStore
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class InstalledApp(
    val packageName: String,
    val label: String,
    val versionName: String,
    val sourceDir: String,
    val splitDirs: List<String>,
    val totalBytes: Long,
    val icon: Bitmap?,
)

private fun appTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

@Composable
fun AppPicker(
    onPickApks: (List<Uri>) -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val hazeState = remember { HazeState() }
    val barColor = if (scheme.background.luminance() < 0.5f) Color.Black else scheme.background

    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var exporting by remember { mutableStateOf(false) }

    BackHandler(enabled = !exporting) {
        if (selected.isNotEmpty()) selected = emptySet() else onBack()
    }

    val apps by produceState<List<InstalledApp>?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { loadInstalledApps(ctx) }
    }

    val filtered = remember(apps, query) {
        val list = apps ?: return@remember null
        val q = query.trim().lowercase(Locale.getDefault())
        if (q.isEmpty()) list else list.filter {
            it.label.lowercase(Locale.getDefault()).contains(q) ||
                it.packageName.lowercase(Locale.getDefault()).contains(q)
        }
    }

    fun toggle(pkg: String) {
        selected = if (pkg in selected) selected - pkg else selected + pkg
    }

    fun exportSelected() {
        val chosen = apps.orEmpty().filter { it.packageName in selected }
        if (chosen.isEmpty() || exporting) return
        exporting = true
        scope.launch {
            val uris = withContext(Dispatchers.IO) {
                chosen.mapNotNull { exportAppToCache(ctx, it) }
            }
            exporting = false
            if (uris.isNotEmpty()) {
                onPickApks(uris)
            } else {
                Toast.makeText(
                    ctx,
                    appTr("Uygulama APK olarak hazırlanamadı.", "Failed to prepare app APK."),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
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
                        Column(modifier = Modifier.padding(start = 6.dp)) {
                            AnimatedContent(
                                targetState = selected.size,
                                transitionSpec = {
                                    val countUp = targetState >= initialState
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
                                label = "appPickerTitle",
                            ) { selCount ->
                                Text(
                                    text = if (selCount > 0) {
                                        stringResource(R.string.files_selected_count, selCount)
                                    } else {
                                        appTr("Uygulama Paylaş", "Share Apps")
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            AnimatedVisibility(
                                visible = selected.isEmpty() && apps != null,
                                enter = expandVertically(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
                                exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
                            ) {
                                Text(
                                    text = appTr("${apps?.size ?: 0} uygulama", "${apps?.size ?: 0} apps"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        FilledTonalIconButton(
                            enabled = !exporting,
                            onClick = { if (selected.isNotEmpty()) selected = emptySet() else onBack() },
                            modifier = Modifier.padding(start = 8.dp),
                        ) {
                            AnimatedContent(
                                targetState = selected.isNotEmpty(),
                                transitionSpec = {
                                    (scaleIn(spring(dampingRatio = 0.6f, stiffness = 420f), initialScale = 0.65f) +
                                        fadeIn(motion.fastEffectsSpec())) togetherWith
                                        (scaleOut(motion.fastSpatialSpec(), targetScale = 0.65f) +
                                            fadeOut(motion.fastEffectsSpec()))
                                },
                                label = "appPickerNavIcon",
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
            }
        },
    ) { pad ->
        Box(modifier = Modifier.fillMaxSize()) {
            val list = filtered
            if (list == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LoadingIndicator(Modifier.size(48.dp))
                }
            } else if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = appTr("Eşleşen uygulama bulunamadı.", "No matching apps found."),
                        color = scheme.onSurfaceVariant,
                    )
                }
            } else {
                val gridState = rememberLazyGridState()
                val currentSelection by rememberUpdatedState(selected)
                val currentOrderedPkgs by rememberUpdatedState(list.map { it.packageName })
                val currentExporting by rememberUpdatedState(exporting)
                var autoScrollSpeed by remember { mutableFloatStateOf(0f) }

                LaunchedEffect(autoScrollSpeed) {
                    if (autoScrollSpeed == 0f) return@LaunchedEffect
                    while (true) {
                        gridState.scrollBy(autoScrollSpeed)
                        delay(16)
                    }
                }

                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(state = hazeState)
                        .pointerInput(Unit) {
                            var anchorIdx = -1
                            var lastIdx = -1
                            var dragAdding = true
                            var baseSel = emptySet<String>()

                            fun hitIndex(xPx: Float, yPx: Float): Int {
                                val info = gridState.layoutInfo
                                val visible = info.visibleItemsInfo
                                if (visible.isEmpty()) return -1
                                val x = xPx.toInt()
                                val y = yPx.toInt() - info.beforeContentPadding
                                val hit = visible.firstOrNull { item ->
                                    x in item.offset.x..(item.offset.x + item.size.width) &&
                                        y in item.offset.y..(item.offset.y + item.size.height)
                                } ?: visible.minByOrNull { item ->
                                    val cx = item.offset.x + item.size.width / 2
                                    val cy = item.offset.y + item.size.height / 2
                                    val dx = cx - x
                                    val dy = cy - y
                                    dx * dx + dy * dy
                                }
                                val pkg = hit?.key as? String ?: return -1
                                return currentOrderedPkgs.indexOf(pkg)
                            }

                            detectDragGesturesAfterLongPress(
                                onDragStart = { offset ->
                                    if (currentExporting) return@detectDragGesturesAfterLongPress
                                    val idx = hitIndex(offset.x, offset.y)
                                    if (idx < 0) return@detectDragGesturesAfterLongPress
                                    val pkg = currentOrderedPkgs[idx]
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    anchorIdx = idx
                                    lastIdx = idx
                                    baseSel = currentSelection
                                    dragAdding = pkg !in baseSel
                                    selected = if (dragAdding) baseSel + pkg else baseSel - pkg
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
                                    if (currentExporting || anchorIdx < 0) return@detectDragGesturesAfterLongPress
                                    change.consume()
                                    val y = change.position.y
                                    val h = size.height.toFloat()
                                    autoScrollSpeed = when {
                                        y < 180f -> -18f
                                        y > h - 220f -> 18f
                                        else -> 0f
                                    }
                                    val idx = hitIndex(change.position.x, y)
                                    if (idx >= 0 && idx != lastIdx) {
                                        lastIdx = idx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val lo = minOf(anchorIdx, idx)
                                        val hi = maxOf(anchorIdx, idx)
                                        val rangePkgs = currentOrderedPkgs.subList(lo, hi + 1)
                                        selected = if (dragAdding) baseSel + rangePkgs else baseSel - rangePkgs
                                    }
                                },
                            )
                        },
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        end = 14.dp,
                        top = pad.calculateTopPadding() + 8.dp,
                        bottom = pad.calculateBottomPadding() + 116.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(list, key = { it.packageName }) { app ->
                        AppGridTile(
                            app = app,
                            selected = app.packageName in selected,
                            onClick = {
                                if (!exporting) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    toggle(app.packageName)
                                }
                            },
                        )
                    }
                }
            }

            BottomFadeScrim(Modifier.align(Alignment.BottomCenter).imePadding())

            SearchSendBar(
                query = query,
                onQueryChange = { query = it },
                hasSelection = selected.isNotEmpty(),
                selectedCount = selected.size,
                exporting = exporting,
                hazeState = hazeState,
                onSend = { exportSelected() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
            )
        }
    }
}

private val BarHeight = 58.dp

@Composable
private fun SearchSendBar(
    query: String,
    onQueryChange: (String) -> Unit,
    hasSelection: Boolean,
    selectedCount: Int,
    exporting: Boolean,
    hazeState: HazeState,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val typing = query.isNotEmpty()
    val sendEnabled = hasSelection && !exporting

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(1.2.dp, scheme.outlineVariant.copy(alpha = 0.78f)),
            modifier = Modifier
                .weight(1f)
                .height(BarHeight)
                .clip(CircleShape)
                .frostedBar(
                    hazeState = hazeState,
                    color = scheme.surfaceContainerHigh,
                    strength = 1f,
                    tintAlpha = 0.56f,
                    blurRadius = 20.dp,
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp),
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
                            text = appTr("Uygulama ara…", "Search apps…"),
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val active = typing || sendEnabled
        val mutedContainer = lerp(scheme.surfaceContainerHigh, scheme.primary, 0.16f)

        val scale by animateFloatAsState(
            targetValue = if (pressed && active) 0.90f else 1f,
            animationSpec = spring(dampingRatio = 0.5f, stiffness = 440f),
            label = "sendScale",
        )
        val corner by animateDpAsState(
            targetValue = if (typing) 18.dp else BarHeight / 2,
            animationSpec = spring(dampingRatio = 0.62f, stiffness = 400f),
            label = "sendCorner",
        )
        val container by animateColorAsState(
            targetValue = when {
                typing -> scheme.errorContainer
                sendEnabled -> scheme.primary
                else -> mutedContainer
            },
            animationSpec = motion.fastEffectsSpec(),
            label = "sendContainer",
        )
        val content by animateColorAsState(
            targetValue = when {
                typing -> scheme.onErrorContainer
                sendEnabled -> scheme.onPrimary
                else -> scheme.onSurfaceVariant.copy(alpha = 0.55f)
            },
            animationSpec = motion.fastEffectsSpec(),
            label = "sendContent",
        )
        val borderCol by animateColorAsState(
            targetValue = if (active) Color.Transparent else scheme.outlineVariant.copy(alpha = 0.6f),
            animationSpec = motion.fastEffectsSpec(),
            label = "sendBorder",
        )
        val elevation by animateDpAsState(
            targetValue = if (active) 8.dp else 2.dp,
            animationSpec = motion.fastEffectsSpec(),
            label = "sendElevation",
        )

        Box {
            Surface(
                onClick = { if (typing) onQueryChange("") else onSend() },
                enabled = active,
                interactionSource = interaction,
                shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
                color = container,
                contentColor = content,
                border = BorderStroke(1.dp, borderCol),
                shadowElevation = elevation.coerceAtLeast(0.dp),
                modifier = Modifier
                    .size(BarHeight)
                    .graphicsLayer { scaleX = scale; scaleY = scale },
            ) {
                AnimatedContent(
                    targetState = if (typing) 1 else if (exporting) 2 else 0,
                    transitionSpec = {
                        (scaleIn(spring(dampingRatio = 0.56f, stiffness = 400f), initialScale = 0.6f) +
                            fadeIn(motion.fastEffectsSpec())) togetherWith
                            (scaleOut(motion.fastSpatialSpec(), targetScale = 0.6f) +
                                fadeOut(motion.fastEffectsSpec()))
                    },
                    contentAlignment = Alignment.Center,
                    label = "sendOrClear",
                ) { mode ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        when (mode) {
                            1 -> Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                            2 -> LoadingIndicator(Modifier.size(28.dp), color = scheme.onPrimary)
                            else -> Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.tab_send),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
            if (!typing && !exporting && selectedCount > 0) {
                Badge(
                    containerColor = scheme.tertiary,
                    contentColor = scheme.onTertiary,
                    modifier = Modifier.align(Alignment.TopEnd),
                ) {
                    Text(selectedCount.toString())
                }
            }
        }
    }
}

@Composable
private fun AppGridTile(
    app: InstalledApp,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.44f, stiffness = 440f),
        label = "appTileScale",
    )
    val bg by animateColorAsState(
        targetValue = if (selected) scheme.secondaryContainer else scheme.surfaceContainer,
        animationSpec = motion.fastEffectsSpec(),
        label = "appTileBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.35f),
        animationSpec = motion.fastEffectsSpec(),
        label = "appTileBorder",
    )

    val shape = RoundedCornerShape(22.dp)
    Surface(
        shape = shape,
        color = bg,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        Box(Modifier.padding(horizontal = 8.dp, vertical = 12.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                    val bmp = app.icon
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp)),
                        )
                    } else {
                        Box(
                            Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(scheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = app.label.take(2).uppercase(),
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onPrimaryContainer,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) scheme.onSecondaryContainer else scheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = FileStore.sizeText(app.totalBytes) + if (app.splitDirs.isNotEmpty()) " · APKS" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(scheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

private fun loadInstalledApps(ctx: Context): List<InstalledApp> {
    val pm = ctx.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
    val seen = HashSet<String>()
    val out = ArrayList<InstalledApp>(resolved.size)

    for (ri in resolved) {
        val ai = ri.activityInfo?.applicationInfo ?: continue
        if (!seen.add(ai.packageName)) continue
        if (ai.packageName == ctx.packageName) continue
        val src = ai.publicSourceDir ?: ai.sourceDir ?: continue
        val splits = ai.splitPublicSourceDirs?.toList()
            ?: ai.splitSourceDirs?.toList()
            ?: emptyList()
        val total = File(src).length() + splits.sumOf { File(it).length() }
        val ver = runCatching { pm.getPackageInfo(ai.packageName, 0).versionName ?: "" }.getOrDefault("")
        val label = ri.loadLabel(pm)?.toString()?.ifBlank { ai.packageName } ?: ai.packageName
        val bmp = runCatching { drawableToBitmap(ri.loadIcon(pm), 128) }.getOrNull()

        out += InstalledApp(
            packageName = ai.packageName,
            label = label,
            versionName = ver,
            sourceDir = src,
            splitDirs = splits,
            totalBytes = total,
            icon = bmp,
        )
    }
    return out.sortedBy { it.label.lowercase(Locale.getDefault()) }
}

private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
    }
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawable.setBounds(0, 0, sizePx, sizePx)
    drawable.draw(canvas)
    return bmp
}

private fun exportAppToCache(ctx: Context, app: InstalledApp): Uri? {
    return runCatching {
        val dir = File(ctx.cacheDir, "shared_apps").apply { mkdirs() }
        val safeName = app.label.replace(Regex("[^a-zA-Z0-9._-]+"), "_").trim('_').ifEmpty { app.packageName }
        val verPart = app.versionName.replace(Regex("[^a-zA-Z0-9._-]+"), "").take(16)
        val base = if (verPart.isNotEmpty()) "${safeName}_$verPart" else safeName

        if (app.splitDirs.isEmpty()) {
            val outFile = File(dir, "$base.apk")
            File(app.sourceDir).copyTo(outFile, overwrite = true)
            Uri.fromFile(outFile)
        } else {
            val outFile = File(dir, "$base.apks")
            ZipOutputStream(FileOutputStream(outFile)).use { zos ->
                val all = listOf(File(app.sourceDir)) + app.splitDirs.map { File(it) }
                val usedNames = HashSet<String>()
                for (f in all) {
                    if (!f.exists()) continue
                    var entryName = f.name
                    if (!usedNames.add(entryName)) entryName = "${usedNames.size}_$entryName"
                    zos.putNextEntry(ZipEntry(entryName))
                    FileInputStream(f).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            Uri.fromFile(outFile)
        }
    }.getOrNull()
}
