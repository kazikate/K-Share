@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kshare.core.FileActions
import com.kshare.core.FileStore
import com.kshare.core.TransferItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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

/** Son 60 tamamlanan dosya aktarımını SharedPreferences içinde saklar. */
class TransferHistoryStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("kshare_history", Context.MODE_PRIVATE)

    var entries by mutableStateOf(load())
        private set

    fun record(item: TransferItem) {
        if (!item.finished || item.name.isBlank()) return
        val now = System.currentTimeMillis()
        val current = entries
        // Aynı transferin tekrar kaydedilmesini engelle
        val already = current.any {
            it.id == item.id ||
                (it.name == item.name && it.sending == item.sending && it.size == item.total && (now - it.timestamp) < 10_000L)
        }
        if (already) return

        val entry = HistoryEntry(
            id = item.id,
            name = item.name,
            size = item.total.coerceAtLeast(item.done),
            sending = item.sending,
            uri = item.uri,
            timestamp = now,
        )
        val updated = (listOf(entry) + current).take(MAX_ENTRIES)
        entries = updated
        save(updated)
    }

    fun remove(id: Long) {
        val updated = entries.filterNot { it.id == id }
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
    onResend: (Uri) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val list = store.entries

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = histTr("Transfer Geçmişi", "Transfer History"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (list.isNotEmpty()) {
                    TextButton(onClick = { store.clear() }) {
                        Text(histTr("Temizle", "Clear"))
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            if (list.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = histTr(
                            "Henüz tamamlanan dosya aktarımı yok.",
                            "No completed transfers yet.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    itemsIndexed(list, key = { _, e -> e.id }) { idx, entry ->
                        val shape = when {
                            list.size == 1 -> RoundedCornerShape(22.dp)
                            idx == 0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                            idx == list.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
                            else -> RoundedCornerShape(6.dp)
                        }
                        val parsedUri = entry.uri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                        val canOpen = !entry.sending && parsedUri != null

                        Surface(
                            shape = shape,
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .clickable(enabled = canOpen) {
                                    if (parsedUri != null) {
                                        if (ApkBundleInstaller.isBundle(entry.name)) {
                                            scope.launch {
                                                ApkBundleInstaller.installUri(ctx, parsedUri)?.let { err ->
                                                    Toast.makeText(ctx, err, Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        } else {
                                            FileActions.openUri(ctx, parsedUri, entry.name)?.let { err ->
                                                Toast.makeText(ctx, err, Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(
                                            if (entry.sending) scheme.primaryContainer else scheme.secondaryContainer,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (entry.sending) "↑" else "↓",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (entry.sending) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    val dirLabel = if (entry.sending) histTr("Gönderildi", "Sent") else histTr("Alındı", "Received")
                                    Text(
                                        text = "$dirLabel · ${FileStore.sizeText(entry.size)} · ${formatHistoryTime(entry.timestamp)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (parsedUri != null) {
                                    IconButton(onClick = {
                                        onDismiss()
                                        onResend(parsedUri)
                                    }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = histTr("Tekrar Gönder", "Resend"),
                                            tint = scheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                IconButton(onClick = { store.remove(entry.id) }) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = histTr("Sil", "Delete"),
                                        tint = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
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
