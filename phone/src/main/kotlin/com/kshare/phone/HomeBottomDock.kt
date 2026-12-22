@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.kshare.phone

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarColors
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kshare.core.Tab
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay

private data class DockMenuAction(
    val label: String,
    val icon: @Composable (Color) -> Unit,
    val onClick: () -> Unit,
)

@Composable
internal fun HomeBottomDock(
    tab: Tab,
    hazeState: HazeState,
    cancelVisible: Boolean,
    fabMenuOpen: Boolean,
    onTabChange: (Tab) -> Unit,
    onFabClick: () -> Unit,
    onMenuDismiss: () -> Unit,
    onPickWebShare: () -> Unit,
    onPickTextShare: () -> Unit,
    onPickApps: () -> Unit,
    onPickMusic: () -> Unit,
    onPickImages: () -> Unit,
    onPickFiles: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = MaterialTheme.motionScheme

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
    ) {
        val density = LocalDensity.current
        val layoutDirection = LocalLayoutDirection.current
        val textMeasurer = rememberTextMeasurer()
        val cancelText = stringResource(R.string.action_cancel)
        val cancelStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)

        val gap = 12.dp
        val sidePad = 16.dp
        val fabCollapsed = 66.dp
        val bottomPad = 14.dp

        var toolbarWidthPx by remember { mutableIntStateOf(0) }
        val toolbarW = if (toolbarWidthPx > 0) {
            with(density) { toolbarWidthPx.toDp() }
        } else {
            210.dp
        }

        val rawFabExpandedW = remember(cancelText, cancelStyle, density, layoutDirection, textMeasurer) {
            val textPx = textMeasurer.measure(
                text = cancelText,
                style = cancelStyle,
                maxLines = 1,
                softWrap = false,
            ).size.width
            with(density) { textPx.toDp() } + 78.dp
        }

        val maxFabW = (maxWidth - sidePad * 2 - toolbarW - gap).coerceAtLeast(fabCollapsed)
        val fabExpandedW = minOf(rawFabExpandedW, maxFabW)

        val collapsedGroupW = toolbarW + gap + fabCollapsed
        val expandedGroupW = toolbarW + gap + fabExpandedW

        val collapsedStart = ((maxWidth - collapsedGroupW) / 2f).coerceAtLeast(sidePad)
        val maxExpandedStart = (maxWidth - sidePad - expandedGroupW).coerceAtLeast(sidePad)
        val expandedStart = minOf(collapsedStart, maxExpandedStart)

        val fabExpanded = cancelVisible || fabMenuOpen
        val startPad by animateDpAsState(
            targetValue = if (fabExpanded) expandedStart else collapsedStart,
            animationSpec = motion.fastSpatialSpec(),
            label = "dockStartPad",
        )

        val menuEndMargin = (maxWidth - (expandedStart + expandedGroupW)).coerceAtLeast(sidePad)

        val menuItems = listOf(
            DockMenuAction(
                label = homeTr("Web / QR Paylaş", "Web / QR Share"),
                icon = { c -> QrCodeGlyph(20.dp, c) },
                onClick = { onMenuDismiss(); onPickWebShare() },
            ),
            DockMenuAction(
                label = homeTr("Metin / Pano", "Text / Clipboard"),
                icon = { c -> TextNoteGlyph(20.dp, c) },
                onClick = { onMenuDismiss(); onPickTextShare() },
            ),
            DockMenuAction(
                label = homeTr("Uygulamalar (APK)", "Apps (APK)"),
                icon = { c -> AppsGridGlyph(20.dp, c) },
                onClick = { onMenuDismiss(); onPickApps() },
            ),
            DockMenuAction(
                label = homeTr("Müzik", "Music"),
                icon = { c -> MusicNoteGlyph(20.dp, c) },
                onClick = { onMenuDismiss(); onPickMusic() },
            ),
            DockMenuAction(
                label = homeTr("Görseller", "Images"),
                icon = { c -> ImageGlyph(20.dp, c) },
                onClick = { onMenuDismiss(); onPickImages() },
            ),
            DockMenuAction(
                label = homeTr("Dosyalar", "Files"),
                icon = { c -> FolderMenuGlyph(20.dp, c) },
                onClick = { onMenuDismiss(); onPickFiles() },
            ),
        )

        if (!cancelVisible) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = menuEndMargin, bottom = bottomPad + fabCollapsed + 12.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                menuItems.forEachIndexed { idx, item ->
                    val reverseIdx = menuItems.lastIndex - idx
                    var itemVisible by remember { mutableStateOf(false) }

                    LaunchedEffect(fabMenuOpen) {
                        val delayMs = if (fabMenuOpen) reverseIdx * 28L else idx * 24L
                        if (delayMs > 0L) delay(delayMs)
                        itemVisible = fabMenuOpen
                    }

                    AnimatedVisibility(
                        visible = itemVisible,
                        enter = slideInVertically(
                            animationSpec = motion.fastSpatialSpec(),
                            initialOffsetY = { it / 2 },
                        ) + scaleIn(
                            animationSpec = motion.fastSpatialSpec(),
                            initialScale = 0.78f,
                            transformOrigin = TransformOrigin(1f, 0.85f),
                        ) + fadeIn(
                            animationSpec = motion.fastEffectsSpec(),
                        ),
                        exit = slideOutVertically(
                            animationSpec = motion.fastSpatialSpec(),
                            targetOffsetY = { it / 2 },
                        ) + scaleOut(
                            animationSpec = motion.fastSpatialSpec(),
                            targetScale = 0.78f,
                            transformOrigin = TransformOrigin(1f, 0.85f),
                        ) + fadeOut(
                            animationSpec = motion.fastEffectsSpec(),
                        ),
                    ) {
                        DockMenuPill(
                            label = item.label,
                            icon = item.icon,
                            onClick = item.onClick,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = startPad.coerceAtLeast(0.dp), bottom = bottomPad),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            HomeFloatingToolbar(
                tab = tab,
                hazeState = hazeState,
                onTabChange = onTabChange,
                modifier = Modifier.onSizeChanged { toolbarWidthPx = it.width },
            )
            ExtendedActionFab(
                expanded = fabExpanded,
                expandedWidth = fabExpandedW,
                onClick = onFabClick,
            )
        }
    }
}

