package com.kshare.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kshare.core.FileStore
import java.util.Locale

object TransferServiceBridge {
    @Volatile var onCancel: (() -> Unit)? = null
    @Volatile var cancelledByUser: Boolean = false
}

class TransferForegroundService : Service() {

    private var lastBytes: Long = 0L
    private var lastTimeMs: Long = 0L
    private var smoothedBps: Double = 0.0
    private var startedForeground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        startedForeground = false
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                TransferServiceBridge.cancelledByUser = true
                TransferServiceBridge.onCancel?.invoke()
                stopSelfClean()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                stopSelfClean()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                if (TransferServiceBridge.cancelledByUser) {
                    stopSelfClean()
                    return START_NOT_STICKY
                }
                postUpdate(
                    title = intent.getStringExtra(EXTRA_TITLE) ?: "K-Share",
                    fileName = intent.getStringExtra(EXTRA_FILE_NAME).orEmpty(),
                    done = intent.getLongExtra(EXTRA_DONE, 0L),
                    total = intent.getLongExtra(EXTRA_TOTAL, 0L),
                    percent = intent.getIntExtra(EXTRA_PERCENT, 0).coerceIn(0, 100),
                    indeterminate = intent.getBooleanExtra(EXTRA_INDETERMINATE, false),
                )
            }
        }
        return START_NOT_STICKY
    }

    internal fun postUpdate(
        title: String,
        fileName: String,
        done: Long,
        total: Long,
        percent: Int,
        indeterminate: Boolean,
    ) {
        if (TransferServiceBridge.cancelledByUser) {
            stopSelfClean()
            return
        }
        ensureChannel()
        val speedText = computeSpeedText(done, indeterminate)
        val notif = buildNotification(
            title = title,
            fileName = fileName,
            done = done,
            total = total,
            percent = percent.coerceIn(0, 100),
            indeterminate = indeterminate,
            speedText = speedText,
        )

        if (!startedForeground) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            startedForeground = true
        } else {
            getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notif)
        }
    }

    private fun computeSpeedText(done: Long, indeterminate: Boolean): String? {
        if (indeterminate || done <= 0L) {
            lastBytes = 0L
            lastTimeMs = 0L
            smoothedBps = 0.0
            return null
        }
        val now = System.currentTimeMillis()
        if (lastTimeMs > 0L && done >= lastBytes) {
            val dt = now - lastTimeMs
            if (dt >= 300L) {
                val instBps = ((done - lastBytes) * 1000.0) / dt.toDouble()
                smoothedBps = if (smoothedBps <= 0.0) instBps else (smoothedBps * 0.6 + instBps * 0.4)
                lastBytes = done
                lastTimeMs = now
            }
        } else {
            lastBytes = done
            lastTimeMs = now
        }
        if (smoothedBps < 1024.0) return null
        return "${FileStore.sizeText(smoothedBps.toLong())}/s"
    }

    private fun buildNotification(
        title: String,
        fileName: String,
        done: Long,
        total: Long,
        percent: Int,
        indeterminate: Boolean,
        speedText: String?,
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            this,
            10,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val cancelIntent = Intent(this, TransferForegroundService::class.java).apply {
            action = ACTION_CANCEL
        }
        val cancelPi = PendingIntent.getService(
            this,
            11,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val detailParts = buildList {
            if (fileName.isNotBlank()) add(fileName)
            if (!indeterminate && total > 0L) {
                add("${FileStore.sizeText(done)} / ${FileStore.sizeText(total)}")
            }
            if (speedText != null) add(speedText)
        }
        val contentText = detailParts.joinToString(" · ").ifEmpty {
            svcTr("Aktarım hazırlanıyor…", "Preparing transfer…")
        }

        val chipText = if (indeterminate) "K-Share" else "$percent%"

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_kshare_tile)
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(openPi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(chipText)
            .addAction(0, getString(R.string.action_cancel), cancelPi)

        if (Build.VERSION.SDK_INT >= 36) {
            val style = NotificationCompat.ProgressStyle()
                .addProgressSegment(NotificationCompat.ProgressStyle.Segment(100))
                .setStyledByProgress(true)
                .setProgressIndeterminate(indeterminate)
            if (!indeterminate) {
                style.setProgress(percent)
            }
            builder.setStyle(style)
        } else {
            builder.setProgress(100, percent, indeterminate)
        }

        return builder.build()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(
            CHANNEL_ID,
            svcTr("Dosya Aktarımları", "File Transfers"),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = svcTr("Canlı dosya aktarımı ilerlemesi ve Now Bar", "Live file transfer progress & Now Bar")
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(ch)
    }

    internal fun stopSelfClean() {
        startedForeground = false
        lastBytes = 0L
        lastTimeMs = 0L
        smoothedBps = 0.0
        runCatching { getSystemService(NotificationManager::class.java).cancel(NOTIF_ID) }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    companion object {
        private const val CHANNEL_ID = "kshare_transfer_live"
        private const val NOTIF_ID = 4201

        private const val ACTION_UPDATE = "com.kshare.phone.TRANSFER_UPDATE"
        private const val ACTION_STOP = "com.kshare.phone.TRANSFER_STOP"
        private const val ACTION_CANCEL = "com.kshare.phone.TRANSFER_CANCEL"

        private const val EXTRA_TITLE = "title"
        private const val EXTRA_FILE_NAME = "file_name"
        private const val EXTRA_DONE = "done"
        private const val EXTRA_TOTAL = "total"
        private const val EXTRA_PERCENT = "percent"
        private const val EXTRA_INDETERMINATE = "indeterminate"

        @Volatile private var instance: TransferForegroundService? = null

        fun update(
            ctx: Context,
            title: String,
            fileName: String,
            done: Long,
            total: Long,
            percent: Int,
            indeterminate: Boolean,
        ) {
            if (TransferServiceBridge.cancelledByUser) return
            val running = instance
            if (running != null && running.startedForeground) {
                running.postUpdate(title, fileName, done, total, percent, indeterminate)
                return
            }
            val intent = Intent(ctx, TransferForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_FILE_NAME, fileName)
                putExtra(EXTRA_DONE, done)
                putExtra(EXTRA_TOTAL, total)
                putExtra(EXTRA_PERCENT, percent)
                putExtra(EXTRA_INDETERMINATE, indeterminate)
            }
            runCatching { ContextCompat.startForegroundService(ctx, intent) }
        }

        fun stop(ctx: Context) {
            val running = instance
            if (running != null) {
                running.stopSelfClean()
                return
            }
            runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID) }
            val intent = Intent(ctx, TransferForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { ctx.startService(intent) }
        }
    }
}

private fun svcTr(trText: String, enText: String): String =
    if (Locale.getDefault().language == "tr") trText else enText
