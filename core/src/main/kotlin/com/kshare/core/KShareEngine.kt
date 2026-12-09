package com.kshare.core

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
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
 * Quick Share-style transfer on top of Nearby Connections.
 * Discovery/handshake over BLE, then the connection is upgraded to Wi-Fi
 * (P2P_POINT_TO_POINT = highest bandwidth strategy) for the actual payload.
 */
class KShareEngine(context: Context, private val deviceName: String) {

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
    private var totalOutgoing = 0
    private val names = HashMap<Long, String>()
    private val incomingFiles = HashMap<Long, Payload>()
    private val outgoing = HashSet<Long>()

    // ---------- public API ----------

    fun startReceiving() {
        stopAll()
        receiving = true
        val options = AdvertisingOptions.Builder().setStrategy(STRATEGY).build()
        client.startAdvertising(deviceName, SERVICE_ID, connectionCallback, options)
            .addOnSuccessListener { _state.update { it.copy(stage = Stage.Advertising) } }
            .addOnFailureListener { fail(it.message) }
    }

    fun startDiscovery() {
        stopAll()
        sending = true
        val options = DiscoveryOptions.Builder().setStrategy(STRATEGY).build()
        client.startDiscovery(SERVICE_ID, discoveryCallback, options)
            .addOnSuccessListener { _state.update { it.copy(stage = Stage.Discovering) } }
            .addOnFailureListener { fail(it.message) }
    }

    fun sendTo(peerId: String, uris: List<Uri>) {
        if (uris.isEmpty()) return
        pendingUris = uris
        _state.update { it.copy(stage = Stage.Connecting, error = null) }
        client.requestConnection(deviceName, peerId, connectionCallback)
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
        totalOutgoing = 0
        activeEndpoint = null
        _state.update { ShareState(received = it.received) }
    }

    // ---------- callbacks ----------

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
                // We initiated the connection, so accept automatically.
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
                    it.copy(stage = Stage.Transferring, incoming = null, peers = emptyList(), error = null)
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
                    if (i > 0) s.substring(0, i).toLongOrNull()?.let { names[it] = s.substring(i + 1) }
                }
                Payload.Type.FILE -> incomingFiles[payload.id] = payload
            }
        }

        override fun onPayloadTransferUpdate(id: String, u: PayloadTransferUpdate) {
            val pid = u.payloadId
            val isOut = pid in outgoing
            val isIn = pid in incomingFiles
            if (!isOut && !isIn) return
            when (u.status) {
                PayloadTransferUpdate.Status.IN_PROGRESS -> _state.update {
                    it.copy(
                        progress = TransferProgress(names[pid] ?: "…", u.bytesTransferred, u.totalBytes, isOut),
                    )
                }
                PayloadTransferUpdate.Status.SUCCESS -> if (isOut) onOutgoingSuccess(pid) else saveReceived(pid)
                PayloadTransferUpdate.Status.FAILURE,
                PayloadTransferUpdate.Status.CANCELED -> fail("Aktarım başarısız oldu")
            }
        }
    }

    // ---------- helpers ----------

    private fun sendFiles(endpointId: String) {
        for (uri in pendingUris) {
            try {
                val name = displayName(uri)
                val pfd = app.contentResolver.openFileDescriptor(uri, "r") ?: continue
                val file = Payload.fromFile(pfd)
                names[file.id] = name
                outgoing.add(file.id)
                // Header first so the receiver knows the file name.
                client.sendPayload(endpointId, Payload.fromBytes("${file.id}|$name".toByteArray()))
                client.sendPayload(endpointId, file)
            } catch (e: Exception) {
                fail("Dosya açılamadı: ${e.message}")
            }
        }
        totalOutgoing = outgoing.size
        if (outgoing.isEmpty()) fail("Gönderilecek dosya açılamadı")
    }

    private fun onOutgoingSuccess(pid: Long) {
        outgoing.remove(pid)
        if (outgoing.isEmpty()) {
            _state.update { it.copy(stage = Stage.Done, progress = null, sentCount = totalOutgoing) }
            val id = activeEndpoint
            scope.launch {
                delay(1500)
                if (id != null) client.disconnectFromEndpoint(id)
            }
        }
    }

    private fun saveReceived(pid: Long) {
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
                    _state.update {
                        it.copy(
                            progress = null,
                            received = listOf(ReceivedFile(name, uri.toString(), System.currentTimeMillis())) + it.received,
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
