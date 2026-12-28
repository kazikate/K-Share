package com.kshare.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kshare.desktop.DesktopI18n
import com.kshare.desktop.dt
import com.kshare.desktop.isDesktopTr
import com.kshare.desktop.net.DesktopStatsSnapshot
import com.kshare.desktop.net.DesktopStatsStore

@Composable
internal fun StatsScreen(
    snapshot: DesktopStatsSnapshot,
    statsEnabled: Boolean,
    onEnableStats: () -> Unit,
    onClearStats: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isTr = isDesktopTr()
    val days = remember(snapshot, isTr) {
        snapshot.last7Days(locale = DesktopI18n.localeFor(isTr))
    }
    var selectedDayIndex by remember(days) { mutableIntStateOf(days.lastIndex.coerceAtLeast(0)) }
    var showDaily by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }

    val selectedDay = days.getOrNull(selectedDayIndex)
    val activeBucket = if (showDaily && selectedDay != null) selectedDay.bucket else snapshot.overall
    val topDevices = remember(snapshot) { snapshot.topDevices(4) }
    val maxDeviceBytes = remember(topDevices) { topDevices.maxOfOrNull { it.totalBytes }?.coerceAtLeast(1L) ?: 1L }
    val maxDayBytes = remember(days) { days.maxOfOrNull { it.bucket.totalBytes }?.coerceAtLeast(1L) ?: 1L }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = dt("Aktarım İstatistikleri", "Transfer Statistics"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Text(
                    text = if (showDaily && selectedDay != null) {
                        dt(
                            "Günlük detay · ${selectedDay.shortLabel} (${selectedDay.dateKey})",
                            "Daily detail · ${selectedDay.shortLabel} (${selectedDay.dateKey})",
                        )
                    } else {
                        dt("Tüm zamanlar özeti", "All-time summary")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!showDaily) {
                    Button(onClick = { showDaily = false }, shape = CircleShape) { Text(dt("Tümü", "All")) }
                } else {
                    FilledTonalButton(
                        onClick = { showDaily = false },
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.surfaceContainerHigh,
                            contentColor = scheme.onSurface,
                        ),
                    ) { Text(dt("Tümü", "All")) }
                }

                if (showDaily) {
                    Button(onClick = { showDaily = true }, shape = CircleShape) { Text(dt("Günlük", "Daily")) }
                } else {
                    FilledTonalButton(
                        onClick = { showDaily = true },
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.surfaceContainerHigh,
                            contentColor = scheme.onSurface,
                        ),
                    ) { Text(dt("Günlük", "Daily")) }
                }

                if (snapshot.overall.totalCount > 0) {
                    FilledTonalButton(
                        onClick = {
                            if (!confirmReset) {
                                confirmReset = true
                            } else {
                                onClearStats()
                                confirmReset = false
                            }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (confirmReset) scheme.error else scheme.errorContainer,
                            contentColor = if (confirmReset) scheme.onError else scheme.onErrorContainer,
                        ),
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (confirmReset) dt("Emin misin?", "Confirm?") else dt("Sıfırla", "Reset"))
                    }
                }
            }
        }

        if (!statsEnabled) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = scheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = dt("İstatistik takibi şu anda kapalı.", "Statistics tracking is currently turned off."),
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSecondaryContainer,
                    )
                    Button(onClick = onEnableStats, shape = CircleShape) { Text(dt("Etkinleştir", "Enable")) }
                }
            }
        }

        val successPct = (activeBucket.successRate * 100f).toInt()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatMetricCard(
                title = dt("Aktarılan Veri", "Data Transferred"),
                value = DesktopStatsStore.formatBytes(activeBucket.totalBytes),
                subtitle = dt("${activeBucket.totalCount} aktarım", "${activeBucket.totalCount} transfers"),
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
            StatMetricCard(
                title = dt("Ortalama Hız", "Average Speed"),
                value = DesktopStatsStore.formatSpeed(activeBucket.avgSpeedBps),
                subtitle = dt(
                    "Zirve: ${DesktopStatsStore.formatSpeed(activeBucket.maxSpeedBps)}",
                    "Peak: ${DesktopStatsStore.formatSpeed(activeBucket.maxSpeedBps)}",
                ),
                containerColor = scheme.secondaryContainer,
                contentColor = scheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            StatMetricCard(
                title = dt("Başarı Oranı", "Success Rate"),
                value = if (activeBucket.totalCount > 0) dt("%$successPct", "$successPct%") else "—",
                subtitle = "${activeBucket.successCount} ✓ · ${activeBucket.failedCount} ✕",
                containerColor = scheme.tertiaryContainer,
                contentColor = scheme.onTertiaryContainer,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                modifier = Modifier
                    .weight(0.6f)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(26.dp),
                color = scheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = dt("Son 7 Gün (Detay için bir güne tıkla)", "Last 7 Days (Click a day for details)"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(top = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        days.forEachIndexed { idx, point ->
                            val isSelected = showDaily && idx == selectedDayIndex
                            val ratio = if (point.bucket.totalBytes > 0L) {
                                (point.bucket.totalBytes.toFloat() / maxDayBytes.toFloat()).coerceIn(0.14f, 1f)
                            } else {
                                0.08f
                            }
                            val barColor = when {
                                isSelected -> scheme.primary
                                point.bucket.totalBytes > 0L -> lerp(
                                    scheme.primaryContainer.copy(alpha = 0.55f),
                                    scheme.primary,
                                    ratio,
                                )
                                else -> scheme.surfaceContainerHighest
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        selectedDayIndex = idx
                                        showDaily = true
                                    }
                                    .padding(vertical = 4.dp),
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
                                            .fillMaxHeight(ratio)
                                            .clip(
                                                RoundedCornerShape(
                                                    topStart = 12.dp,
                                                    topEnd = 12.dp,
                                                    bottomStart = 6.dp,
                                                    bottomEnd = 6.dp,
                                                ),
                                            )
                                            .background(barColor),
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = point.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) scheme.primary else scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(0.4f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    shape = RoundedCornerShape(26.dp),
                    color = scheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = dt("Cihaz Dağılımı", "Device Breakdown"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        if (topDevices.isEmpty()) {
                            Text(
                                text = dt("Henüz cihaz geçmişi kaydedilmedi.", "No device history recorded yet."),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        } else {
                            topDevices.forEach { stat ->
                                val ratio = (stat.totalBytes.toFloat() / maxDeviceBytes.toFloat()).coerceIn(0.08f, 1f)
                                DeviceStatRow(
                                    name = stat.peerName,
                                    amount = DesktopStatsStore.formatBytes(stat.totalBytes),
                                    progress = ratio,
                                )
                            }
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.85f),
                    shape = RoundedCornerShape(26.dp),
                    color = scheme.surfaceContainerLow,
                ) {
                    val dayLogs = remember(snapshot, showDaily, selectedDay) {
                        if (showDaily && selectedDay != null) {
                            snapshot.recentLogs.filter { it.dateKey == selectedDay.dateKey }.take(3)
                        } else {
                            snapshot.recentLogs.take(3)
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (showDaily && selectedDay != null) {
                                dt("${selectedDay.shortLabel} Etkinliği", "${selectedDay.shortLabel} Activity")
                            } else {
                                dt("Son Etkinlikler", "Recent Activity")
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        if (dayLogs.isEmpty()) {
                            Text(
                                text = dt("Tamamlanan aktarımlar burada görünecek.", "Completed transfers will appear here."),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        } else {
                            dayLogs.forEach { log ->
                                Text(
                                    text = "• ${log.summary}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMetricCard(
    title: String,
    value: String,
    subtitle: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.labelMedium, color = contentColor.copy(alpha = 0.85f))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DeviceStatRow(name: String, amount: String, progress: Float) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(amount, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(CircleShape),
        )
    }
}
