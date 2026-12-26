@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import dev.chrisbanes.haze.HazeState
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class SegmentPos { Single, Top, Middle, Bottom }

internal fun setTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

internal object KShareCacheManager {
    private val tempFolderNames = setOf("shared_apps", "shared_zips", "shared_text", "updates")

    suspend fun totalSizeBytes(ctx: Context): Long = withContext(Dispatchers.IO) {
        dirSize(ctx.cacheDir)
    }

    suspend fun clearAll(ctx: Context): Long = withContext(Dispatchers.IO) {
        val before = dirSize(ctx.cacheDir)
        ctx.cacheDir.listFiles()?.forEach { f ->
            runCatching { f.deleteRecursively() }
        }
        val after = dirSize(ctx.cacheDir)
        (before - after).coerceAtLeast(0L)
    }

    suspend fun pruneOldTempFiles(ctx: Context, maxAgeMs: Long = 24L * 60L * 60L * 1000L) =
        withContext(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - maxAgeMs
            ctx.cacheDir.listFiles()?.forEach { child ->
                if (child.isDirectory &&
                    (child.name in tempFolderNames || child.name.startsWith("kshare_inst_"))
                ) {
                    pruneDir(child, cutoff)
                }
            }
        }

    private fun pruneDir(dir: File, cutoffMs: Long) {
        dir.listFiles()?.forEach { f ->
            if (f.isDirectory) {
                pruneDir(f, cutoffMs)
                if (f.listFiles().isNullOrEmpty() && f.lastModified() < cutoffMs) {
                    runCatching { f.delete() }
                }
            } else if (f.lastModified() < cutoffMs) {
                runCatching { f.delete() }
            }
        }
    }

    private fun dirSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }
}

internal val settingsBadgePolygon: RoundedPolygon by lazy {
    RoundedPolygon.star(numVerticesPerRadius = 9, innerRadius = 0.86f, rounding = CornerRounding(0.5f))
}

internal class SettingsPolygonShape(private val polygon: RoundedPolygon) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        val r = size.minDimension / 2f
        val cx = size.width / 2f
        val cy = size.height / 2f
        Morph(polygon, polygon).asCubics(0f).forEachIndexed { i, c ->
            if (i == 0) path.moveTo(cx + c.anchor0X * r, cy + c.anchor0Y * r)
            path.cubicTo(
                cx + c.control0X * r, cy + c.control0Y * r,
                cx + c.control1X * r, cy + c.control1Y * r,
                cx + c.anchor1X * r, cy + c.anchor1Y * r,
            )
        }
        path.close()
        return Outline.Generic(path)
    }
}

internal fun checkLiveUpdatesAllowed(ctx: Context): Boolean {
    if (Build.VERSION.SDK_INT < 36) return true
    return runCatching {
        ctx.getSystemService(NotificationManager::class.java).canPostPromotedNotifications()
    }.getOrDefault(false)
}

internal fun openLiveUpdatesSettings(ctx: Context) {
    val specific = Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS").apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val opened = runCatching { ctx.startActivity(specific); true }.getOrDefault(false)
    if (!opened) {
        val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(fallback) }.onFailure { openAppDetails(ctx) }
    }
}

internal fun openUrl(ctx: Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        Toast.makeText(ctx, ctx.getString(R.string.error_open_link), Toast.LENGTH_SHORT).show()
    }
}

