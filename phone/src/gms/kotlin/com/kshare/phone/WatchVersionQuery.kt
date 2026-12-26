package com.kshare.phone

import android.content.Context
import android.net.Uri
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val WEAR_DATA_PATH = "/kshare/wear_version"
private const val WEAR_MSG_GET_VERSION = "/kshare/get_version"
private const val WEAR_MSG_VERSION_REPLY = "/kshare/version_reply"

internal suspend fun queryWatchVersion(ctx: Context): WatchQueryResult = withContext(Dispatchers.IO) {
    runCatching {
        val nodes = Tasks.await(Wearable.getNodeClient(ctx).connectedNodes, 3, TimeUnit.SECONDS)
        val node = nodes.firstOrNull() ?: return@runCatching WatchQueryResult.Disconnected
        val fallbackName = UpdateVerifier.sanitizeWatchDisplayName(node.displayName)

        val msgClient = Wearable.getMessageClient(ctx)
        val liveReply = withTimeoutOrNull(2500L) {
            suspendCancellableCoroutine<String?> { cont ->
                val listener = object : MessageClient.OnMessageReceivedListener {
                    override fun onMessageReceived(event: MessageEvent) {
                        if (event.path == WEAR_MSG_VERSION_REPLY) {
                            msgClient.removeListener(this)
                            val txt = String(event.data, Charsets.UTF_8)
                            if (cont.isActive) cont.resume(txt)
                        }
                    }
                }
                msgClient.addListener(listener)
                cont.invokeOnCancellation { msgClient.removeListener(listener) }
                msgClient.sendMessage(node.id, WEAR_MSG_GET_VERSION, ByteArray(0))
                    .addOnFailureListener {
                        msgClient.removeListener(listener)
                        if (cont.isActive) cont.resume(null)
                    }
            }
        }
        val replyParts = liveReply?.split('|')
        val liveVer = replyParts?.getOrNull(0)?.trim()?.ifEmpty { null }
        val liveName = replyParts?.getOrNull(2)?.trim()?.ifEmpty { null } ?: fallbackName
        if (liveVer != null) {
            return@runCatching WatchQueryResult.Installed(liveName, liveVer)
        }

        val buf = Tasks.await(
            Wearable.getDataClient(ctx).getDataItems(Uri.parse("wear://*$WEAR_DATA_PATH")),
            3,
            TimeUnit.SECONDS,
        )
        try {
            for (item in buf) {
                val map = DataMapItem.fromDataItem(item).dataMap
                val ver = map.getString("version_name")?.trim()
                if (!ver.isNullOrEmpty()) {
                    val mapName = map.getString("device_name")?.trim()?.ifEmpty { null } ?: fallbackName
                    return@runCatching WatchQueryResult.Installed(mapName, ver)
                }
            }
        } finally {
            buf.release()
        }

        WatchQueryResult.Unknown(fallbackName)
    }.getOrDefault(WatchQueryResult.Disconnected)
}
