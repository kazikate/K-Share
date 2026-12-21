@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import com.kshare.core.WebReceivedItem
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Badge
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kshare.core.FileActions
import com.kshare.core.FileStore
import com.kshare.core.TransferItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class HistoryEntry(
    val id: Long,
    val name: String,
    val size: Long,
    val sending: Boolean,
    val uri: String?,
    val timestamp: Long,
)

private fun histTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

/** Son 60 tamamlanan dosya aktarımını (gönderilen + alınan + web) SharedPreferences içinde saklar. */
class TransferHistoryStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("kshare_history", Context.MODE_PRIVATE)

    private val sessionRecordedKeys = HashSet<String>()

    var entries by mutableStateOf(load())
        private set

    fun record(item: TransferItem) {
        if (!item.finished || item.name.isBlank()) return
        val key = "${item.id}|${item.sending}|${item.name}|${item.uri.orEmpty()}"
        if (!sessionRecordedKeys.add(key)) return

        val now = System.currentTimeMillis()
        val size = item.total.coerceAtLeast(item.done)
        val current = entries
        val duplicate = current.any {
            it.name == item.name &&
                it.sending == item.sending &&
                it.size == size &&
                it.uri == item.uri &&
                (now - it.timestamp) < 15_000L
        }
        if (duplicate) return

        addEntry(
            HistoryEntry(
                id = System.nanoTime(),
                name = item.name,
                size = size,
                sending = item.sending,
                uri = item.uri,
                timestamp = now,
            ),
        )
    }

    fun recordWebReceived(item: WebReceivedItem) {
        val u = item.uri?.toString() ?: return
        val key = "web|${item.id}|$u"
        if (!sessionRecordedKeys.add(key)) return
        addEntry(
            HistoryEntry(
                id = System.nanoTime(),
                name = item.name,
                size = item.size,
                sending = false,
                uri = u,
                timestamp = System.currentTimeMillis(),
            ),
        )
    }

    private fun addEntry(entry: HistoryEntry) {
        val updated = (listOf(entry) + entries).take(MAX_ENTRIES)
        entries = updated
        save(updated)
    }

    fun remove(id: Long) {
        val updated = entries.filterNot { it.id == id }
        entries = updated
        save(updated)
    }

    fun removeMany(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val updated = entries.filterNot { it.id in ids }
        entries = updated
        save(updated)
    }

    fun clear() {
        entries = emptyList()
        prefs.edit().remove(KEY_ITEMS).apply()
    }

    private fun load(): List<HistoryEntry> {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        HistoryEntry(
                            id = o.optLong("id"),
                            name = o.optString("name"),
                            size = o.optLong("size"),
                            sending = o.optBoolean("sending"),
                            uri = o.optString("uri").ifBlank { null },
                            timestamp = o.optLong("ts"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun save(list: List<HistoryEntry>) {
        val arr = JSONArray()
        for (e in list) {
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("name", e.name)
                    put("size", e.size)
                    put("sending", e.sending)
                    put("uri", e.uri.orEmpty())
                    put("ts", e.timestamp)
                },
            )
        }
        prefs.edit().putString(KEY_ITEMS, arr.toString()).apply()
    }

    companion object {
        private const val KEY_ITEMS = "items_v1"
        private const val MAX_ENTRIES = 60
    }
}