internal fun openAppDetails(ctx: Context) {
    try {
        ctx.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (_: Exception) {
        Toast.makeText(ctx, ctx.getString(R.string.error_open_settings), Toast.LENGTH_SHORT).show()
    }
}

@Composable
internal fun SettingsCollapsingTopBar(
    title: String,
    scrollBehavior: TopAppBarScrollBehavior,
    hazeState: HazeState,
    onBack: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val collapsedHeight = 64.dp
    val expandedHeight = 144.dp
    val maxOffsetPx = with(density) { (expandedHeight - collapsedHeight).toPx() }

    SideEffect {
        if (scrollBehavior.state.heightOffsetLimit != -maxOffsetPx) {
            scrollBehavior.state.heightOffsetLimit = -maxOffsetPx
        }
    }

    val fraction = scrollBehavior.state.collapsedFraction.coerceIn(0f, 1f)
    val glassStrength = maxOf(fraction, scrollBehavior.state.overlappedFraction).coerceIn(0f, 1f)
    val currentHeight = lerp(expandedHeight, collapsedHeight, fraction)
    val titleSize = lerp(34.sp, 22.sp, fraction)
    val titleStart = lerp(20.dp, 64.dp, fraction)
    val titleTop = lerp(expandedHeight - collapsedHeight, 0.dp, fraction)
    val barColor = scheme.background

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .frostedBar(
                hazeState = hazeState,
                color = barColor,
                strength = glassStrength,
                tintAlpha = 0.58f,
                blurRadius = 26.dp,
                progressive = true,
            ),
    ) {
        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(currentHeight),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .height(collapsedHeight)
                    .padding(start = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                FilledTonalIconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = titleTop, start = titleStart, end = 16.dp)
                    .height(collapsedHeight),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = title,
                    fontSize = titleSize,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun AboutHeroCard(versionName: String, versionCode: Long) {
    val scheme = MaterialTheme.colorScheme
    val spinTransition = rememberInfiniteTransition(label = "aboutBadgeSpin")
    val spin by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 24_000, easing = LinearEasing)),
        label = "spin",
    )
    val badgeShape = remember { SettingsPolygonShape(settingsBadgePolygon) }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = spin }
                        .clip(badgeShape)
                        .background(scheme.primaryContainer),
                )
                LogoGlyph(48.dp, scheme.onPrimaryContainer)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = if (BuildConfig.IS_FOSS) "K-Share (FOSS)" else "K-Share",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = CircleShape,
                color = scheme.secondaryContainer,
            ) {
                Text(
                    text = stringResource(R.string.about_version, versionName, versionCode),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.about_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun ExpressiveThemePicker(
    labels: List<String>,
    selectedIndex: Int,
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
                label = "segStart",
            )
            val endR by animateDpAsState(
                targetValue = when {
                    selected -> 24.dp
                    index == labels.lastIndex -> 20.dp
                    else -> 8.dp
                },
                animationSpec = shapeSpring,
                label = "segEnd",
            )
            val container by animateColorAsState(
                targetValue = if (selected) scheme.primary else scheme.surfaceContainerHighest,
                animationSpec = tween(220),
                label = "segBg",
            )
            val content by animateColorAsState(
                targetValue = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                animationSpec = tween(220),
                label = "segFg",
            )
            val segShape = RoundedCornerShape(
                topStart = startR.coerceAtLeast(0.dp),
                bottomStart = startR.coerceAtLeast(0.dp),
                topEnd = endR.coerceAtLeast(0.dp),
                bottomEnd = endR.coerceAtLeast(0.dp),
            )

            Surface(
                shape = segShape,
                color = container,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(segShape)
                    .clickable { onSelect(index) },
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedVisibility(
                        visible = selected,
                        enter = fadeIn(tween(180)) + expandHorizontally(),
                        exit = fadeOut(tween(120)) + shrinkHorizontally(),
                    ) {
                        Row {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = content,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 6.dp),
    )
}

@Composable
internal fun SegmentCard(
    pos: SegmentPos,
    detached: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val morphSpring = spring<Dp>(dampingRatio = 0.72f, stiffness = 460f)

    val topTarget = when {
        detached -> 26.dp
        pos == SegmentPos.Single || pos == SegmentPos.Top -> 24.dp
        pressed && onClick != null -> 16.dp
        else -> 6.dp
    }
    val bottomTarget = when {
        detached -> 26.dp
        pos == SegmentPos.Single || pos == SegmentPos.Bottom -> 24.dp
        pressed && onClick != null -> 16.dp
        else -> 6.dp
    }
    val topR by animateDpAsState(topTarget, morphSpring, label = "segTopR")
    val bottomR by animateDpAsState(bottomTarget, morphSpring, label = "segBotR")
    val safeTop = topR.coerceAtLeast(0.dp)
    val safeBottom = bottomR.coerceAtLeast(0.dp)
    val shape = RoundedCornerShape(
        topStart = safeTop,
        topEnd = safeTop,
        bottomStart = safeBottom,
        bottomEnd = safeBottom,
    )
    val bg by animateColorAsState(
        targetValue = if (pressed && onClick != null) scheme.surfaceContainerHighest else scheme.surfaceContainer,
        animationSpec = tween(140),
        label = "segCardBg",
    )

    Surface(
        shape = shape,
        color = bg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        content()
    }
}

@Composable
internal fun IconBadge(
    container: Color,
    content: Color,
    icon: ImageVector? = null,
    customGlyph: (@Composable (Color) -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        if (customGlyph != null) {
            customGlyph(content)
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun SettingRow(
    pos: SegmentPos,
    iconContainer: Color,
    iconContent: Color,
    title: String,
    icon: ImageVector? = null,
    customGlyph: (@Composable (Color) -> Unit)? = null,
    summary: String? = null,
    detached: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    SegmentCard(pos = pos, detached = detached, onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBadge(
                container = iconContainer,
                content = iconContent,
                icon = icon,
                customGlyph = customGlyph,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                )
                if (summary != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            } else if (onClick != null) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
internal fun SwitchRow(
    pos: SegmentPos,
    iconContainer: Color,
    iconContent: Color,
    title: String,
    summary: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
    customGlyph: (@Composable (Color) -> Unit)? = null,
) {
    SettingRow(
        pos = pos,
        icon = icon,
        customGlyph = customGlyph,
        iconContainer = iconContainer,
        iconContent = iconContent,
        title = title,
        summary = summary,
        detached = checked,
        onClick = { onChange(!checked) },
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                thumbContent = {
                    Icon(
                        imageVector = if (checked) Icons.Filled.Check else Icons.Filled.Close,
                        contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize),
                    )
                },
            )
        },
    )
}

@Composable
internal fun InfoAlert(title: String, text: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(text) } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
    )
}

@Composable
internal fun StatsBarGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val h = size.height
        val barW = w * 0.21f
        val r = CornerRadius(barW / 2f, barW / 2f)
        drawRoundRect(color, Offset(w * 0.12f, h * 0.50f), Size(barW, h * 0.38f), r)
        drawRoundRect(color, Offset(w * 0.40f, h * 0.22f), Size(barW, h * 0.66f), r)
        drawRoundRect(color, Offset(w * 0.68f, h * 0.36f), Size(barW, h * 0.52f), r)
    }
}

