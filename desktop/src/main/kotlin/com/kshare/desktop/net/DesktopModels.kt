package com.kshare.desktop.net

import java.io.File
import java.io.IOException
import javax.crypto.spec.SecretKeySpec

enum class PeerDeviceType {
    Phone,
    Watch,
    Tv,
    Desktop,
    ;

    companion object {
        fun fromDeviceId(deviceId: String): PeerDeviceType = when {
            deviceId.startsWith("W:") -> Watch
            deviceId.startsWith("T:") -> Tv
            deviceId.startsWith("D:") -> Desktop
            else -> Phone
        }
    }
}

data class LanPeer(
    val deviceId: String,
    val name: String,
    val type: PeerDeviceType,
    val host: String,
    val port: Int,
)

data class IncomingRequest(
    val endpointId: String,
    val name: String,
    val code: String,
    val deviceId: String,
)

data class TransferItem(
    val id: Long,
    val name: String,
    val sending: Boolean,
    val done: Long = 0L,
    val total: Long = 0L,
    val finished: Boolean = false,
    val file: File? = null,
) {
    val fraction: Float
        get() = if (finished) 1f else if (total > 0L) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
}

data class ReceivedFile(
    val name: String,
    val file: File,
    val size: Long,
    val time: Long,
)

enum class ShareStage { Idle, Advertising, Discovering, Connecting, Transferring, Done }

data class ShareState(
    val stage: ShareStage = ShareStage.Idle,
    val peers: List<LanPeer> = emptyList(),
    val incoming: IncomingRequest? = null,
    val outgoingCode: String? = null,
    val transfers: List<TransferItem> = emptyList(),
    val sentCount: Int = 0,
    val received: List<ReceivedFile> = emptyList(),
    val error: String? = null,
    val paused: Boolean = false,
) {
    val overall: Float
        get() {
            val total = transfers.sumOf { it.total }
            if (total <= 0L) return 0f
            val done = transfers.sumOf { if (it.finished) it.total else it.done }
            return (done.toFloat() / total).coerceIn(0f, 1f)
        }
}

internal data class FastAddr(
    val ip: String,
    val port: Int,
    val token: String,
    val maxStreams: Int,
    val aesKey: SecretKeySpec,
)

internal data class QueuedFile(
    val id: Long,
    val file: File,
    val name: String,
    val size: Long,
)

internal class ItemCancelledException : Exception()

internal object DesktopProtocol {
    const val TOKEN_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789"
    const val LAN_ENDPOINT_PREFIX = "lan:"

    const val UDP_PORT = 45871
    const val UDP_MAGIC = "KSLAN2"
    const val UDP_BEACON_INTERVAL_MS = 1_500L
    const val UDP_PEER_TTL_MS = 6_000L

    const val LAN_CTRL_MAGIC_V2 = 0x4B534C32 // "KSL2"
    const val LAN_STATUS_ACCEPT = 1
    const val LAN_STATUS_REJECT = 0
    const val LAN_CONNECT_TIMEOUT_MS = 2_500
    const val LAN_PING_MSG = "KSHARE_PING"
    const val LAN_PING_INTERVAL_MS = 2_500L
    const val LAN_PING_TIMEOUT_MS = 8_000

    const val DATA_READ_TIMEOUT_MS = 10_000
    const val FINALIZE_TIMEOUT_MS = 120_000

    const val CANCEL_MSG = "KSHARE_CANCEL"
    const val PAUSE_MSG = "KSHARE_PAUSE"
    const val RESUME_MSG = "KSHARE_RESUME"
    const val CANCEL_ITEM_PREFIX = "KSHARE_CANCEL_ITEM|"
    const val FAST_DONE_MSG = "KSHARE_FAST_DONE"

    const val V2_STREAM_MAGIC = -2
    const val V2E_STREAM_MAGIC = -3
    const val V3E_STREAM_MAGIC = -4
    const val V3_KEEPALIVE_OFFSET = -2L
    const val RESUME_CHUNK_BYTES = 512 * 1024
    const val V3_FILE_OK = 1
    const val V3_FILE_HASH_MISMATCH = 2
    const val V2_ACK_OK = 0x4B534143
    const val V2_ACK_ERROR = 0x4B534552
    const val V2_CANCEL_BYTE = 0x58

    const val MAX_PARALLEL_STREAMS = 3
    const val LARGE_FILE_BYTES = 100L * 1024L * 1024L
    const val MAX_FILES_PER_SESSION = 2_000
    const val MAX_FILE_SIZE_BYTES = 64L * 1024L * 1024L * 1024L
    const val MAX_FILE_NAME_LENGTH = 255
    const val ERROR_DISPLAY_MS = 5_000L

    fun sanitizeFileName(raw: String): String {
        val clean = raw
            .replace('\\', '/')
            .substringAfterLast('/')
            .replace(Regex("[\\u0000-\\u001F\\u007F\\u202A-\\u202E\\u2066-\\u2069]"), "")
            .replace(Regex("[<>:\"/\\\\|?*]"), "_")
            .trim()
            .trimStart('.')
            .trim()
        return if (clean.isEmpty() || clean == "." || clean == "..") {
            "file_${System.currentTimeMillis()}"
        } else {
            clean.take(MAX_FILE_NAME_LENGTH)
        }
    }

    fun validateIncomingFileHeader(rawName: String, size: Long, receivedCount: Int): String {
        if (receivedCount > MAX_FILES_PER_SESSION) {
            throw IOException("Session file limit exceeded ($MAX_FILES_PER_SESSION)")
        }
        if (size < 0L || size > MAX_FILE_SIZE_BYTES) {
            throw IOException("Invalid file size: $size")
        }
        return sanitizeFileName(rawName.take(MAX_FILE_NAME_LENGTH))
    }
}
