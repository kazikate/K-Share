package com.kshare.core

import android.net.Uri
import java.io.IOException
import javax.crypto.spec.SecretKeySpec

internal data class FastAddr(
    val ip: String,
    val port: Int,
    val token: String,
    val isV2: Boolean = false,
    val maxStreams: Int = 1,
    val aesKey: SecretKeySpec? = null,
    val supportsResume: Boolean = false,
)

internal data class QueuedFile(
    val id: Long,
    val uri: Uri,
    val name: String,
    val size: Long,
)

internal data class NearbyPeerInfo(
    val endpointId: String,
    val name: String,
    val isWatch: Boolean,
    val isTv: Boolean = false,
)

internal class ItemCancelledException : Exception()

internal object TransferProtocol {
    const val SERVICE_ID = "com.kshare.v1"
    const val TOKEN_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789"
    const val TYPE_TAG = "~k:"
    const val LAN_ENDPOINT_PREFIX = "lan:"

    // KSL2: Çift yönlü imzalı ECDH transkript el sıkışması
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
    const val RECEIVED_ACK_PREFIX = "KSHARE_RECEIVED|"
    const val IDENTITY_PREFIX = "KSHARE_ID|"
    const val AUTH_CHALLENGE_PREFIX = "KSHARE_AUTH_CHALLENGE|"
    const val AUTH_RESPONSE_PREFIX = "KSHARE_AUTH_RESPONSE|"
    const val AUTH_TIMEOUT_MS = 6_000L

    const val V2_STREAM_MAGIC = -2
    const val V2E_STREAM_MAGIC = -3
    const val V3E_STREAM_MAGIC = -4
    const val V3_KEEPALIVE_OFFSET = -2L
    const val RESUME_CHUNK_BYTES = 512 * 1024
    const val V3_FILE_OK = 1
    const val V3_FILE_HASH_MISMATCH = 2
    const val V2_ACK_OK = 0x4B534143 // "KSAC"
    const val V2_ACK_ERROR = 0x4B534552 // "KSER"
    const val V2_CANCEL_BYTE = 0x58

    const val MAX_PARALLEL_STREAMS = 3
    const val LARGE_FILE_BYTES = 100L * 1024L * 1024L

    // Protokol güvenlik sınırları
    const val MAX_FILES_PER_SESSION = 2_000
    const val MAX_FILE_SIZE_BYTES = 64L * 1024L * 1024L * 1024L // 64 GB
    const val MAX_FILE_NAME_LENGTH = 255

    const val DISCOVERY_REFRESH_MS = 4_000L
    const val RADIO_SETTLE_MS = 450L
    const val RADIO_REFRESH_GAP_MS = 450L
    const val RADIO_RETRY_BACKOFF_MS = 700L
    const val DISCONNECT_SETTLE_MS = 1_200L
    const val SAVE_WAIT_MAX_MS = 60_000L
    const val MAX_RADIO_RETRIES = 3
    const val PEER_STALE_MS = 12_000L
    const val ERROR_DISPLAY_MS = 5_000L

    fun validateIncomingFileHeader(rawName: String, size: Long, receivedCount: Int): String {
        if (receivedCount > MAX_FILES_PER_SESSION) {
            throw IOException("Oturum dosya sayısı sınırı aşıldı ($MAX_FILES_PER_SESSION)")
        }
        if (size < 0L || size > MAX_FILE_SIZE_BYTES) {
            throw IOException("Geçersiz dosya boyutu: $size")
        }
        val trimmed = if (rawName.length > MAX_FILE_NAME_LENGTH) {
            rawName.take(MAX_FILE_NAME_LENGTH)
        } else {
            rawName
        }
        return FileSaver.sanitizeFileName(trimmed)
    }
}
