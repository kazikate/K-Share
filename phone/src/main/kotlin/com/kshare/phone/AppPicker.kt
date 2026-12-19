@file:OptIn(
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalMaterial3Api::class,
)

package com.kshare.phone

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import kotlin.math.pow
import kotlin.math.min
import kotlin.math.abs
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kshare.core.FileStore
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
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
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (selected.isNotEmpty()) {
                                stringResource(R.string.files_selected_count, selected.size)
                            } else {
                                appTr("Uygulama Paylaş", "Share Apps")
                            },
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        if (selected.isEmpty() && apps != null) {
                            Text(
                                text = appTr("${apps!!.size} uygulama", "${apps!!.size} apps"),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        enabled = !exporting,
                        onClick = { if (selected.isNotEmpty()) selected = emptySet() else onBack() },
                    ) {
                        Icon(
                            imageVector = if (selected.isNotEmpty()) Icons.Filled.Close else Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                        )
                    }
                },
            )
        },
    ) { pad ->
        Box(
            modifier = Modifier
                .padding(top = pad.calculateTopPadding())
                .fillMaxSize(),
        ) {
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
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        end = 14.dp,
                        top = 8.dp,
                        bottom = pad.calculateBottomPadding() + 116.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(list, key = { it.packageName }) { app ->
                        AppGridTile(
                            app = app,
                            selected = app.packageName in selected,
                            onClick = { if (!exporting) toggle(app.packageName) },
                        )
                    }
                }
            }

            // Altta yüzen arama barı. Uygulama seçilince bar "boğumlanıp" ikiye ayrılır ve
            // yuvarlak Gönder butonu çıkar; seçim iptal edilince yine aynı şekilde birleşir.
            SearchSendBar(
                query = query,
                onQueryChange = { query = it },
                hasSelection = selected.isNotEmpty(),
                selectedCount = selected.size,
                exporting = exporting,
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

private val SplitBarHeight = 58.dp
private val SplitBarGap = 10.dp

private fun smoothstep(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Arama barı + Gönder baloncuğunun ortak silüeti.
 * [p] = 0: tek parça tam genişlikte hap. [p] = 1: kısalmış hap + [SplitBarGap] boşlukla ayrı daire.
 * Arada baloncuk hapın sağ ucundan büyüyüp çıkar, aralarında incelen bir boğum (neck) oluşur
 * ve p ≈ 0.85'te boğum kopar. Animasyon ters oynayınca aynı şekilde birleşir.
 */
private class SplitBarShape(
    private val p: Float,
    private val sepPx: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val r = h / 2f
        val pp = p.coerceIn(0f, 1.2f)
        val barW = (w - sepPx * pp).coerceAtLeast(h)

        val base = Path().apply {
            addRoundRect(RoundRect(0f, 0f, barW, h, CornerRadius(r, r)))
        }
        val rc = r * smoothstep(0f, 0.55f, pp.coerceIn(0f, 1f))
        if (rc < 0.5f) return Outline.Generic(base)

        val cx = w - r
        var result = Path.combine(
            PathOperation.Union,
            base,
            Path().apply { addOval(Rect(Offset(cx, r), rc)) },
        )

        // Boğum: hapın sağ ucunun merkezi ile baloncuğun merkezi arasında, ortası ince bir köprü.
        val xs = barW - r
        val len = cx - xs
        val waist = min(r, rc) * (1f - smoothstep(0.30f, 0.97f, pp))
        if (len > 1f && waist > 0.4f) {
            val steps = 20
            val neck = Path()
            fun halfThickness(s: Float): Float {
                val end = r + (rc - r) * s
                val k = abs(2f * s - 1f)
                return waist + (end - waist) * k * k
            }
            for (i in 0..steps) {
                val s = i / steps.toFloat()
                val x = xs + len * s
                val y = r - halfThickness(s)
                if (i == 0) neck.moveTo(x, y) else neck.lineTo(x, y)
            }
            for (i in steps downTo 0) {
                val s = i / steps.toFloat()
                neck.lineTo(xs + len * s, r + halfThickness(s))
            }
            neck.close()
            result = Path.combine(PathOperation.Union, result, neck)
        }
        return Outline.Generic(result)
    }
}

@Composable
private fun SearchSendBar(
    query: String,
    onQueryChange: (String) -> Unit,
    hasSelection: Boolean,
    selectedCount: Int,
    exporting: Boolean,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current

    val progress by animateFloatAsState(
        targetValue = if (hasSelection) 1f else 0f,
        animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
        label = "splitProgress",
    )
    val barColor = scheme.surfaceContainerHigh

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(SplitBarHeight),
    ) {
        val totalPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { SplitBarHeight.toPx() }
        val sepPx = with(density) { (SplitBarHeight + SplitBarGap).toPx() }
        val p = progress
        val clamped = p.coerceIn(0f, 1f)
        val shape = SplitBarShape(p, sepPx)
        val barWidthPx = (totalPx - sepPx * p).coerceAtLeast(heightPx)
        val barWidth = with(density) { barWidthPx.toDp() }
        val bubbleColor = lerp(barColor, scheme.primary, smoothstep(0.35f, 0.9f, clamped))
        // Boğum, hap renginden baloncuk rengine doğru geçiş yapan bir gradyanla boyanır
        val capCenterX = barWidthPx - heightPx / 2f
        val bubbleCenterX = totalPx - heightPx / 2f
        val silhouetteBrush = Brush.horizontalGradient(
            colors = listOf(barColor, bubbleColor),
            startX = capCenterX,
            endX = maxOf(bubbleCenterX, capCenterX + 1f),
        )

        // Silüet: gölge + dolgu + ince çerçeve (hap, boğum ve daire tek parça)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(8.dp, shape, clip = false)
                .background(silhouetteBrush, shape)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.7f), shape),
        )

        // Arama alanı (silüetin hap kısmı kadar genişlik)
        Row(
            modifier = Modifier
                .width(barWidth)
                .fillMaxHeight()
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
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Gönder baloncuğu: hapın sağ ucundan büyür, rengi hap renginden primary'ye döner
        val grow = smoothstep(0f, 0.55f, clamped)
        val iconAlpha = smoothstep(0.65f, 1f, clamped)
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(SplitBarHeight)
                .graphicsLayer { scaleX = grow; scaleY = grow }
                .clip(CircleShape)
                .background(bubbleColor)
                .clickable(enabled = hasSelection && !exporting && grow > 0.8f, onClick = onSend),
            contentAlignment = Alignment.Center,
        ) {
            if (exporting) {
                LoadingIndicator(Modifier.size(28.dp), color = scheme.onPrimary)
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.tab_send),
                    tint = scheme.onPrimary,
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer { alpha = iconAlpha },
                )
            }
        }
        if (!exporting && selectedCount > 0 && clamped > 0.85f) {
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
