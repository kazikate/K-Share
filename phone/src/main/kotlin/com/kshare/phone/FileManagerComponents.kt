@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kshare.core.FileEntry
import com.kshare.core.FileStore
import com.kshare.core.Thumbs
import kotlinx.coroutines.delay

@Composable
internal fun ExpressiveFolderChip(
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
internal fun SpringCircleButton(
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
internal fun ToolbarPillButton(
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
internal fun EntryRow(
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

@Composable
internal fun FolderGlyph(glyphSize: Dp, color: Color) {
    Canvas(Modifier.size(glyphSize)) {
        val w = size.width
        val h = size.height
        val r = CornerRadius(w * 0.09f, w * 0.09f)
        drawRoundRect(color, Offset(w * 0.06f, h * 0.18f), Size(w * 0.42f, h * 0.30f), r)
        drawRoundRect(color, Offset(w * 0.06f, h * 0.30f), Size(w * 0.88f, h * 0.54f), r)
    }
}

@Composable
internal fun FilterGlyph(glyphSize: Dp, color: Color) {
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
internal fun SortGlyph(glyphSize: Dp, color: Color) {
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
internal fun ExternalAppsGlyph(glyphSize: Dp, color: Color) {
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
