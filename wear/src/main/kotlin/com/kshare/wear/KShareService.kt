package com.kshare.wear

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status

/**
 * Saat Al / Ara / Aktarım modundayken AOD geçişinde sistemin uygulamayı kapatmasını engeller
 * ve Wear OS kadranında devam eden etkinlik (Ongoing Activity) olarak görünmesini sağlar.
 */
class KShareService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val statusText = intent?.getStringExtra(EXTRA_STATUS)?.takeIf { it.isNotBlank() } ?: "K-Share"
        val iconRes = applicationInfo.icon.takeIf { it != 0 } ?: android.R.drawable.ic_menu_share
        val touchIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("K-Share")
            .setContentText(statusText)
            .setSmallIcon(iconRes)
            .setContentIntent(touchIntent)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        OngoingActivity.Builder(applicationContext, NOTIF_ID, builder)
            .setStaticIcon(iconRes)
            .setTouchIntent(touchIntent)
            .setStatus(Status.Builder().addTemplate(statusText).build())
            .build()
            .apply(applicationContext)

        startForeground(NOTIF_ID, builder.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(CHANNEL_ID, "K-Share", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    companion object {
        private const val CHANNEL_ID = "kshare_active"
        private const val NOTIF_ID = 1001
        private const val EXTRA_STATUS = "status"

        fun start(context: Context, statusText: String) {
            val intent = Intent(context, KShareService::class.java).putExtra(EXTRA_STATUS, statusText)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, KShareService::class.java)) }
        }
    }
}
