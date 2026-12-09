package com.kshare.core

data class Peer(val id: String, val name: String)

data class IncomingRequest(val endpointId: String, val name: String, val code: String)

data class TransferProgress(
    val fileName: String,
    val done: Long,
    val total: Long,
    val sending: Boolean,
) {
    val fraction: Float get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
}

data class ReceivedFile(val name: String, val uri: String, val time: Long)

enum class Stage { Idle, Advertising, Discovering, Connecting, Transferring, Done }

data class ShareState(
    val stage: Stage = Stage.Idle,
    val peers: List<Peer> = emptyList(),
    val incoming: IncomingRequest? = null,
    val progress: TransferProgress? = null,
    val sentCount: Int = 0,
    val received: List<ReceivedFile> = emptyList(),
    val error: String? = null,
)
