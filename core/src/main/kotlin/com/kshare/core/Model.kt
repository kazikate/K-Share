package com.kshare.core

data class Peer(
    val id: String,
    val name: String,
    val isWatch: Boolean = false,
    val isTv: Boolean = false,
    val isDesktop: Boolean = false,
)

data class IncomingRequest(
    val endpointId: String,
    val name: String,
    val code: String,
    val deviceId: String = "",
)

/** Tek bir dosyanın aktarım durumu. */
data class TransferItem(
    val id: Long,
    val name: String,
    val sending: Boolean,
    val done: Long = 0,
    val total: Long = 0,
    val finished: Boolean = false,
    val uri: String? = null,
) {
    val fraction: Float
        get() = if (finished) 1f else if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
}

data class ReceivedFile(val name: String, val uri: String, val time: Long)

enum class Stage { Idle, Advertising, Discovering, Connecting, Transferring, Done }

data class ShareState(
    val stage: Stage = Stage.Idle,
    val peers: List<Peer> = emptyList(),
    val incoming: IncomingRequest? = null,
    val outgoingCode: String? = null,
    val transfers: List<TransferItem> = emptyList(),
    val sentCount: Int = 0,
    val received: List<ReceivedFile> = emptyList(),
    val error: String? = null,
    val linkQuality: Int = 0,
    val paused: Boolean = false,
) {
    /** 1-2: Bluetooth (yavaş), 3: Wi-Fi (hızlı) */
    val isSlow: Boolean get() = linkQuality in 1..2
    /** Tüm dosyaların toplam ilerlemesi (0..1). */
    val overall: Float
        get() {
            val total = transfers.sumOf { it.total }
            if (total <= 0L) return 0f
            return (transfers.sumOf { if (it.finished) it.total else it.done }.toFloat() / total).coerceIn(0f, 1f)
        }
}
