package com.kshare.wear

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.kshare.core.WifiHelper
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val HomeTopGap = 17.dp
private val TitleBottomGap = 3.dp

/** M3'ün vurgulu (emphasized) yavaşlama eğrisi. */
internal val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)

internal fun wearTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

internal fun openWifi(ctx: Context) {
    if (!WifiHelper.openSettings(ctx)) {
        Toast.makeText(ctx, ctx.getString(R.string.error_open_wifi), Toast.LENGTH_SHORT).show()
    }
}

/** İleri giderken sağdan, geri dönerken soldan kayan geçiş (M3 shared-axis X benzeri). */
@Composable
internal fun <T> SlideSwitch(target: T, depth: (T) -> Int, content: @Composable (T) -> Unit) {
    AnimatedContent(
        targetState = target,
        transitionSpec = {
            val forward = depth(targetState) >= depth(initialState)
            val slide = tween<IntOffset>(durationMillis = 380, easing = Emphasized)
            if (forward) {
                (slideInHorizontally(slide) { it / 3 } + fadeIn(tween(240))) togetherWith
                    (slideOutHorizontally(slide) { -it / 3 } + fadeOut(tween(160)))
            } else {
                (slideInHorizontally(slide) { -it / 3 } + fadeIn(tween(240))) togetherWith
                    (slideOutHorizontally(slide) { it / 3 } + fadeOut(tween(160)))
            }
        },
        label = "slideSwitch",
    ) { content(it) }
}

@Composable
internal fun <T> rememberThrottled(value: T, periodMs: Long): T {
    var shown by remember { mutableStateOf(value) }
    val latest by rememberUpdatedState(value)
    LaunchedEffect(periodMs) {
        snapshotFlow { latest }.collect { v ->
            shown = v
            delay(periodMs)
        }
    }
    return shown
}

@Composable
internal fun ListScreen(
    edgeButton: (@Composable BoxScope.() -> Unit)? = null,
    listState: TransformingLazyColumnState = rememberTransformingLazyColumnState(),
    trailingSpace: Dp? = null,
    topPadding: Dp? = null,
    content: TransformingLazyColumnScope.(TransformationSpec) -> Unit,
) {
    val spec = rememberTransformationSpec()
    val trailing = trailingSpace ?: (LocalConfiguration.current.screenHeightDp * 0.38f).dp
    val body: @Composable (PaddingValues) -> Unit = { scaffoldPadding ->
        val padding = if (topPadding == null) {
            scaffoldPadding
        } else {
            PaddingValues(
                start = scaffoldPadding.calculateLeftPadding(LayoutDirection.Ltr),
                top = topPadding,
                end = scaffoldPadding.calculateRightPadding(LayoutDirection.Ltr),
                bottom = scaffoldPadding.calculateBottomPadding(),
            )
        }
        TransformingLazyColumn(state = listState, contentPadding = padding) {
            content(this, spec)
            if (trailing > 0.dp) item { Spacer(Modifier.height(trailing)) }
        }
    }
    if (edgeButton != null) {
        ScreenScaffold(scrollState = listState, scrollIndicator = {}, edgeButton = edgeButton) { body(it) }
    } else {
        ScreenScaffold(scrollState = listState, scrollIndicator = {}) { body(it) }
    }
}

@Composable
internal fun TransformingLazyColumnItemScope.KHeader(spec: TransformationSpec, text: String) {
    ListHeader(
        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
        transformation = SurfaceTransformation(spec),
    ) { Text(text, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
internal fun TransformingLazyColumnItemScope.KTitle(@Suppress("UNUSED_PARAMETER") spec: TransformationSpec) {
    val scheme = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val ver = remember {
        try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        } catch (_: Exception) {
            ""
        }
    }
    val spin = remember { Animatable(-120f) }
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) {
        launch { spin.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 120f)) }
        pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 300f))
    }
    Box(
        Modifier.fillMaxWidth().padding(bottom = TitleBottomGap),
        contentAlignment = Alignment.TopCenter,
    ) {
        Row(
            Modifier
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .clip(RoundedCornerShape(50))
                .background(scheme.primaryContainer)
                .padding(start = 7.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(32.dp)
                    .graphicsLayer { rotationZ = spin.value }
                    .clip(PolygonShape(badgePolygon))
                    .background(scheme.primary),
                contentAlignment = Alignment.Center,
            ) { AppGlyph(22.dp, scheme.onPrimary) }
            Spacer(Modifier.size(8.dp))
            Column {
                Text("K-Share", style = MaterialTheme.typography.titleLarge, color = scheme.onPrimaryContainer)
                Text(
                    "v$ver",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onPrimaryContainer.copy(alpha = 0.7f),
                )
            }
        }
    }
}

@Composable
internal fun TransformingLazyColumnItemScope.KButton(
    spec: TransformationSpec,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    tonal: Boolean = false,
    icon: (@Composable BoxScope.() -> Unit)? = null,
    secondary: (@Composable RowScope.() -> Unit)? = null,
    label: @Composable RowScope.() -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
        onLongClick = onLongClick,
        onLongClickLabel = if (onLongClick != null) stringResource(R.string.action_select) else null,
        colors = if (tonal) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors(),
        transformation = SurfaceTransformation(spec),
        icon = icon,
        secondaryLabel = secondary,
        label = label,
    )
}

@Composable
internal fun RoundIconButton(
    icon: ImageVector,
    desc: String,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    size: Dp = 54.dp,
) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(container)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = desc, tint = content, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
internal fun SendFab(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val arrowX = remember { Animatable(0f) }
    val arrowA = remember { Animatable(1f) }
    Box(
        modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(scheme.primary)
            .clickable {
                scope.launch {
                    launch { arrowA.animateTo(0f, tween(170)) }
                    arrowX.animateTo(18f, tween(190, easing = Emphasized))
                    onClick()
                    arrowX.snapTo(0f)
                    arrowA.snapTo(1f)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = stringResource(R.string.cd_next),
            tint = scheme.onPrimary,
            modifier = Modifier
                .size(26.dp)
                .offset { IntOffset(arrowX.value.dp.roundToPx(), 0) }
                .graphicsLayer { alpha = arrowA.value },
        )
    }
}