@Composable
fun TransferHistorySheet(
    store: TransferHistoryStore,
    onResend: (List<Uri>) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val haptic = LocalHapticFeedback.current
    val cookie = MaterialShapes.Cookie9Sided.toShape()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val list = store.entries
    var selection by remember { mutableStateOf(setOf<Long>()) }
    var actionEntry by remember { mutableStateOf<HistoryEntry?>(null) }

    val allIds = remember(list) { list.map { it.id }.toSet() }
    val allSelected = allIds.isNotEmpty() && selection.containsAll(allIds)
    val selectedEntries = remember(list, selection) { list.filter { it.id in selection } }
    val resendableUris = remember(selectedEntries) {
        selectedEntries.mapNotNull { e -> e.uri?.let { runCatching { Uri.parse(it) }.getOrNull() } }
    }

    LaunchedEffect(allIds) {
        if (selection.isNotEmpty()) {
            selection = selection.intersect(allIds)
        }
    }

    fun openEntry(entry: HistoryEntry) {
        val parsedUri = entry.uri?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return
        when {
            ApkBundleInstaller.isPackage(entry.name) -> {
                scope.launch {
                    ApkBundleInstaller.installUri(ctx, parsedUri, entry.name)?.let { err ->
                        Toast.makeText(ctx, err, Toast.LENGTH_LONG).show()
                    }
                }
            }
            isPhoneTextFile(entry.name) -> {
                onDismiss()
                PhoneTextViewerBus.open(PhoneTextSource(name = entry.name, uri = parsedUri))
            }
            else -> {
                FileActions.openUri(ctx, parsedUri, entry.name)?.let { err ->
                    Toast.makeText(ctx, err, Toast.LENGTH_LONG).show()
                }
            }
        }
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
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
        ) {
            // Başlık satırı
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (selection.isNotEmpty()) {
                    FilledTonalIconButton(
                        onClick = { selection = emptySet() },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
                Text(
                    text = if (selection.isNotEmpty()) {
                        stringResource(R.string.files_selected_count, selection.size)
                    } else {
                        histTr("Transfer Geçmişi", "Transfer History")
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (list.isNotEmpty() && selection.isEmpty()) {
                    TextButton(onClick = { store.clear() }) {
                        Text(histTr("Temizle", "Clear"))
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            if (list.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(cookie)
                                .background(scheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Text(
                            text = histTr("Henüz transfer yok", "No transfers yet"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = histTr(
                                "Gönderdiğin veya aldığın dosyalar burada listelenir.",
                                "Files you send or receive will appear here.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                val listState = rememberLazyListState()
                val currentSelection by rememberUpdatedState(selection)
                val currentOrderedIds by rememberUpdatedState(list.map { it.id })
                var autoScrollSpeed by remember { mutableFloatStateOf(0f) }

                LaunchedEffect(autoScrollSpeed) {
                    if (autoScrollSpeed == 0f) return@LaunchedEffect
                    while (true) {
                        listState.scrollBy(autoScrollSpeed)
                        delay(16)
                    }
                }

                SheetScrollFadeBox(
                    listState = listState,
                    fadeColor = scheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                var anchorIdx = -1
                                var lastIdx = -1
                                var dragAdding = true
                                var baseSel = emptySet<Long>()

                                fun hitIndex(yPx: Float): Int {
                                    val info = listState.layoutInfo
                                    val visible = info.visibleItemsInfo
                                    if (visible.isEmpty()) return -1
                                    val y = yPx.toInt() - info.beforeContentPadding
                                    val hit = visible.firstOrNull { y in it.offset..(it.offset + it.size) }
                                        ?: visible.minByOrNull { abs((it.offset + it.size / 2) - y) }
                                    val id = hit?.key as? Long ?: return -1
                                    return currentOrderedIds.indexOf(id)
                                }

                                detectDragGesturesAfterLongPress(
                                    onDragStart = { offset ->
                                        val idx = hitIndex(offset.y)
                                        if (idx < 0) return@detectDragGesturesAfterLongPress
                                        val id = currentOrderedIds[idx]
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        anchorIdx = idx
                                        lastIdx = idx
                                        baseSel = currentSelection
                                        dragAdding = id !in baseSel
                                        selection = if (dragAdding) baseSel + id else baseSel - id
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
                                        if (anchorIdx < 0) return@detectDragGesturesAfterLongPress
                                        change.consume()
                                        val y = change.position.y
                                        val h = size.height.toFloat()
                                        autoScrollSpeed = when {
                                            y < 90f -> -14f
                                            y > h - 90f -> 14f
                                            else -> 0f
                                        }
                                        val idx = hitIndex(y)
                                        if (idx >= 0 && idx != lastIdx) {
                                            lastIdx = idx
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val lo = minOf(anchorIdx, idx)
                                            val hi = maxOf(anchorIdx, idx)
                                            val rangeIds = currentOrderedIds.subList(lo, hi + 1)
                                            selection = if (dragAdding) baseSel + rangeIds else baseSel - rangeIds
                                        }
                                    },
                                )
                            },
                    ) {
                        itemsIndexed(list, key = { _, e -> e.id }) { idx, entry ->
                            val isSel = entry.id in selection
                            val prevSel = idx > 0 && list[idx - 1].id in selection
                            val nextSel = idx < list.lastIndex && list[idx + 1].id in selection
                            HistoryRow(
                                entry = entry,
                                shape = cookie,
                                isFirst = idx == 0,
                                isLast = idx == list.lastIndex,
                                selected = isSel,
                                prevSelected = prevSel,
                                nextSelected = nextSel,
                                selecting = selection.isNotEmpty(),
                                onClick = {
                                    if (selection.isNotEmpty()) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selection = if (isSel) selection - entry.id else selection + entry.id
                                    } else if (!entry.sending && entry.uri != null) {
                                        openEntry(entry)
                                    } else {
                                        actionEntry = entry
                                    }
                                },
                                onMenu = { actionEntry = entry },
                            )
                        }
                    }
                }
            }

            // Toplu seçim yapıldığında genişleyen alt alan + FileManager tarzı 3 yuvarlak M3 Expressive buton
            AnimatedVisibility(
                visible = selection.isNotEmpty(),
                enter = expandVertically(spring(dampingRatio = 0.7f, stiffness = 400f)) +
                    fadeIn(motion.fastEffectsSpec()),
                exit = shrinkVertically(motion.fastSpatialSpec()) +
                    fadeOut(motion.fastEffectsSpec()),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val selAllBg by animateColorAsState(
                        targetValue = if (allSelected) scheme.primaryContainer else scheme.secondaryContainer,
                        animationSpec = motion.fastEffectsSpec(),
                        label = "histSelAllBg",
                    )
                    val selAllFg by animateColorAsState(
                        targetValue = if (allSelected) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                        animationSpec = motion.fastEffectsSpec(),
                        label = "histSelAllFg",
                    )
                    HistoryCircleButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selection = if (allSelected) emptySet() else allIds
                        },
                        containerColor = selAllBg,
                        contentColor = selAllFg,
                        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = stringResource(R.string.cd_select_all),
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    HistoryCircleButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            store.removeMany(selection)
                            selection = emptySet()
                        },
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                        border = BorderStroke(1.dp, scheme.error.copy(alpha = 0.28f)),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    Box {
                        HistoryCircleButton(
                            onClick = {
                                if (resendableUris.isEmpty()) {
                                    Toast.makeText(
                                        ctx,
                                        histTr("Seçili öğelerin dosya bağlantısı bulunamadı.", "No resendable files selected."),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                } else {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDismiss()
                                    onResend(resendableUris)
                                }
                            },
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.tab_send),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        if (resendableUris.isNotEmpty()) {
                            Badge(
                                containerColor = scheme.tertiary,
                                contentColor = scheme.onTertiary,
                                modifier = Modifier.align(Alignment.TopEnd),
                            ) {
                                Text(resendableUris.size.toString())
                            }
                        }
                    }
                }
            }
        }
    }

    actionEntry?.let { entry ->
        HistoryItemActionSheet(
            entry = entry,
            onOpen = {
                actionEntry = null
                openEntry(entry)
            },
            onResend = {
                actionEntry = null
                val u = entry.uri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                if (u != null) {
                    onDismiss()
                    onResend(listOf(u))
                }
            },
            onDelete = {
                actionEntry = null
                store.remove(entry.id)
            },
            onDismiss = { actionEntry = null },
        )
    }
}

@Composable
private fun HistoryRow(
    entry: HistoryEntry,
    shape: Shape,
    isFirst: Boolean,
    isLast: Boolean,
    selected: Boolean,
    prevSelected: Boolean,
    nextSelected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    onMenu: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val morphSpring = spring<Dp>(dampingRatio = 0.72f, stiffness = 440f)
    val topGap by animateDpAsState(
        targetValue = when {
            isFirst -> 0.dp
            selecting && !(selected && prevSelected) -> 6.dp
            else -> 2.dp
        },
        animationSpec = morphSpring,
        label = "histRowGap",
    )
    val topR by animateDpAsState(
        targetValue = when {
            selecting -> if (selected && prevSelected) 6.dp else 22.dp
            isFirst -> 22.dp
            else -> 6.dp
        },
        animationSpec = morphSpring,
        label = "histTopR",
    )
    val bottomR by animateDpAsState(
        targetValue = when {
            selecting -> if (selected && nextSelected) 6.dp else 22.dp
            isLast -> 22.dp
            else -> 6.dp
        },
        animationSpec = morphSpring,
        label = "histBotR",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 460f),
        label = "histPressScale",
    )
    val rowBg by animateColorAsState(
        targetValue = if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh,
        animationSpec = motion.fastEffectsSpec(),
        label = "histRowBg",
    )
    val avatarBg by animateColorAsState(
        targetValue = when {
            selected -> scheme.primary
            entry.sending -> scheme.primaryContainer
            else -> scheme.tertiaryContainer
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "histAvatarBg",
    )
    val checkScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 420f),
        label = "histCheckScale",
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topGap.coerceAtLeast(0.dp))
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .clip(rowShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(shape)
                    .background(avatarBg),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = scheme.onPrimary,
                        modifier = Modifier.graphicsLayer { scaleX = checkScale; scaleY = checkScale },
                    )
                } else {
                    Text(
                        text = if (entry.sending) "↑" else "↓",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (entry.sending) scheme.onPrimaryContainer else scheme.onTertiaryContainer,
                    )
                }
            }

            Column(Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val dirLabel = if (entry.sending) histTr("Gönderildi", "Sent") else histTr("Alındı", "Received")
                Text(
                    text = "$dirLabel · ${FileStore.sizeText(entry.size)} · ${formatHistoryTime(entry.timestamp)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
private fun HistoryCircleButton(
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
        label = "histCircleScale",
    )
    val corner by animateDpAsState(
        targetValue = if (pressed) 16.dp else size / 2,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 420f),
        label = "histCircleCorner",
    )
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = containerColor,
        contentColor = contentColor,
        border = border,
        shadowElevation = 6.dp,
        modifier = Modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun HistoryItemActionSheet(
    entry: HistoryEntry,
    onOpen: () -> Unit,
    onResend: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hasUri = entry.uri != null
    val isPkg = FileActions.isInstallable(entry.name) || ApkBundleInstaller.isBundle(entry.name)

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
                text = entry.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${FileStore.sizeText(entry.size)} · ${formatHistoryTime(entry.timestamp)}",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(16.dp))

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (hasUri) {
                    HistoryActionRow(
                        title = histTr("K-Share ile Tekrar Gönder", "Resend via K-Share"),
                        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                        container = scheme.secondaryContainer,
                        content = scheme.onSecondaryContainer,
                        trailing = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        onClick = onResend,
                    )
                    if (!entry.sending) {
                        HistoryActionRow(
                            title = stringResource(if (isPkg) R.string.action_install else R.string.action_open),
                            shape = RoundedCornerShape(6.dp),
                            container = scheme.surfaceContainerHigh,
                            content = scheme.onSurface,
                            onClick = onOpen,
                        )
                    }
                }
                HistoryActionRow(
                    title = histTr("Geçmişten Sil", "Remove from History"),
                    shape = if (hasUri) {
                        RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
                    } else {
                        RoundedCornerShape(22.dp)
                    },
                    container = scheme.errorContainer.copy(alpha = 0.55f),
                    content = scheme.onErrorContainer,
                    trailing = { Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(20.dp)) },
                    onClick = onDelete,
                )
            }
        }
    }
}

@Composable
private fun HistoryActionRow(
    title: String,
    shape: RoundedCornerShape,
    container: Color,
    content: Color,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Surface(
        shape = shape,
        color = container,
        contentColor = content,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            if (trailing != null) trailing()
        }
    }
}

private fun formatHistoryTime(ts: Long): String {
    if (ts <= 0L) return ""
    val diff = System.currentTimeMillis() - ts
    return when {
        diff < 60_000L -> histTr("Az önce", "Just now")
        diff < 3_600_000L -> "${diff / 60_000L} ${histTr("dk", "m")}"
        diff < 86_400_000L -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))
        else -> SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(ts))
    }
}
