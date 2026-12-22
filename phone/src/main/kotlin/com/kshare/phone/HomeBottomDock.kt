@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.kshare.phone

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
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
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.FloatingToolbarColors
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kshare.core.Tab
import dev.chrisbanes.haze.HazeState
import kotlin.math.abs
import kotlin.math.roundToInt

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

        // Sol kenar sabit: normal genişlikte kapalı grubu ortalar, dar DPI'da genişlemiş
        // İptal butonu ekran dışına taşmasın diye yalnızca gerektiği kadar sola kaydırır.
        val centeredStart = (maxWidth - collapsedGroupW) / 2f
        val fitExpandedStart = maxWidth - sidePad - expandedGroupW
        val startPad = minOf(centeredStart, fitExpandedStart).coerceAtLeast(sidePad)

        // Genişlemiş İptal butonunun sağ kenarına göre sabit bitiş boşluğu.
        val expandedRightMargin = (maxWidth - (startPad + expandedGroupW)).coerceAtLeast(0.dp)
        val fabExpanded = cancelVisible || fabMenuOpen

        val defaultMenuInsetPx = remember(density) { with(density) { 16.dp.toPx() } }
        val maxValidInsetPx = remember(density) { with(density) { 48.dp.toPx() } }
        var innerEndInsetPx by remember(density, layoutDirection) { mutableFloatStateOf(defaultMenuInsetPx) }
        var menuCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
        var itemCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

        fun recalcMenuInset() {
            val mCoords = menuCoords ?: return
            val iCoords = itemCoords ?: return
            if (!fabMenuOpen || !mCoords.isAttached || !iCoords.isAttached || iCoords.size.width <= 0) {
                return
            }
            val rect = mCoords.localBoundingBoxOf(iCoords, clipBounds = false)
            val inset = if (layoutDirection == LayoutDirection.Ltr) {
                mCoords.size.width - rect.right
            } else {
                rect.left
            }
            if (inset in 0f..maxValidInsetPx && abs(inset - innerEndInsetPx) > 1f) {
                innerEndInsetPx = inset
            }
        }

        if (!cancelVisible) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = expandedRightMargin, bottom = bottomPad),
            ) {
                FloatingActionButtonMenu(
                    expanded = fabMenuOpen,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .absoluteOffset {
                            val shift = if (layoutDirection == LayoutDirection.Ltr) {
                                innerEndInsetPx.roundToInt()
                            } else {
                                -innerEndInsetPx.roundToInt()
                            }
                            IntOffset(x = shift, y = 0)
                        }
                        .onGloballyPositioned { coords ->
                            menuCoords = coords
                            recalcMenuInset()
                        },
                    button = { Spacer(Modifier.size(fabCollapsed)) },
                ) {
                    FloatingActionButtonMenuItem(
                        onClick = { onMenuDismiss(); onPickWebShare() },
                        text = { Text(homeTr("Web / QR Paylaş", "Web / QR Share")) },
                        icon = { QrCodeGlyph(20.dp, LocalContentColor.current) },
                    )
                    FloatingActionButtonMenuItem(
                        onClick = { onMenuDismiss(); onPickTextShare() },
                        text = { Text(homeTr("Metin / Pano", "Text / Clipboard")) },
                        icon = { TextNoteGlyph(20.dp, LocalContentColor.current) },
                    )
                    FloatingActionButtonMenuItem(
                        onClick = { onMenuDismiss(); onPickApps() },
                        text = { Text(homeTr("Uygulamalar (APK)", "Apps (APK)")) },
                        icon = { AppsGridGlyph(20.dp, LocalContentColor.current) },
                    )
                    FloatingActionButtonMenuItem(
                        onClick = { onMenuDismiss(); onPickMusic() },
                        text = { Text(homeTr("Müzik", "Music")) },
                        icon = { MusicNoteGlyph(20.dp, LocalContentColor.current) },
                    )
                    FloatingActionButtonMenuItem(
                        onClick = { onMenuDismiss(); onPickImages() },
                        text = { Text(homeTr("Görseller", "Images")) },
                        icon = { ImageGlyph(20.dp, LocalContentColor.current) },
                    )
                    FloatingActionButtonMenuItem(
                        modifier = Modifier.onGloballyPositioned { coords ->
                            itemCoords = coords
                            recalcMenuInset()
                        },
                        onClick = { onMenuDismiss(); onPickFiles() },
                        text = { Text(homeTr("Dosyalar", "Files")) },
                        icon = { FolderMenuGlyph(20.dp, LocalContentColor.current) },
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = startPad, bottom = bottomPad),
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
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 440f),
        label = "fabScale",
    )
    val corner by animateDpAsState(
        targetValue = if (expanded) 20.dp else 33.dp,
        animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
        label = "fabCorner",
    )
    val width by animateDpAsState(
        targetValue = if (expanded) expandedWidth else 66.dp,
        animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
        label = "fabWidth",
    )
    val labelAlpha by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (expanded) 180 else 80,
            delayMillis = if (expanded) 70 else 0,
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
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 450f),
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
