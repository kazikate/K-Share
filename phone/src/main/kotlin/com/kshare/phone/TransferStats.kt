@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kshare.phone

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kshare.core.ShareState
import com.kshare.core.Stage
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import org.json.JSONObject

private fun statTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText

data class StatsBucket(
    val totalBytes: Long = 0L,
    val totalDurationMs: Long = 0L,
    val successCount: Int = 0,
    val failedCount: Int = 0,
    val maxSpeedBps: Long = 0L,
) {
    val totalCount: Int get() = successCount + failedCount
    val avgSpeedBps: Long
        get() = if (totalDurationMs > 0L && totalBytes > 0L) {
            ((totalBytes.toDouble() * 1000.0) / totalDurationMs.toDouble()).toLong()
        } else {
            0L
        }
    val successRate: Float
        get() = if (totalCount > 0) successCount.toFloat() / totalCount.toFloat() else 0f
}

data class DailyStatPoint(
    val dayKey: String,
    val shortLabel: String,
    val bucket: StatsBucket,
)

data class TransferStatsSnapshot(
    val overall: StatsBucket = StatsBucket(),
    val daily: Map<String, StatsBucket> = emptyMap(),
)

/**
 * İsteğe bağlı aktarım istatistiklerini (genel + son 14 gün) SharedPreferences'ta saklar.
 */
class TransferStatsStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("kshare_stats_v1", Context.MODE_PRIVATE)

    var snapshot by mutableStateOf(load())
        private set

    fun recordTransfer(
        bytes: Long,
        durationMs: Long,
        peakSpeedBps: Long,
        success: Boolean,
    ) {
        val safeBytes = bytes.coerceAtLeast(0L)
        val safeDur = durationMs.coerceAtLeast(if (safeBytes > 0L) 100L else 0L)
        val avgBps = if (safeDur > 0L && safeBytes > 0L) {
            ((safeBytes.toDouble() * 1000.0) / safeDur.toDouble()).toLong()
        } else {
            0L
        }
        val safePeak = maxOf(peakSpeedBps, avgBps)
        val dayKey = todayKey()

        val cur = snapshot
        val nextOverall = mergeBucket(cur.overall, safeBytes, safeDur, safePeak, success)
        val nextDaily = cur.daily.toMutableMap()
        val prevDay = nextDaily[dayKey] ?: StatsBucket()
        nextDaily[dayKey] = mergeBucket(prevDay, safeBytes, safeDur, safePeak, success)

        // En fazla son 14 günü tut
        val trimmedDaily = nextDaily.entries
            .sortedByDescending { it.key }
            .take(MAX_DAYS)
            .associate { it.key to it.value }

        val updated = TransferStatsSnapshot(overall = nextOverall, daily = trimmedDaily)
        snapshot = updated
        save(updated)
    }

    fun clear() {
        snapshot = TransferStatsSnapshot()
        prefs.edit().remove(KEY_DATA).apply()
    }

    fun last7Days(): List<DailyStatPoint> {
        val fmtKey = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val fmtDay = SimpleDateFormat("EEE", Locale.getDefault())
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -6)
        return buildList(7) {
            repeat(7) {
                val date = cal.time
                val key = fmtKey.format(date)
                val label = fmtDay.format(date).replace(".", "").take(3)
                add(DailyStatPoint(key, label, snapshot.daily[key] ?: StatsBucket()))
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
        }
    }

    fun todayBucket(): StatsBucket = snapshot.daily[todayKey()] ?: StatsBucket()

    private fun mergeBucket(
        cur: StatsBucket,
        bytes: Long,
        durationMs: Long,
        peakBps: Long,
        success: Boolean,
    ): StatsBucket = StatsBucket(
        totalBytes = cur.totalBytes + bytes,
        totalDurationMs = cur.totalDurationMs + durationMs,
        successCount = cur.successCount + if (success) 1 else 0,
        failedCount = cur.failedCount + if (success) 0 else 1,
        maxSpeedBps = maxOf(cur.maxSpeedBps, peakBps),
    )

    private fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun load(): TransferStatsSnapshot {
        val raw = prefs.getString(KEY_DATA, null) ?: return TransferStatsSnapshot()
        return runCatching {
            val root = JSONObject(raw)
            val overall = parseBucket(root.optJSONObject("overall"))
            val dailyObj = root.optJSONObject("daily")
            val dailyMap = LinkedHashMap<String, StatsBucket>()
            if (dailyObj != null) {
                val keys = dailyObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    dailyMap[k] = parseBucket(dailyObj.optJSONObject(k))
                }
            }
            TransferStatsSnapshot(overall = overall, daily = dailyMap)
        }.getOrDefault(TransferStatsSnapshot())
    }

    private fun parseBucket(o: JSONObject?): StatsBucket {
        if (o == null) return StatsBucket()
        return StatsBucket(
            totalBytes = o.optLong("bytes", 0L),
            totalDurationMs = o.optLong("dur", 0L),
            successCount = o.optInt("ok", 0),
            failedCount = o.optInt("fail", 0),
            maxSpeedBps = o.optLong("maxBps", 0L),
        )
    }

    private fun serializeBucket(b: StatsBucket): JSONObject = JSONObject().apply {
        put("bytes", b.totalBytes)
        put("dur", b.totalDurationMs)
        put("ok", b.successCount)
        put("fail", b.failedCount)
        put("maxBps", b.maxSpeedBps)
    }

    private fun save(snap: TransferStatsSnapshot) {
        val dailyObj = JSONObject()
        snap.daily.forEach { (k, v) -> dailyObj.put(k, serializeBucket(v)) }
        val root = JSONObject().apply {
            put("overall", serializeBucket(snap.overall))
            put("daily", dailyObj)
        }
        prefs.edit().putString(KEY_DATA, root.toString()).apply()
    }

    companion object {
        private const val KEY_DATA = "stats_json_v1"
        private const val MAX_DAYS = 14
    }
}

