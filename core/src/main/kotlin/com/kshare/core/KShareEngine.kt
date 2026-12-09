package com.kshare.core

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionOptions
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionType
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Quick Share tarzı aktarım (Nearby Connections).
 * Keşif BLE ile, asıl aktarım mümkünse Wi-Fi'ye yükseltilerek yapılır.
 */
class KShareEngine(context: Context, var deviceName: String) {

    private val app = context.applicationContext
    private val client: ConnectionsClient = Nearby.getConnectionsClient(app)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val saver = FileSaver(app)

    private val _state = MutableStateFlow(ShareState())
    val state: StateFlow<ShareState> = _state.asStateFlow()

    private var sending = false
    private var receiving = false
    private var pendingUris: List<Uri> = emptyList()
    private var activeEndpoint: String? = null
    private var outgoingTotal = 0
    private val names = HashMap<Long, String>()
    private val incomingFiles = HashMap<Long, Payload>()
    private val outgoing = HashSet<Long>()

    // ---------- genel API ----------

    fun clearTransfers() {
        _state.update { it.copy(transfers = emptyList(), error = null) }
    }

    fun startReceiving() {
        stopAll()
        receiving = true
        val options = AdvertisingOptions.Builder()
            .setStrategy(STRATEGY)
            .setConnectionType(ConnectionType.DISRUPTIVE)
            .build()
        client.startAdvertising(deviceName, SERVICE_ID, connectionCallback, options)
            .addOnSuccessListener {
                _state.update { s -> if (s.stage == Stage.Idle) s.copy(stage = Stage.Advertising) else s }
            }
            .addOnFailureListener { fail(it.message) }
    }

    fun startDiscovery() {
        stopAll()
        sending = true
        val options = DiscoveryOptions.Builder().setStrategy(STRATEGY).build()
        client.startDiscovery(SERVICE_ID, discoveryCallback, options)
            .addOnSuccessListener {
                _state.update { s -> if (s.stage == Stage.Idle) s.copy(stage = Stage.Discovering) else s }
            }
            .addOnFailureListener { fail(it.message) }
    }

    fun sendTo(peerId: String, uris: List<Uri>) {
        if (uris.isEmpty()) return
        pendingUris = uris
        _state.update { it.copy(stage = Stage.Connecting, transfers = emptyList(), error = null) }
        val options = ConnectionOptions.Builder()
            .setConnectionType(ConnectionType.DISRUPTIVE)
            .build()
        client.requestConnection(deviceName, peerId, connectionCallback, options)
            .addOnFailureListener { e ->
                _state.update { s -> s.copy(stage = Stage.Discovering, error = e.message) }
            }
    }

    fun accept() {
        val req = _state.value.incoming ?: return
        _state.update { it.copy(incoming = null) }
        client.acceptConnection(req.endpointId, payloadCallback)
    }

    fun decline() {
        val req = _state.value.incoming ?: return
        _state.update { it.copy(incoming = null) }
        client.rejectConnection(req.endpointId)
    }

    fun stopAll() {
        client.stopAllEndpoints()
        sending = false
        receiving = false
        names.clear()
        incomingFiles.clear()
        outgoing.clear()
        outgoingTotal = 0
        activeEndpoint = null
        _state.update { ShareState(received = it.received, transfers = it.transfers) }
    }

