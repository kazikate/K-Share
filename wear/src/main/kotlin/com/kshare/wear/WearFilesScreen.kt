package com.kshare.wear

import android.net.Uri
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.kshare.core.DeleteResult
import com.kshare.core.FileActions
import com.kshare.core.FileBrowser
import com.kshare.core.FileEntry
import com.kshare.core.FileStore
import com.kshare.core.InstallSource
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class FNav(
    val stack: List<File>,
    val detail: File? = null,
    val actions: Boolean = false,
) {
    val dir: File get() = stack.last()
}

@Composable
internal fun FilesScreen(
    pickMode: Boolean = false,
    onSendUris: (List<Uri>) -> Unit,
    onInstall: (InstallSource) -> Unit,
    onPreviewText: (WearTextSource) -> Unit,
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val root = remember { FileBrowser.root }
    var access by remember { mutableStateOf(FileBrowser.hasAllFilesAccess()) }
    var nav by remember { mutableStateOf(FNav(listOf(root))) }
    var tick by remember { mutableIntStateOf(0) }
    var selection by remember { mutableStateOf(setOf<String>()) }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        selection = emptySet()
        nav = nav.copy(detail = null, actions = false)
        tick++
    }

    LifecycleResumeEffect(Unit) {
        access = FileBrowser.hasAllFilesAccess()
        tick++
        onPauseOrDispose { }
    }
    BackHandler(enabled = nav.actions || nav.detail != null || nav.stack.size > 1) {
        nav = when {
            nav.actions -> nav.copy(actions = false)
            nav.detail != null -> nav.copy(detail = null)
            else -> FNav(nav.stack.dropLast(1))
        }
    }
    BackHandler(enabled = !pickMode && selection.isNotEmpty() && !nav.actions) {
        selection = emptySet()
    }

    val entries by produceState<List<FileEntry>?>(initialValue = null, nav.dir, tick) {
        value = withContext(Dispatchers.IO) { FileBrowser.list(nav.dir) }
    }
    val currentFiles = remember(entries) { entries.orEmpty().filter { !it.isDir } }
    val picked = entries.orEmpty().filter { it.file.path in selection }
    val sendableInDir = picked.filter { !it.isDir }
    val pickedFilesAllDirs = remember(selection) {
        selection.map(::File).filter { it.exists() && it.isFile }
    }

    fun toggle(path: String) {
        selection = if (path in selection) selection - path else selection + path
    }

    fun selectAllOrNone() {
        val targetPaths = if (pickMode) {
            currentFiles.map { it.file.path }.toSet()
        } else {
            entries.orEmpty().map { it.file.path }.toSet()
        }
        if (targetPaths.isEmpty()) return
        selection = if (selection.containsAll(targetPaths)) {
            selection - targetPaths
        } else {
            selection + targetPaths
        }
    }

    fun deleteSelected() {
        when (val r = FileBrowser.deleteMany(ctx, picked.map { it.file })) {
            DeleteResult.Done -> {
                selection = emptySet()
                nav = nav.copy(detail = null, actions = false)
                tick++
            }
            DeleteResult.Failed ->
                Toast.makeText(ctx, ctx.getString(R.string.error_delete_failed), Toast.LENGTH_SHORT).show()
            is DeleteResult.NeedsConsent -> consent.launch(IntentSenderRequest.Builder(r.sender).build())
        }
    }

    // M3 Expressive spatial & effects motion specs
    val expressiveOffsetIn = spring<IntOffset>(dampingRatio = 0.78f, stiffness = 520f)
    val expressiveScaleIn = spring<Float>(dampingRatio = 0.78f, stiffness = 520f)
    val expressiveOffsetOut = spring<IntOffset>(dampingRatio = 0.90f, stiffness = 620f)
    val barEnter = fadeIn(tween(150)) +
        slideInVertically(animationSpec = expressiveOffsetIn) { it / 2 } +
        scaleIn(animationSpec = expressiveScaleIn, initialScale = 0.84f)
    val barExit = fadeOut(tween(110)) +
        slideOutVertically(animationSpec = expressiveOffsetOut) { it / 2 } +
        scaleOut(animationSpec = tween(120), targetScale = 0.86f)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenD = minOf(maxWidth, maxHeight)
        val actionBtnSize = if (screenD >= 216.dp) 46.dp else 42.dp
        val actionGap = if (screenD >= 216.dp) 12.dp else 10.dp
        val actionBottomPad = (screenD * 0.088f).coerceIn(16.dp, 22.dp)

        SlideSwitch(
            target = nav,
            depth = { n ->
                (n.stack.size - 1) * 3 +
                    (if (n.detail != null) 1 else 0) + (if (n.actions) 1 else 0)
            },
        ) { n ->
            val d = n.detail
            when {
                n.actions -> ListScreen { spec ->
                    item { KHeader(spec, stringResource(R.string.files_selected_count, picked.size)) }
                    item {
                        KButton(
                            spec,
                            onClick = {
                                if (sendableInDir.isEmpty()) {
                                    Toast.makeText(
                                        ctx,
                                        ctx.getString(R.string.error_cannot_send_folder),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    onSendUris(sendableInDir.map { Uri.fromFile(it.file) })
                                }
                            },
                            icon = { Icon(Icons.Filled.Share, contentDescription = null) },
                            secondary = {
                                Text(
                                    if (sendableInDir.size == 1) stringResource(R.string.file_count_one)
                                    else stringResource(R.string.file_count_many, sendableInDir.size),
                                )
                            },
                            label = { Text(stringResource(R.string.action_send_to_phone)) },
                        )
                    }
                    item {
                        KButton(
                            spec, onClick = { deleteSelected() }, tonal = true,
                            icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                            label = { Text(stringResource(R.string.action_delete)) },
                        )
                    }
                    item {
                        KButton(
                            spec,
                            onClick = { selection = emptySet(); nav = nav.copy(actions = false) },
                            tonal = true,
                            label = { Text(stringResource(R.string.action_clear_selection)) },
                        )
                    }
                }
                d != null -> {
                    val isPkg = FileActions.isInstallable(d.name)
                    val isTxt = isWearTextFile(d.name)
                    ListScreen { spec ->
                        item { KHeader(spec, stringResource(R.string.header_file)) }
                        item {
                            Text(d.name, textAlign = TextAlign.Center, maxLines = 3, modifier = Modifier.fillMaxWidth())
                        }
                        if (isTxt) {
                            item {
                                KButton(
                                    spec,
                                    onClick = { onPreviewText(WearTextSource(name = d.name, file = d)) },
                                    icon = { CopyGlyph() },
                                    label = { Text(wearTr("Oku ve Kopyala", "Read & Copy")) },
                                )
                            }
                            item {
                                KButton(
                                    spec,
                                    onClick = {
                                        scope.launch {
                                            val content = readWearText(ctx, WearTextSource(name = d.name, file = d))
                                            if (!content.isNullOrEmpty()) {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                copyWearText(ctx, content)
                                            }
                                        }
                                    },
                                    tonal = true,
                                    icon = { Icon(Icons.Filled.Check, contentDescription = null) },
                                    label = { Text(wearTr("Panoya Kopyala", "Copy to Clipboard")) },
                                )
                            }
                        } else {
                            item {
                                KButton(
                                    spec,
                                    onClick = {
                                        if (isPkg) {
                                            onInstall(InstallSource(name = d.name, file = d))
                                        } else {
                                            FileActions.open(ctx, d)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
                                        }
                                    },
                                    icon = { Icon(Icons.Filled.Check, contentDescription = null) },
                                    label = { Text(stringResource(if (isPkg) R.string.action_install else R.string.action_open)) },
                                )
                            }
                        }
                        item {
                            KButton(
                                spec, onClick = { onSendUris(listOf(Uri.fromFile(d))) }, tonal = true,
                                icon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                label = { Text(stringResource(R.string.action_send_to_phone)) },
                            )
                        }
                        item {
                            KButton(
                                spec,
                                onClick = {
                                    when (val r = FileBrowser.deleteOrRequest(ctx, d)) {
                                        DeleteResult.Done -> {
                                            nav = n.copy(detail = null)
                                            tick++
                                        }
                                        DeleteResult.Failed ->
                                            Toast.makeText(
                                                ctx,
                                                ctx.getString(R.string.error_delete_failed),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        is DeleteResult.NeedsConsent ->
                                            consent.launch(IntentSenderRequest.Builder(r.sender).build())
                                    }
                                },
                                tonal = true,
                                icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                                label = { Text(stringResource(R.string.action_delete)) },
                            )
                        }
                    }
                }
                else -> ListScreen { spec ->
                    item {
                        val headerText = when {
                            pickMode && pickedFilesAllDirs.isNotEmpty() ->
                                stringResource(R.string.files_selected_count, pickedFilesAllDirs.size)
                            pickMode && n.dir == root -> stringResource(R.string.pick_files)
                            n.dir == root -> stringResource(R.string.header_storage)
                            else -> n.dir.name
                        }
                        KHeader(spec, headerText)
                    }
                    if (!access) {
                        item {
                            KButton(
                                spec,
                                onClick = {
                                    if (!FileBrowser.requestAccess(ctx)) {
                                        Toast.makeText(
                                            ctx,
                                            ctx.getString(R.string.error_no_access_screen),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                },
                                tonal = true,
                                icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                                secondary = { Text(stringResource(R.string.action_grant_access_sub)) },
                                label = { Text(stringResource(R.string.action_grant_access)) },
                            )
                        }
                    }
                    if (n.dir == root) {
                        item {
                            KButton(
                                spec,
                                onClick = { nav = FNav(n.stack + File(root, "Download/K-Share")) },
                                icon = { FolderGlyph() },
                                secondary = { Text(stringResource(R.string.kshare_folder_sub)) },
                                label = { Text(stringResource(R.string.kshare_folder)) },
                            )
                        }
                    }
                    val list = entries
                    if (list == null) {
                        item {
                            Text(
                                stringResource(R.string.loading),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else if (list.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.empty_or_no_access),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        for (e in list) {
                            item(key = e.file.path) {
                                val sel = e.file.path in selection
                                KButton(
                                    spec,
                                    onClick = {
                                        when {
                                            pickMode -> {
                                                if (e.isDir) {
                                                    nav = FNav(n.stack + e.file)
                                                } else {
                                                    toggle(e.file.path)
                                                }
                                            }
                                            selection.isNotEmpty() -> toggle(e.file.path)
                                            else -> nav = if (e.isDir) FNav(n.stack + e.file) else n.copy(detail = e.file)
                                        }
                                    },
                                    onLongClick = {
                                        if (pickMode) {
                                            if (!e.isDir) toggle(e.file.path)
                                        } else {
                                            toggle(e.file.path)
                                        }
                                    },
                                    tonal = !sel,
                                    icon = {
                                        when {
                                            sel -> Icon(Icons.Filled.Check, contentDescription = null)
                                            e.isDir -> FolderGlyph()
                                        }
                                    },
                                    secondary = {
                                        Text(
                                            if (e.isDir) stringResource(R.string.file_folder) else FileStore.sizeText(e.size),
                                            maxLines = 1,
                                        )
                                    },
                                    label = { Text(e.name, maxLines = 1) },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (pickMode) {
            val allCurrentSelected = currentFiles.isNotEmpty() &&
                currentFiles.all { it.file.path in selection }
            val canSend = pickedFilesAllDirs.isNotEmpty()
            val selectBg by animateColorAsState(
                targetValue = if (allCurrentSelected) scheme.primaryContainer else scheme.secondaryContainer,
                animationSpec = tween(200),
                label = "pickSelectAllBg",
            )
            val selectFg by animateColorAsState(
                targetValue = if (allCurrentSelected) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                animationSpec = tween(200),
                label = "pickSelectAllFg",
            )
            val sendBg by animateColorAsState(
                targetValue = if (canSend) scheme.primary else scheme.surfaceContainerHigh,
                animationSpec = tween(200),
                label = "pickSendBg",
            )
            val sendFg by animateColorAsState(
                targetValue = if (canSend) scheme.onPrimary else scheme.onSurfaceVariant.copy(alpha = 0.55f),
                animationSpec = tween(200),
                label = "pickSendFg",
            )

            Pop(
                visible = nav.detail == null && !nav.actions && (currentFiles.isNotEmpty() || canSend),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = actionBottomPad),
                enter = barEnter,
                exit = barExit,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(actionGap)) {
                    // Sol: Tümünü Seç
                    WearExpressiveActionButton(
                        size = actionBtnSize,
                        containerColor = selectBg,
                        onClick = { selectAllOrNone() },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = stringResource(R.string.cd_select_all),
                            tint = selectFg,
                            modifier = Modifier.size(actionBtnSize * 0.48f),
                        )
                    }
                    // Sağ: Direkt Gönder
                    WearExpressiveActionButton(
                        size = actionBtnSize,
                        containerColor = sendBg,
                        onClick = {
                            if (canSend) {
                                onSendUris(pickedFilesAllDirs.map { Uri.fromFile(it) })
                            } else {
                                Toast.makeText(
                                    ctx,
                                    wearTr("Göndermek için dosya seç", "Select files to send"),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    ) {
                        WearSendActionGlyph(actionBtnSize * 0.48f, sendFg)
                    }
                }
            }
        } else {
            Pop(
                visible = selection.isNotEmpty() && nav.detail == null && !nav.actions,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = actionBottomPad),
                enter = barEnter,
                exit = barExit,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(actionGap)) {
                    WearExpressiveActionButton(
                        size = actionBtnSize,
                        containerColor = scheme.primary,
                        onClick = { nav = nav.copy(actions = true) },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.cd_options),
                            tint = scheme.onPrimary,
                            modifier = Modifier.size(actionBtnSize * 0.48f),
                        )
                    }
                    WearExpressiveActionButton(
                        size = actionBtnSize,
                        containerColor = scheme.secondaryContainer,
                        onClick = { selectAllOrNone() },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = stringResource(R.string.cd_select_all),
                            tint = scheme.onSecondaryContainer,
                            modifier = Modifier.size(actionBtnSize * 0.48f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WearExpressiveActionButton(
    size: Dp,
    containerColor: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 700f),
        label = "wearActionScale",
    )
    val corner by animateDpAsState(
        targetValue = if (pressed) size * 0.30f else size / 2f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 680f),
        label = "wearActionCorner",
    )

    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(corner))
            .background(containerColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun WearSendActionGlyph(size: Dp, color: Color) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.115f
        val st = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.66f), Offset(w * 0.5f, h * 0.18f), strokeWidth = sw, cap = StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(w * 0.28f, h * 0.38f)
            lineTo(w * 0.5f, h * 0.16f)
            lineTo(w * 0.72f, h * 0.38f)
        }
        drawPath(arrow, color, style = st)
        val tray = Path().apply {
            moveTo(w * 0.16f, h * 0.64f)
            lineTo(w * 0.16f, h * 0.80f)
            lineTo(w * 0.84f, h * 0.80f)
            lineTo(w * 0.84f, h * 0.64f)
        }
        drawPath(tray, color, style = st)
    }
}