@Composable
private fun DockMenuPill(
    label: String,
    icon: @Composable (Color) -> Unit,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 460f),
        label = "dockPillScale",
    )

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = CircleShape,
        color = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
        shadowElevation = 6.dp,
        modifier = Modifier
            .height(54.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            icon(LocalContentColor.current)
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
internal fun BottomFadeScrim(modifier: Modifier = Modifier, height: Dp = 120.dp) {
    val bg = MaterialTheme.colorScheme.background
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    SmoothVerticalScrim(
        color = bg,
        modifier = modifier,
        height = height + nav,
        topToBottom = false,
        maxAlpha = 0.95f,
    )
}

@Composable
private fun ExtendedActionFab(
    expanded: Boolean,
    expandedWidth: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "fabScale",
    )
    val corner by animateDpAsState(
        targetValue = if (expanded) 20.dp else 33.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "fabCorner",
    )
    val width by animateDpAsState(
        targetValue = if (expanded) expandedWidth else 66.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "fabWidth",
    )
    val labelAlpha by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (expanded) 180 else 140,
            delayMillis = if (expanded) 60 else 0,
        ),
        label = "fabLabelAlpha",
    )
    val bg by animateColorAsState(
        targetValue = if (expanded) scheme.errorContainer else scheme.primary,
        animationSpec = motion.fastEffectsSpec(),
        label = "fabBg",
    )
    val fg by animateColorAsState(
        targetValue = if (expanded) scheme.onErrorContainer else scheme.onPrimary,
        animationSpec = motion.fastEffectsSpec(),
        label = "fabFg",
    )
    val rot by animateFloatAsState(
        targetValue = if (expanded) 45f else 0f,
        animationSpec = motion.fastSpatialSpec(),
        label = "fabRot",
    )

    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = bg,
        contentColor = fg,
        border = BorderStroke(
            1.dp,
            if (expanded) scheme.error.copy(alpha = 0.28f) else scheme.primary.copy(alpha = 0.2f),
        ),
        shadowElevation = 8.dp,
        modifier = modifier
            .height(66.dp)
            .width(width.coerceAtLeast(66.dp))
            .graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Box(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .padding(start = 19.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(
                        if (expanded) R.string.action_cancel else R.string.action_pick_files,
                    ),
                    modifier = Modifier
                        .size(28.dp)
                        .graphicsLayer { rotationZ = rot },
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer { alpha = labelAlpha },
                )
            }
        }
    }
}

@Composable
private fun HomeFloatingToolbar(
    tab: Tab,
    hazeState: HazeState,
    onTabChange: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme

    val sendBg by animateColorAsState(
        targetValue = if (tab == Tab.Send) scheme.secondaryContainer else Color.Transparent,
        animationSpec = motion.fastEffectsSpec(),
        label = "sendTabBg",
    )
    val sendFg by animateColorAsState(
        targetValue = if (tab == Tab.Send) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        animationSpec = motion.fastEffectsSpec(),
        label = "sendTabFg",
    )
    val recvBg by animateColorAsState(
        targetValue = if (tab == Tab.Receive) scheme.secondaryContainer else Color.Transparent,
        animationSpec = motion.fastEffectsSpec(),
        label = "recvTabBg",
    )
    val recvFg by animateColorAsState(
        targetValue = if (tab == Tab.Receive) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        animationSpec = motion.fastEffectsSpec(),
        label = "recvTabFg",
    )

    HorizontalFloatingToolbar(
        expanded = false,
        colors = FloatingToolbarColors(
            toolbarContainerColor = Color.Transparent,
            toolbarContentColor = scheme.onSurface,
            fabContainerColor = scheme.primaryContainer,
            fabContentColor = scheme.onPrimaryContainer,
        ),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
        modifier = modifier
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
        Button(
            onClick = { onTabChange(Tab.Send) },
            shape = CircleShape,
            elevation = null,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = sendBg,
                contentColor = sendFg,
            ),
            modifier = Modifier.height(44.dp),
        ) {
            SendDockGlyph(18.dp, LocalContentColor.current)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.tab_send), maxLines = 1, softWrap = false)
        }
        Spacer(Modifier.width(4.dp))
        Button(
            onClick = { onTabChange(Tab.Receive) },
            shape = CircleShape,
            elevation = null,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = recvBg,
                contentColor = recvFg,
            ),
            modifier = Modifier.height(44.dp),
        ) {
            ReceiveDockGlyph(18.dp, LocalContentColor.current)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.tab_receive), maxLines = 1, softWrap = false)
        }
    }
}