    // ---------- geri çağrılar ----------

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
            _state.update { s ->
                s.copy(peers = s.peers.filterNot { it.id == id } + Peer(id, info.endpointName))
            }
        }

        override fun onEndpointLost(id: String) {
            _state.update { s -> s.copy(peers = s.peers.filterNot { it.id == id }) }
        }
    }

    private val connectionCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            if (sending) {
                client.acceptConnection(id, payloadCallback)
            } else {
                _state.update {
                    it.copy(incoming = IncomingRequest(id, info.endpointName, info.authenticationDigits))
                }
            }
        }

        override fun onConnectionResult(id: String, result: ConnectionResolution) {
            if (result.status.isSuccess) {
                client.stopDiscovery()
                client.stopAdvertising()
                activeEndpoint = id
                _state.update {
                    it.copy(
                        stage = Stage.Transferring,
                        incoming = null,
                        peers = emptyList(),
                        error = null,
                        transfers = if (sending) it.transfers else emptyList(),
                    )
                }
                if (sending) sendFiles(id)
            } else {
                _state.update { it.copy(incoming = null) }
                if (sending) {
                    _state.update {
                        it.copy(stage = Stage.Discovering, error = "Bağlantı reddedildi veya kurulamadı")
                    }
                }
            }
        }

        override fun onDisconnected(id: String) {
            val interrupted = _state.value.stage == Stage.Transferring &&
                (outgoing.isNotEmpty() || incomingFiles.isNotEmpty())
            when {
                receiving -> startReceiving()
                sending && _state.value.stage != Stage.Done -> startDiscovery()
            }
            if (interrupted) fail("Bağlantı koptu")
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(id: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> payload.asBytes()?.let { bytes ->
                    val s = String(bytes)
                    val i = s.indexOf('|')
                    val pid = if (i > 0) s.substring(0, i).toLongOrNull() else null
                    if (pid != null) {
                        val fileName = s.substring(i + 1)
                        names[pid] = fileName
                        updateItem(pid) { it.copy(name = fileName) }
                    }
                }
                Payload.Type.FILE -> {
                    incomingFiles[payload.id] = payload
                    _state.update {
                        it.copy(
                            transfers = it.transfers +
                                TransferItem(payload.id, names[payload.id] ?: "dosya", sending = false),
                        )
                    }
                }
            }
        }

        override fun onPayloadTransferUpdate(id: String, u: PayloadTransferUpdate) {
            val pid = u.payloadId
            val isOut = pid in outgoing
            val isIn = pid in incomingFiles
            if (!isOut && !isIn) return
            when (u.status) {
                PayloadTransferUpdate.Status.IN_PROGRESS -> updateItem(pid) {
                    it.copy(
                        done = u.bytesTransferred,
                        total = if (u.totalBytes > 0) u.totalBytes else it.total,
                    )
                }
                PayloadTransferUpdate.Status.SUCCESS -> if (isOut) onOutgoingSuccess(pid) else saveReceived(pid, u.totalBytes)
                PayloadTransferUpdate.Status.FAILURE,
                PayloadTransferUpdate.Status.CANCELED -> fail("Aktarım başarısız oldu")
            }
        }
    }

    // ---------- yardımcılar ----------

    private fun updateItem(id: Long, block: (TransferItem) -> TransferItem) {
        _state.update { s -> s.copy(transfers = s.transfers.map { if (it.id == id) block(it) else it }) }
    }

    private fun sendFiles(endpointId: String) {
        val items = ArrayList<TransferItem>()
        for (uri in pendingUris) {
            try {
                val name = displayName(uri)
                val pfd = app.contentResolver.openFileDescriptor(uri, "r") ?: continue
                val size = pfd.statSize
                val file = Payload.fromFile(pfd)
                names[file.id] = name
                outgoing.add(file.id)
                items += TransferItem(file.id, name, sending = true, total = size, uri = uri.toString())
                client.sendPayload(endpointId, Payload.fromBytes("${file.id}|$name".toByteArray()))
                client.sendPayload(endpointId, file)
            } catch (e: Exception) {
                fail("Dosya açılamadı: ${e.message}")
            }
        }
        outgoingTotal = outgoing.size
        _state.update { it.copy(transfers = items) }
        if (outgoing.isEmpty()) fail("Gönderilecek dosya açılamadı")
    }

    private fun onOutgoingSuccess(pid: Long) {
        updateItem(pid) { it.copy(finished = true, done = if (it.total > 0) it.total else it.done) }
        outgoing.remove(pid)
        if (outgoing.isEmpty()) {
            _state.update { it.copy(stage = Stage.Done, sentCount = outgoingTotal) }
            val id = activeEndpoint
            scope.launch {
                delay(1500)
                if (id != null) client.disconnectFromEndpoint(id)
            }
        }
    }

    private fun saveReceived(pid: Long, totalBytes: Long) {
        val payload = incomingFiles.remove(pid) ?: return
        val name = names.remove(pid) ?: "kshare_$pid"
        val pfd = payload.asFile()?.asParcelFileDescriptor() ?: return
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    ParcelFileDescriptor.AutoCloseInputStream(pfd).use { saver.save(name, it) }
                }
            }
            result
                .onSuccess { uri ->
                    _state.update { s ->
                        s.copy(
                            transfers = s.transfers.map {
                                if (it.id == pid) {
                                    it.copy(
                                        finished = true,
                                        total = if (it.total > 0) it.total else totalBytes,
                                        done = if (it.total > 0) it.total else totalBytes,
                                        uri = uri.toString(),
                                    )
                                } else it
                            },
                            received = listOf(ReceivedFile(name, uri.toString(), System.currentTimeMillis())) + s.received,
                        )
                    }
                }
                .onFailure { fail("Kaydedilemedi: ${it.message}") }
        }
    }

    private fun displayName(uri: Uri): String =
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            ?: uri.lastPathSegment
            ?: "dosya"

    private fun fail(message: String?) {
        _state.update { it.copy(error = message ?: "Bilinmeyen hata") }
    }

    private companion object {
        const val SERVICE_ID = "com.kshare.v1"
        val STRATEGY: Strategy = Strategy.P2P_POINT_TO_POINT
    }
}
