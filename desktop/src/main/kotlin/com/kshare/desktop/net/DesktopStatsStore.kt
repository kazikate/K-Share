package com.kshare.desktop.net

import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import java.util.Properties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class StatsBucket(
    val totalBytes: Long = 0L,
    val successCount: Int = 0,
    val failedCount: Int = 0,
    val totalDurationMs: Long = 0L,
    val maxSpeedBps: Long = 0L,
) {
    val totalCount: Int get() = successCount + failedCount
    val successRate: Float get() = if (totalCount > 0) successCount.toFloat() / totalCount.toFloat() else 0f
    val avgSpeedBps: Long get() = if (totalDurationMs > 0L) (totalBytes * 1_000L) / totalDurationMs else 0L
}

data class DailyStatsPoint(
    val dateKey: String,
    val shortLabel: String,
    val bucket: StatsBucket,
)

data class DeviceTransferStat(
    val peerName: String,
    val totalBytes: Long,
)

data class RecentTransferLog(
    val dateKey: String,
    val summary: String,
)

data class DesktopStatsSnapshot(
    val overall: StatsBucket = StatsBucket(),
    val daily: Map<String, StatsBucket> = emptyMap(),
    val byDevice: Map<String, Long> = emptyMap(),
    val recentLogs: List<RecentTransferLog> = emptyList(),
) {
    fun last7Days(
        today: LocalDate = LocalDate.now(),
        locale: Locale = Locale.getDefault(),
    ): List<DailyStatsPoint> {
        return (6 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val key = d.toString()
            DailyStatsPoint(
                dateKey = key,
                shortLabel = d.dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
                bucket = daily[key] ?: StatsBucket(),
            )
        }
    }

    fun topDevices(limit: Int = 4): List<DeviceTransferStat> =
        byDevice.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { DeviceTransferStat(it.key, it.value) }
}

class DesktopStatsStore {
    private val file: File get() = File(DesktopStorage.configDir, "stats.properties")
    private val _snapshot = MutableStateFlow(load())
    val snapshot: StateFlow<DesktopStatsSnapshot> = _snapshot.asStateFlow()

    @Synchronized
    fun recordTransfer(
        peerName: String,
        bytes: Long,
        durationMs: Long,
        success: Boolean,
        sampleFileName: String?,
        sending: Boolean,
    ) {
        val today = LocalDate.now().toString()
        val safeBytes = bytes.coerceAtLeast(0L)
        val safeMs = durationMs.coerceAtLeast(1L)
        val speedBps = if (safeBytes > 0L) (safeBytes * 1_000L) / safeMs else 0L

        fun StatsBucket.add(): StatsBucket = copy(
            totalBytes = totalBytes + safeBytes,
            successCount = successCount + if (success) 1 else 0,
            failedCount = failedCount + if (success) 0 else 1,
            totalDurationMs = totalDurationMs + if (safeBytes > 0L) safeMs else 0L,
            maxSpeedBps = maxOf(maxSpeedBps, speedBps),
        )

        val cur = _snapshot.value
        val nextDaily = cur.daily.toMutableMap()
        nextDaily[today] = (nextDaily[today] ?: StatsBucket()).add()

        val nextDevices = cur.byDevice.toMutableMap()
        val cleanPeer = peerName.trim().ifEmpty { "K-Share" }
        if (safeBytes > 0L) {
            nextDevices[cleanPeer] = (nextDevices[cleanPeer] ?: 0L) + safeBytes
        }

        val arrow = if (sending) "→" else "←"
        val label = sampleFileName?.takeIf { it.isNotBlank() } ?: "Transfer"
        val nextLogs = (listOf(RecentTransferLog(today, "$label $arrow $cleanPeer")) + cur.recentLogs).take(12)

        val updated = DesktopStatsSnapshot(
            overall = cur.overall.add(),
            daily = nextDaily,
            byDevice = nextDevices,
            recentLogs = nextLogs,
        )
        _snapshot.value = updated
        save(updated)
    }

    @Synchronized
    fun clear() {
        _snapshot.value = DesktopStatsSnapshot()
        runCatching { file.delete() }
    }

    private fun load(): DesktopStatsSnapshot {
        if (!file.exists()) return DesktopStatsSnapshot()
        val props = Properties()
        runCatching { file.inputStream().use(props::load) }

        val overall = parseBucket(props.getProperty("overall"))
        val daily = LinkedHashMap<String, StatsBucket>()
        val devices = LinkedHashMap<String, Long>()
        val logs = ArrayList<RecentTransferLog>()

        for (k in props.stringPropertyNames()) {
            when {
                k.startsWith("day.") -> daily[k.removePrefix("day.")] = parseBucket(props.getProperty(k))
                k.startsWith("dev.") -> props.getProperty(k)?.toLongOrNull()?.let { devices[k.removePrefix("dev.")] = it }
                k.startsWith("log.") -> {
                    val idx = k.removePrefix("log.").toIntOrNull() ?: continue
                    val v = props.getProperty(k).orEmpty()
                    val sep = v.indexOf('|')
                    if (sep > 0) {
                        while (logs.size <= idx) logs.add(RecentTransferLog("", ""))
                        logs[idx] = RecentTransferLog(v.substring(0, sep), v.substring(sep + 1))
                    }
                }
            }
        }
        return DesktopStatsSnapshot(overall, daily, devices, logs.filter { it.summary.isNotEmpty() })
    }

    private fun save(snap: DesktopStatsSnapshot) {
        val props = Properties()
        props.setProperty("overall", encodeBucket(snap.overall))
        snap.daily.entries.sortedByDescending { it.key }.take(30).forEach { (k, b) ->
            props.setProperty("day.$k", encodeBucket(b))
        }
        snap.byDevice.forEach { (name, bytes) ->
            props.setProperty("dev.$name", bytes.toString())
        }
        snap.recentLogs.forEachIndexed { i, entry ->
            props.setProperty("log.$i", "${entry.dateKey}|${entry.summary}")
        }
        runCatching { file.outputStream().use { props.store(it, "K-Share Desktop Stats") } }
    }

    private fun encodeBucket(b: StatsBucket): String =
        "${b.totalBytes},${b.successCount},${b.failedCount},${b.totalDurationMs},${b.maxSpeedBps}"

    private fun parseBucket(raw: String?): StatsBucket {
        val p = raw?.split(',') ?: return StatsBucket()
        if (p.size < 5) return StatsBucket()
        return StatsBucket(
            totalBytes = p[0].toLongOrNull() ?: 0L,
            successCount = p[1].toIntOrNull() ?: 0,
            failedCount = p[2].toIntOrNull() ?: 0,
            totalDurationMs = p[3].toLongOrNull() ?: 0L,
            maxSpeedBps = p[4].toLongOrNull() ?: 0L,
        )
    }

    companion object {
        fun formatBytes(bytes: Long): String = when {
            bytes >= 1_000_000_000L -> String.format(Locale.US, "%.2f GB", bytes / 1_000_000_000.0)
            bytes >= 1_000_000L -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
            bytes >= 1_000L -> "${bytes / 1_000L} KB"
            else -> "$bytes B"
        }

        fun formatSpeed(bps: Long): String = when {
            bps <= 0L -> "0 KB/s"
            bps >= 1_000_000L -> String.format(Locale.US, "%.1f MB/s", bps / 1_000_000.0)
            bps >= 1_000L -> "${bps / 1_000L} KB/s"
            else -> "$bps B/s"
        }
    }
}