/**
 * Aktarım istatistikleri ayarlardan açıkken [ShareState] akışını izleyip
 * tamamlanan veya başarısız olan aktarımları otomatik olarak kaydeder.
 */
@Composable
fun TrackTransferStats(
    state: ShareState,
    settings: AppSettings,
    store: TransferStatsStore,
) {
    var activeSession by remember { mutableStateOf(false) }
    var startMs by remember { mutableLongStateOf(0L) }
    var lastBytes by remember { mutableLongStateOf(0L) }
    var lastSampleMs by remember { mutableLongStateOf(0L) }
    var peakBps by remember { mutableLongStateOf(0L) }
    var peakObservedBytes by remember { mutableLongStateOf(0L) }
    val recordedReceived = remember { HashSet<String>() }

    LaunchedEffect(
        settings.statsEnabled,
        state.stage,
        state.transfers,
        state.error,
        state.paused,
    ) {
        if (!settings.statsEnabled) {
            activeSession = false
            return@LaunchedEffect
        }

        val now = System.currentTimeMillis()
        val currentDoneBytes = state.transfers.sumOf { if (it.finished) it.total else it.done }

        when (state.stage) {
            Stage.Transferring -> {
                if (!activeSession) {
                    activeSession = true
                    startMs = now
                    lastBytes = currentDoneBytes
                    lastSampleMs = now
                    peakBps = 0L
                    peakObservedBytes = currentDoneBytes
                } else {
                    if (currentDoneBytes > peakObservedBytes) {
                        peakObservedBytes = currentDoneBytes
                    }
                    if (!state.paused && currentDoneBytes > lastBytes) {
                        val dt = now - lastSampleMs
                        if (dt >= 250L) {
                            val instBps = (((currentDoneBytes - lastBytes).toDouble() * 1000.0) / dt.toDouble()).toLong()
                            if (instBps > peakBps) peakBps = instBps
                            lastBytes = currentDoneBytes
                            lastSampleMs = now
                        }
                    } else if (state.paused) {
                        lastBytes = currentDoneBytes
                        lastSampleMs = now
                    }
                }

                // Alıcı tarafında biten her dosyayı anında kaydet
                val finishedIncoming = state.transfers.filter { !it.sending && it.finished }
                for (item in finishedIncoming) {
                    val key = "${item.id}|${item.name}|${item.uri.orEmpty()}"
                    if (recordedReceived.add(key)) {
                        val dur = (now - startMs).coerceAtLeast(150L)
                        store.recordTransfer(
                            bytes = item.total.coerceAtLeast(item.done),
                            durationMs = dur,
                            peakSpeedBps = peakBps,
                            success = true,
                        )
                        startMs = now
                        peakBps = 0L
                        lastBytes = 0L
                        lastSampleMs = now
                    }
                }
            }
            Stage.Done -> {
                if (activeSession) {
                    val sendingTotal = state.transfers
                        .filter { it.sending && it.finished }
                        .sumOf { it.total.coerceAtLeast(it.done) }
                    if (sendingTotal > 0L) {
                        val dur = (now - startMs).coerceAtLeast(150L)
                        store.recordTransfer(
                            bytes = sendingTotal,
                            durationMs = dur,
                            peakSpeedBps = peakBps,
                            success = true,
                        )
                    }
                    activeSession = false
                    recordedReceived.clear()
                }
            }
            else -> {
                if (activeSession) {
                    if (state.error != null) {
                        val dur = (now - startMs).coerceAtLeast(150L)
                        store.recordTransfer(
                            bytes = peakObservedBytes,
                            durationMs = dur,
                            peakSpeedBps = peakBps,
                            success = false,
                        )
                    }
                    activeSession = false
                    recordedReceived.clear()
                }
            }
        }
    }
}

