package com.kshare.wear

import android.content.Context
import android.os.Build
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService

object WearVersionSync {
    const val DATA_PATH = "/kshare/wear_version"
    const val MSG_GET_VERSION = "/kshare/get_version"
    const val MSG_VERSION_REPLY = "/kshare/version_reply"

    fun currentVersion(ctx: Context): Pair<String, Long> = runCatching {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        val name = pi.versionName ?: "0.0.0"
        val code = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
        name to code
    }.getOrDefault("0.0.0" to 0L)

    fun publish(ctx: Context) {
        val (verName, verCode) = currentVersion(ctx)
        runCatching {
            val req = PutDataMapRequest.create(DATA_PATH).apply {
                dataMap.putString("version_name", verName)
                dataMap.putLong("version_code", verCode)
                dataMap.putLong("updated_at", System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()
            Wearable.getDataClient(ctx.applicationContext).putDataItem(req)
        }
    }
}

class WearVersionListenerService : WearableListenerService() {
    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path == WearVersionSync.MSG_GET_VERSION) {
            val (verName, verCode) = WearVersionSync.currentVersion(this)
            WearVersionSync.publish(this)
            val payload = "$verName|$verCode".toByteArray(Charsets.UTF_8)
            runCatching {
                Wearable.getMessageClient(this)
                    .sendMessage(messageEvent.sourceNodeId, WearVersionSync.MSG_VERSION_REPLY, payload)
            }
        }
    }
}