@Composable
internal fun ContrastGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val s = size.minDimension
        val stroke = s * 0.105f
        val r = (s - stroke) / 2f - s * 0.04f
        val tl = Offset(size.width / 2f - r, size.height / 2f - r)
        val sz = Size(r * 2f, r * 2f)
        drawCircle(
            color = color,
            radius = r,
            center = Offset(size.width / 2f, size.height / 2f),
            style = Stroke(width = stroke),
        )
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = tl,
            size = sz,
        )
    }
}

@Composable
internal fun LightbulbGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.095f
        val st = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val r = w * 0.29f
        val cx = w * 0.5f
        val cy = h * 0.37f
        val bulb = Path().apply {
            arcTo(
                rect = Rect(
                    left = cx - r,
                    top = cy - r,
                    right = cx + r,
                    bottom = cy + r,
                ),
                startAngleDegrees = 135f,
                sweepAngleDegrees = 270f,
                forceMoveTo = false,
            )
            lineTo(w * 0.62f, h * 0.69f)
            lineTo(w * 0.38f, h * 0.69f)
            close()
        }
        drawPath(bulb, color, style = st)
        drawLine(color, Offset(w * 0.39f, h * 0.80f), Offset(w * 0.61f, h * 0.80f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.43f, h * 0.90f), Offset(w * 0.57f, h * 0.90f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
internal fun LogoGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val stroke = w * 0.14f
        val inset = stroke / 2f + w * 0.1f
        val d = w - inset * 2f
        val tl = Offset(inset, inset)
        val sz = Size(d, d)
        drawArc(color, 200f, 100f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
        drawArc(color, 20f, 100f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
        drawCircle(color, radius = w * 0.09f, center = Offset(w / 2f, size.height / 2f))
    }
}