private enum class StatsScope { Overall, Daily }

/**
 * M3 Expressive grafiksel aktarım istatistikleri BottomSheet'i.
 */
@Composable
fun TransferStatsSheet(
    store: TransferStatsStore,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()

    var scopeTab by remember { mutableStateOf(StatsScope.Overall) }
    var confirmClear by remember { mutableStateOf(false) }

    val days = remember(store.snapshot) { store.last7Days() }
    var selectedDayIndex by remember(days) { mutableIntStateOf(days.lastIndex.coerceAtLeast(0)) }

    val activeBucket = when (scopeTab) {
        StatsScope.Overall -> store.snapshot.overall
        StatsScope.Daily -> days.getOrNull(selectedDayIndex)?.bucket ?: store.todayBucket()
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
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 20.dp),
        ) {
            // Başlık + Genel / Günlük kapsül seçici
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = statTr("Aktarım İstatistikleri", "Transfer Statistics"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (scopeTab == StatsScope.Overall) {
                            statTr("Tüm zamanların özeti", "All-time summary")
                        } else {
                            val d = days.getOrNull(selectedDayIndex)
                            statTr("Günlük detay · ${d?.shortLabel.orEmpty()}", "Daily detail · ${d?.shortLabel.orEmpty()}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.width(8.dp))

                ExpressiveScopePill(
                    selected = scopeTab,
                    onSelect = { next ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scopeTab = next
                    },
                )
            }

            Spacer(Modifier.height(16.dp))

            SheetScrollFadeBox(
                scrollState = scrollState,
                fadeColor = scheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // 1) Bento Özet Kartları: Toplam Veri + Aktarım Süresi
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HeroMetricCard(
                            title = statTr("Aktarılan Veri", "Data Transferred"),
                            value = formatStatBytes(activeBucket.totalBytes),
                            subtitle = statTr("${activeBucket.totalCount} aktarım", "${activeBucket.totalCount} transfers"),
                            containerColor = scheme.primaryContainer,
                            contentColor = scheme.onPrimaryContainer,
                            glyph = HeroGlyph.Data,
                            modifier = Modifier.weight(1f),
                        )
                        HeroMetricCard(
                            title = statTr("Aktarım Süresi", "Transfer Time"),
                            value = formatDuration(activeBucket.totalDurationMs),
                            subtitle = if (activeBucket.totalCount > 0) {
                                statTr(
                                    "Ort. ${formatDuration(activeBucket.totalDurationMs / activeBucket.totalCount)}",
                                    "Avg ${formatDuration(activeBucket.totalDurationMs / activeBucket.totalCount)}",
                                )
                            } else {
                                statTr("Henüz kayıt yok", "No records yet")
                            },
                            containerColor = scheme.tertiaryContainer,
                            contentColor = scheme.onTertiaryContainer,
                            glyph = HeroGlyph.Time,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // 2) Hız Grafiği Kartı (Ortalama & Maksimum Hız)
                    SpeedBarsCard(
                        avgBps = activeBucket.avgSpeedBps,
                        maxBps = activeBucket.maxSpeedBps,
                    )

                    // 3) Başarı Oranı Donut Grafiği (Başarılı / Başarısız)
                    SuccessRatioCard(
                        successCount = activeBucket.successCount,
                        failedCount = activeBucket.failedCount,
                    )

                    // 4) Son 7 Gün Sütun Grafiği (Dokunarak gün seçilebilir)
                    WeeklyBarChartCard(
                        days = days,
                        selectedIndex = selectedDayIndex,
                        onSelectDay = { idx ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedDayIndex = idx
                            scopeTab = StatsScope.Daily
                        },
                    )

                    Spacer(Modifier.height(4.dp))
                }
            }

            Spacer(Modifier.height(14.dp))

            // Alt butonlar: Sıfırla & Kapat
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        if (!confirmClear) {
                            confirmClear = true
                        } else {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            store.clear()
                            confirmClear = false
                        }
                    },
                    enabled = store.snapshot.overall.totalCount > 0,
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (confirmClear) scheme.errorContainer else scheme.surfaceContainerHigh,
                        contentColor = if (confirmClear) scheme.onErrorContainer else scheme.onSurfaceVariant,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (confirmClear) statTr("Emin misin?", "Confirm?") else statTr("Sıfırla", "Reset"),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }

                FilledTonalButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1.2f)
                        .height(50.dp),
                ) {
                    Text(stringResource(R.string.action_close), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ExpressiveScopePill(
    selected: StatsScope,
    onSelect: (StatsScope) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = scheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            listOf(
                StatsScope.Overall to statTr("Genel", "All"),
                StatsScope.Daily to statTr("Günlük", "Daily"),
            ).forEach { (tab, label) ->
                val active = selected == tab
                val bg by animateColorAsState(
                    if (active) scheme.primary else Color.Transparent,
                    tween(200),
                    label = "scopeBg",
                )
                val fg by animateColorAsState(
                    if (active) scheme.onPrimary else scheme.onSurfaceVariant,
                    tween(200),
                    label = "scopeFg",
                )
                Surface(
                    onClick = { onSelect(tab) },
                    shape = CircleShape,
                    color = bg,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = fg,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }
}

private enum class HeroGlyph { Data, Time }

@Composable
private fun HeroMetricCard(
    title: String,
    value: String,
    subtitle: String,
    containerColor: Color,
    contentColor: Color,
    glyph: HeroGlyph,
    modifier: Modifier = Modifier,
) {
    val cookie = MaterialShapes.Cookie9Sided.toShape()
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = containerColor,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(cookie)
                        .background(contentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(16.dp)) {
                        val sw = 2.dp.toPx()
                        if (glyph == HeroGlyph.Data) {
                            // Çift yönlü aktarım okları
                            drawLine(
                                color = contentColor,
                                start = Offset(size.width * 0.25f, size.height * 0.78f),
                                end = Offset(size.width * 0.25f, size.height * 0.22f),
                                strokeWidth = sw,
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = contentColor,
                                start = Offset(size.width * 0.75f, size.height * 0.22f),
                                end = Offset(size.width * 0.75f, size.height * 0.78f),
                                strokeWidth = sw,
                                cap = StrokeCap.Round,
                            )
                            drawCircle(contentColor, radius = 2.dp.toPx(), center = Offset(size.width * 0.25f, size.height * 0.22f))
                            drawCircle(contentColor, radius = 2.dp.toPx(), center = Offset(size.width * 0.75f, size.height * 0.78f))
                        } else {
                            // Minimal saat ikonu
                            drawCircle(
                                color = contentColor,
                                radius = size.minDimension * 0.44f,
                                style = Stroke(width = sw),
                            )
                            drawLine(
                                color = contentColor,
                                start = center,
                                end = Offset(center.x, center.y - size.minDimension * 0.24f),
                                strokeWidth = sw,
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = contentColor,
                                start = center,
                                end = Offset(center.x + size.minDimension * 0.20f, center.y + size.minDimension * 0.08f),
                                strokeWidth = sw,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = contentColor.copy(alpha = 0.84f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            AnimatedContent(
                targetState = value,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "heroMetricValue",
            ) { v ->
                Text(
                    text = v,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SpeedBarsCard(
    avgBps: Long,
    maxBps: Long,
) {
    val scheme = MaterialTheme.colorScheme
    val ceiling = maxOf(maxBps, avgBps, 1L).toFloat()
    val avgRatio by animateFloatAsState(
        targetValue = if (avgBps > 0L) (avgBps.toFloat() / ceiling).coerceIn(0.08f, 1f) else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 300f),
        label = "avgSpeedBar",
    )
    val maxRatio by animateFloatAsState(
        targetValue = if (maxBps > 0L) (maxBps.toFloat() / ceiling).coerceIn(0.08f, 1f) else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 300f),
        label = "maxSpeedBar",
    )

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = statTr("Aktarım Hızı", "Transfer Speed"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )

            SpeedBarRow(
                label = statTr("Ortalama Hız", "Average Speed"),
                valueText = formatSpeed(avgBps),
                fraction = avgRatio,
                barColor = scheme.primary,
                trackColor = scheme.surfaceContainerHighest,
            )

            SpeedBarRow(
                label = statTr("Maksimum Hız", "Peak Speed"),
                valueText = formatSpeed(maxBps),
                fraction = maxRatio,
                barColor = scheme.tertiary,
                trackColor = scheme.surfaceContainerHighest,
            )
        }
    }
}

@Composable
private fun SpeedBarRow(
    label: String,
    valueText: String,
    fraction: Float,
    barColor: Color,
    trackColor: Color,
) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(CircleShape)
                .background(trackColor),
        ) {
            if (fraction > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(barColor),
                )
            }
        }
    }
}

@Composable
private fun SuccessRatioCard(
    successCount: Int,
    failedCount: Int,
) {
    val scheme = MaterialTheme.colorScheme
    val total = successCount + failedCount
    val targetSuccess = if (total > 0) successCount.toFloat() / total.toFloat() else 0f
    val animSuccess by animateFloatAsState(
        targetValue = targetSuccess,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 280f),
        label = "successDonut",
    )

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(
                modifier = Modifier.size(88.dp),
                contentAlignment = Alignment.Center,
            ) {
                val trackColor = scheme.surfaceContainerHighest
                val okColor = scheme.primary
                val errColor = scheme.error

                Canvas(Modifier.fillMaxSize()) {
                    val strokePx = 11.dp.toPx()
                    val inset = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)
                    val topLeft = Offset(inset, inset)

                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                    if (total > 0) {
                        val okSweep = 360f * animSuccess
                        val failSweep = 360f - okSweep
                        if (failSweep > 1f) {
                            drawArc(
                                color = errColor,
                                startAngle = -90f + okSweep,
                                sweepAngle = failSweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round),
                            )
                        }
                        if (okSweep > 1f) {
                            drawArc(
                                color = okColor,
                                startAngle = -90f,
                                sweepAngle = okSweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round),
                            )
                        }
                    }
                }
                Text(
                    text = if (total > 0) "%${(animSuccess * 100f).toInt()}" else "—",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = statTr("Aktarım Sonuçları", "Transfer Outcomes"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = scheme.primaryContainer,
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "$successCount",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onPrimaryContainer,
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = scheme.errorContainer,
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = null,
                                tint = scheme.onErrorContainer,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "$failedCount",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onErrorContainer,
                            )
                        }
                    }
                }

                Text(
                    text = statTr(
                        "$successCount başarılı · $failedCount başarısız",
                        "$successCount succeeded · $failedCount failed",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun WeeklyBarChartCard(
    days: List<DailyStatPoint>,
    selectedIndex: Int,
    onSelectDay: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val maxBytes = remember(days) { days.maxOfOrNull { it.bucket.totalBytes }?.coerceAtLeast(1L) ?: 1L }
    val picked = days.getOrNull(selectedIndex)

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = statTr("Son 7 Gün", "Last 7 Days"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
                if (picked != null) {
                    Surface(shape = CircleShape, color = scheme.secondaryContainer) {
                        Text(
                            text = "${picked.shortLabel} · ${formatStatBytes(picked.bucket.totalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                days.forEachIndexed { idx, point ->
                    val isSelected = idx == selectedIndex
                    val targetFrac = if (point.bucket.totalBytes > 0L) {
                        (point.bucket.totalBytes.toFloat() / maxBytes.toFloat()).coerceIn(0.14f, 1f)
                    } else {
                        0.08f
                    }
                    val animFrac by animateFloatAsState(
                        targetValue = targetFrac,
                        animationSpec = spring(dampingRatio = 0.66f, stiffness = 320f),
                        label = "dayBar_$idx",
                    )
                    val barColor by animateColorAsState(
                        targetValue = when {
                            isSelected -> scheme.primary
                            point.bucket.totalBytes > 0L -> scheme.primary.copy(alpha = 0.36f)
                            else -> scheme.surfaceContainerHighest
                        },
                        animationSpec = tween(180),
                        label = "dayColor_$idx",
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelectDay(idx) },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .fillMaxHeight(animFrac)
                                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                                    .background(barColor),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = point.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) scheme.primary else scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private fun formatStatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> String.format(Locale.getDefault(), "%.2f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000L -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000L -> "${bytes / 1_000L} KB"
    else -> "$bytes B"
}

private fun formatSpeed(bps: Long): String = when {
    bps <= 0L -> "0 KB/s"
    bps >= 1_000_000L -> String.format(Locale.getDefault(), "%.1f MB/s", bps / 1_000_000.0)
    bps >= 1_000L -> "${bps / 1_000L} KB/s"
    else -> "$bps B/s"
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0L) return statTr("0 sn", "0s")
    val totalSec = (ms / 1000L).coerceAtLeast(1L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return when {
        h > 0L -> statTr("${h} sa ${m} dk", "${h}h ${m}m")
        m > 0L -> statTr("${m} dk ${s} sn", "${m}m ${s}s")
        else -> statTr("$s sn", "${s}s")
    }
}
