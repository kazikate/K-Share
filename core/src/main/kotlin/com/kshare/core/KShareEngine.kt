package com.kshare.core

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.BandwidthInfo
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
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private data class FastAddr(val ip: String, val port: Int, val token: String)

/**
 * Quick Share tarzı aktarım.
 * Eşleşme ve adres alışverişi Nearby ile, dosya akışı mümkünse aynı Wi-Fi ağı üzerinden doğrudan TCP ile
 * yapılır. Wi-Fi yolu kurulamazsa Nearby'ın kendi aktarımına düşer.
 */
class KShareEngine(context: Context, var deviceName: String) {

    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("kshare", 0)
    private val client: ConnectionsClient = Nearby.getConnectionsClient(app)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val saver = FileSaver(app)
    private val wifi = WifiKeeper(app)

    private val myType: String =
        if (app.packageManager.hasSystemFeature(PackageManager.FEATURE_WATCH)) "W" else "P"

    /** Kurulum başına sabit kısa cihaz kimliği: aynı cihaz tekrar yayın açtığında çift görünmeyi engeller. */
    private val myUid: String = prefs.getString("uid", null)?.takeIf { it.isNotBlank() }
        ?: (1..6).map { TOKEN_CHARS.random() }.joinToString("").also {
            prefs.edit().putString("uid", it).apply()
        }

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
    private val peerKeys = HashMap<String, String>()
    private val peerLastSeen = HashMap<String, Long>()
    private var discoveryRefreshJob: Job? = null
    private var errorClearJob: Job? = null
    private var pendingRetryJob: Job? = null
    private var retryPeerDeferred: CompletableDeferred<String>? = null
    private var retryTargetKey: String? = null
    private var retryOldPeerId: String? = null

    // Wi-Fi (doğrudan TCP) yolu
    private var fastAddr: CompletableDeferred<FastAddr>? = null
    private var fastJob: Job? = null
    private var fastServer: ServerSocket? = null
    private var fastSocket: Socket? = null
    private var fastIdSeq = 0L

    /** Son iptalin zamanı: iptalin yol açtığı (soket kapandı, payload iptal edildi) hatalar gösterilmez. */
    @Volatile private var cancelAt = 0L

    /** Eşleşme adına cihaz tipi ve sabit kimlik eklenir ("~k:W:abc123" saat, "~k:P:xyz789" telefon). */
    private fun advName() = "$deviceName$TYPE_TAG$myType:$myUid"

    private fun parseName(raw: String): Triple<String, Boolean, String> {
        val i = raw.lastIndexOf(TYPE_TAG)
        if (i >= 0) {
            val name = raw.substring(0, i)
            val tail = raw.substring(i + TYPE_TAG.length)
            if (tail.length >= 3 && tail[1] == ':') {
                val type = tail[0]
                val uid = tail.substring(2)
                return Triple(name, type == 'W', "$type:$uid")
            }
            if (tail.length == 1) {
                return Triple(name, tail[0] == 'W', "legacy:${tail[0]}:$name")
            }
        }
        return Triple(raw, false, "legacy:$raw")
    }

    private fun setError(message: String?) {
        errorClearJob?.cancel()
        errorClearJob = null
        val text = message?.takeIf { it.isNotBlank() }
        _state.update { it.copy(error = text) }
        if (text != null) {
            errorClearJob = scope.launch {
                delay(ERROR_DISPLAY_MS)
                _state.update { s -> if (s.error == text) s.copy(error = null) else s }
            }
        }
    }

    private fun clearRetry() {
        pendingRetryJob?.cancel()
        pendingRetryJob = null
        retryPeerDeferred = null
        retryTargetKey = null
        retryOldPeerId = null
    }

    // ---------- genel API ----------

    fun clearTransfers() {
        errorClearJob?.cancel()
        errorClearJob = null
        _state.update { it.copy(transfers = emptyList(), error = null) }
    }

    fun startReceiving() {
        reset()
        receiving = true
        wifi.start()
        val options = AdvertisingOptions.Builder()
            .setStrategy(STRATEGY)
            .setConnectionType(ConnectionType.NON_DISRUPTIVE)
            .build()
        client.startAdvertising(advName(), SERVICE_ID, connectionCallback, options)
            .addOnSuccessListener {
                _state.update { s -> if (s.stage == Stage.Idle) s.copy(stage = Stage.Advertising) else s }
            }
            .addOnFailureListener { fail(it.message) }
    }

    fun startDiscovery() {
        reset()
        sending = true
        wifi.start()
        val options = DiscoveryOptions.Builder().setStrategy(STRATEGY).build()
        client.startDiscovery(SERVICE_ID, discoveryCallback, options)
            .addOnSuccessListener {
                _state.update { s -> if (s.stage == Stage.Idle) s.copy(stage = Stage.Discovering) else s }
                startDiscoveryRefresh()
            }
            .addOnFailureListener { fail(it.message) }
    }

    /**
     * Nearby Connections'ta onEndpointLost sıkça gecikir veya hiç tetiklenmez.
     * Listede cihaz varken taramayı sessizce yenileyip tekrar görülmeyen cihazları düşürür.
     */
    private fun startDiscoveryRefresh() {
        discoveryRefreshJob?.cancel()
        discoveryRefreshJob = scope.launch {
            val options = DiscoveryOptions.Builder().setStrategy(STRATEGY).build()
            while (sending) {
                delay(DISCOVERY_REFRESH_MS)
                if (!sending || _state.value.stage != Stage.Discovering) break
                if (_state.value.peers.isEmpty()) continue

                val now = System.currentTimeMillis()
                val expiredIds = peerKeys.entries
                    .filter { (_, key) -> now - (peerLastSeen[key] ?: 0L) > PEER_STALE_MS }
                    .map { it.key }
                    .toSet()
                if (expiredIds.isNotEmpty()) {
                    expiredIds.forEach { id ->
                        val key = peerKeys.remove(id)
                        if (key != null && peerKeys.values.none { it == key }) {
                            peerLastSeen.remove(key)
                        }
                    }
                    _state.update { s -> s.copy(peers = s.peers.filterNot { it.id in expiredIds }) }
                }

                client.stopDiscovery()
                delay(50)
                if (!sending || _state.value.stage != Stage.Discovering) break
                client.startDiscovery(SERVICE_ID, discoveryCallback, options)
            }
        }
    }

    fun sendTo(peerId: String, uris: List<Uri>) {
        if (uris.isEmpty()) return
        discoveryRefreshJob?.cancel()
        errorClearJob?.cancel()
        clearRetry()
        val targetKey = peerKeys[peerId]
        pendingUris = uris
        fastAddr = CompletableDeferred()
        _state.update { it.copy(stage = Stage.Connecting, transfers = emptyList(), error = null) }
        requestPeerConnection(peerId, targetKey, allowRetry = true)
    }

    private fun requestPeerConnection(peerId: String, targetKey: String?, allowRetry: Boolean) {
        val options = ConnectionOptions.Builder()
            .setConnectionType(ConnectionType.NON_DISRUPTIVE)
            .build()
        client.requestConnection(advName(), peerId, connectionCallback, options)
            .addOnFailureListener { e ->
                val isUnknown = e.message?.contains("8011") == true ||
                    e.message?.contains("STATUS_ENDPOINT_UNKNOWN") == true
                if (allowRetry && isUnknown && sending && _state.value.stage == Stage.Connecting) {
                    retryUnknownEndpoint(peerId, targetKey)
                } else {
                    val now = System.currentTimeMillis()
                    peerKeys.values.forEach { peerLastSeen[it] = now }
                    _state.update { s -> s.copy(stage = Stage.Discovering) }
                    setError(
                        if (isUnknown) app.getString(R.string.core_err_connection_failed) else e.message,
                    )
                    startDiscoveryRefresh()
                }
            }
    }

    /**
     * Tarama tazeleme anına denk gelip 8011 (STATUS_ENDPOINT_UNKNOWN) dönen tıklamaları
     * hata göstermeden cihazı yeniden bulup tek sefer daha dener.
     */
    private fun retryUnknownEndpoint(oldPeerId: String, targetKey: String?) {
        clearRetry()
        pendingRetryJob = scope.launch {
            val freshExisting = targetKey?.let { key ->
                peerKeys.entries.firstOrNull { it.value == key && it.key != oldPeerId }?.key
            }
            if (freshExisting != null && sending && _state.value.stage == Stage.Connecting) {
                requestPeerConnection(freshExisting, targetKey, allowRetry = false)
                return@launch
            }

            val deferred = CompletableDeferred<String>()
            retryPeerDeferred = deferred
            retryTargetKey = targetKey
            retryOldPeerId = oldPeerId

            val options = DiscoveryOptions.Builder().setStrategy(STRATEGY).build()
            client.stopDiscovery()
            delay(50)
            if (!sending || _state.value.stage != Stage.Connecting) {
                clearRetry()
                return@launch
            }
            client.startDiscovery(SERVICE_ID, discoveryCallback, options)

            val freshId = withTimeoutOrNull(3_000) { deferred.await() }
            retryPeerDeferred = null
            retryTargetKey = null
            retryOldPeerId = null

            if (!sending || _state.value.stage != Stage.Connecting) return@launch
            if (freshId != null) {
                requestPeerConnection(freshId, targetKey, allowRetry = false)
            } else {
                val now = System.currentTimeMillis()
                peerKeys.values.forEach { peerLastSeen[it] = now }
                _state.update { s -> s.copy(stage = Stage.Discovering) }
                setError(app.getString(R.string.core_err_connection_failed))
                startDiscoveryRefresh()
            }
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

    fun cancelTransfer() {
        val ep = activeEndpoint
        if (ep != null) {
            runCatching { client.sendPayload(ep, Payload.fromBytes(CANCEL_MSG.toByteArray())) }
        }
        endTransfer(ep, remote = false)
    }

    private fun onRemoteCancel() {
        endTransfer(activeEndpoint, remote = true)
    }

    private fun endTransfer(endpoint: String?, remote: Boolean) {
        cancelAt = System.currentTimeMillis()
        val wasSending = sending
        runCatching { outgoing.toList().forEach { client.cancelPayload(it) } }
        runCatching { incomingFiles.keys.toList().forEach { client.cancelPayload(it) } }
        closeFast()
        discoveryRefreshJob?.cancel()
        discoveryRefreshJob = null
        clearRetry()
        fastAddr = null
        names.clear()
        incomingFiles.clear()
        outgoing.clear()
        outgoingTotal = 0
        activeEndpoint = null
        clearTransfers()
        _state.update { it.copy(stage = Stage.Idle, incoming = null, linkQuality = 0, error = null) }
        scope.launch {
            if (!remote) delay(350)
            if (endpoint != null) runCatching { client.disconnectFromEndpoint(endpoint) }
            if (wasSending) startDiscovery() else startReceiving()
            if (remote) setError(app.getString(R.string.core_err_remote_canceled))
        }
    }

    fun stopAll() {
        reset()
        wifi.stop()
    }

    private fun reset() {
        discoveryRefreshJob?.cancel()
        discoveryRefreshJob = null
        errorClearJob?.cancel()
        errorClearJob = null
        clearRetry()
        closeFast()
        fastAddr = null
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
        sending = false
        receiving = false
        names.clear()
        incomingFiles.clear()
        outgoing.clear()
        peerKeys.clear()
        peerLastSeen.clear()
        outgoingTotal = 0
        activeEndpoint = null
        _state.update { ShareState(received = it.received, transfers = it.transfers) }
    }

    // ---------- geri çağrılar ----------

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
            val (n, isWatch, key) = parseName(info.endpointName)
            val staleIds = peerKeys.entries
                .filter { it.value == key && it.key != id }
                .map { it.key }
                .toSet()
            staleIds.forEach { peerKeys.remove(it) }
            peerKeys[id] = key
            peerLastSeen[key] = System.currentTimeMillis()

            val matchIds = staleIds + id
            _state.update { s ->
                val hasExisting = s.peers.any { it.id in matchIds }
                val nextPeers = if (hasExisting) {
                    var replaced = false
                    s.peers.mapNotNull { p ->
                        if (p.id in matchIds) {
                            if (!replaced) {
                                replaced = true
                                Peer(id, n, isWatch)
                            } else null
                        } else {
                            p
                        }
                    }
                } else {
                    s.peers + Peer(id, n, isWatch)
                }
                s.copy(peers = nextPeers)
            }

            val waiting = retryPeerDeferred
            if (waiting != null && !waiting.isCompleted &&
                ((retryTargetKey != null && key == retryTargetKey) || id == retryOldPeerId)
            ) {
                waiting.complete(id)
            }
        }

        override fun onEndpointLost(id: String) {
            val key = peerKeys.remove(id)
            if (key != null && peerKeys.values.none { it == key }) {
                peerLastSeen.remove(key)
            }
            _state.update { s -> s.copy(peers = s.peers.filterNot { it.id == id }) }
        }
    }

    private val connectionCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            if (sending) {
                client.acceptConnection(id, payloadCallback)
            } else {
                val n = parseName(info.endpointName).first
                _state.update {
                    it.copy(incoming = IncomingRequest(id, n, info.authenticationDigits))
                }
            }
        }

        override fun onConnectionResult(id: String, result: ConnectionResolution) {
            if (result.status.isSuccess) {
                discoveryRefreshJob?.cancel()
                discoveryRefreshJob = null
                errorClearJob?.cancel()
                errorClearJob = null
                clearRetry()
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
                if (sending) {
                    fastJob = scope.launch {
                        val addr = withTimeoutOrNull(7000) { fastAddr?.await() }
                        val viaWifi = addr != null && sendViaWifi(addr)
                        if (!viaWifi && sending) {
                            awaitFastLink()
                            if (sending) sendFiles(id)
                        }
                    }
                } else {
                    startFastServer(id)
                }
            } else {
                _state.update { it.copy(incoming = null) }
                if (sending) {
                    val now = System.currentTimeMillis()
                    peerKeys.values.forEach { peerLastSeen[it] = now }
                    _state.update { it.copy(stage = Stage.Discovering) }
                    setError(app.getString(R.string.core_err_connection_failed))
                    startDiscoveryRefresh()
                }
            }
        }

        override fun onBandwidthChanged(id: String, info: BandwidthInfo) {
            val q = when (info.quality) {
                BandwidthInfo.Quality.HIGH -> 3
                BandwidthInfo.Quality.MEDIUM -> 2
                else -> 1
            }
            _state.update { if (q > it.linkQuality) it.copy(linkQuality = q) else it }
        }

        override fun onDisconnected(id: String) {
            val interrupted = _state.value.stage == Stage.Transferring &&
                (outgoing.isNotEmpty() || incomingFiles.isNotEmpty())
            when {
                receiving -> startReceiving()
                sending && _state.value.stage != Stage.Done -> startDiscovery()
            }
            if (interrupted) fail(app.getString(R.string.core_err_disconnected))
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(id: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> payload.asBytes()?.let { bytes ->
                    val s = String(bytes)
                    if (s == CANCEL_MSG) {
                        onRemoteCancel()
                    } else if (s.startsWith("FASTADDR|")) {
                        val p = s.split("|")
                        val port = p.getOrNull(2)?.toIntOrNull()
                        if (p.size >= 4 && port != null) fastAddr?.complete(FastAddr(p[1], port, p[3]))
                    } else {
                        val i = s.indexOf('|')
                        val pid = if (i > 0) s.substring(0, i).toLongOrNull() else null
                        if (pid != null) {
                            val fileName = s.substring(i + 1)
                            names[pid] = fileName
                            updateItem(pid) { it.copy(name = fileName) }
                        }
                    }
                }
                Payload.Type.FILE -> {
                    incomingFiles[payload.id] = payload
                    _state.update {
                        it.copy(
                            transfers = it.transfers +
                                TransferItem(
                                    payload.id,
                                    names[payload.id] ?: app.getString(R.string.core_default_file_name),
                                    sending = false,
                                ),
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
                PayloadTransferUpdate.Status.SUCCESS ->
                    if (isOut) onOutgoingSuccess(pid) else saveReceived(pid, u.totalBytes)
                PayloadTransferUpdate.Status.FAILURE,
                PayloadTransferUpdate.Status.CANCELED -> fail(app.getString(R.string.core_err_transfer_failed))
            }
        }
    }

    // ---------- Wi-Fi (doğrudan TCP) yolu ----------

    private fun startFastServer(endpointId: String) {
        fastJob = scope.launch {
            var ip: String? = null
            var tries = 0
            while (ip == null && tries < 25) {
                ip = withContext(Dispatchers.IO) { localIp() }
                if (ip == null) {
                    delay(200)
                    tries++
                }
            }
            val addr = ip ?: return@launch
            val server = withContext(Dispatchers.IO) {
                runCatching { ServerSocket(0, 1, InetAddress.getByName(addr)) }.getOrNull()
            } ?: return@launch
            fastServer = server
            val token = (1..12).map { TOKEN_CHARS.random() }.joinToString("")
            client.sendPayload(
                endpointId,
                Payload.fromBytes("FASTADDR|$addr|${server.localPort}|$token".toByteArray()),
            )
            withContext(Dispatchers.IO) { receiveViaWifi(server, token) }
        }
    }

    private fun receiveViaWifi(server: ServerSocket, token: String) {
        val socket = try {
            server.soTimeout = 20_000
            server.accept()
        } catch (_: Exception) {
            return
        }
        fastSocket = socket
        try {
            socket.tcpNoDelay = true
            socket.receiveBufferSize = 1 shl 20
            socket.soTimeout = 30_000
            val inp = DataInputStream(BufferedInputStream(socket.getInputStream(), 1 shl 16))
            val out = DataOutputStream(socket.getOutputStream())
            if (inp.readUTF() != token) return
            val count = inp.readInt()
            _state.update { it.copy(linkQuality = 3) }
            repeat(count) {
                val name = inp.readUTF()
                val size = inp.readLong()
                val id = -(++fastIdSeq)
                _state.update { it.copy(transfers = it.transfers + TransferItem(id, name, sending = false, total = size)) }
                var lastUi = 0L
                val uri = saver.saveFrom(name, size, inp) { done ->
                    val now = System.nanoTime()
                    if (now - lastUi > 120_000_000L) {
                        lastUi = now
                        updateItem(id) { it.copy(done = done) }
                    }
                }
                _state.update { s ->
                    s.copy(
                        transfers = s.transfers.map {
                            if (it.id == id) it.copy(done = size, total = size, finished = true, uri = uri.toString()) else it
                        },
                        received = listOf(ReceivedFile(name, uri.toString(), System.currentTimeMillis())) + s.received,
                    )
                }
            }
            out.writeInt(1)
            out.flush()
        } catch (e: Exception) {
            fail(app.getString(R.string.core_err_wifi_interrupted, e.message.orEmpty()))
        } finally {
            runCatching { socket.close() }
            runCatching { server.close() }
        }
    }

    private suspend fun sendViaWifi(addr: FastAddr): Boolean = withContext(Dispatchers.IO) {
        val files = pendingUris.mapNotNull { uri ->
            val size = runCatching {
                app.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }
            }.getOrNull() ?: -1L
            if (size >= 0) Triple(uri, displayName(uri), size) else null
        }
        if (files.isEmpty() || files.size != pendingUris.size) return@withContext false

        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(addr.ip, addr.port), 3000)
        } catch (_: Exception) {
            runCatching { socket.close() }
            return@withContext false
        }
        fastSocket = socket
        try {
            socket.tcpNoDelay = true
            socket.sendBufferSize = 1 shl 20
            socket.soTimeout = 30_000
            val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 1 shl 16))
            val inp = DataInputStream(socket.getInputStream())

            val items = files.mapIndexed { i, f ->
                TransferItem(-(i + 1L), f.second, sending = true, total = f.third, uri = f.first.toString())
            }
            _state.update { it.copy(transfers = items, linkQuality = 3) }

            out.writeUTF(addr.token)
            out.writeInt(files.size)
            val buf = ByteArray(256 * 1024)
            files.forEachIndexed { i, f ->
                val id = -(i + 1L)
                val size = f.third
                out.writeUTF(f.second)
                out.writeLong(size)
                var sent = 0L
                var lastUi = 0L
                (app.contentResolver.openInputStream(f.first) ?: throw EOFException()).use { ins ->
                    while (sent < size) {
                        val n = ins.read(buf, 0, minOf(buf.size.toLong(), size - sent).toInt())
                        if (n < 0) throw EOFException()
                        out.write(buf, 0, n)
                        sent += n
                        val now = System.nanoTime()
                        if (now - lastUi > 120_000_000L) {
                            lastUi = now
                            updateItem(id) { it.copy(done = sent) }
                        }
                    }
                }
                updateItem(id) { it.copy(done = size, finished = true) }
            }
            out.flush()
            inp.readInt()

            _state.update { it.copy(stage = Stage.Done, sentCount = files.size) }
            val endpoint = activeEndpoint
            scope.launch {
                delay(1500)
                if (endpoint != null) client.disconnectFromEndpoint(endpoint)
            }
        } catch (e: Exception) {
            fail(app.getString(R.string.core_err_wifi_interrupted, e.message.orEmpty()))
        } finally {
            runCatching { socket.close() }
            fastSocket = null
        }
        true
    }

    private fun localIp(): String? {
        val all = try {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
        fun v4(nif: NetworkInterface): String? =
            nif.inetAddresses.toList()
                .filterIsInstance<Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
                ?.hostAddress

        val up = all.filter { it.isUp && !it.isLoopback }
        val wifiIf = up.firstOrNull { n ->
            val name = n.name
            (name.startsWith("wlan") || name.startsWith("swlan") || name.startsWith("ap") || name.startsWith("p2p")) &&
                v4(n) != null
        }
        return (wifiIf ?: up.firstOrNull { v4(it) != null })?.let { v4(it) }
    }

    private fun closeFast() {
        fastJob?.cancel()
        fastJob = null
        runCatching { fastServer?.close() }
        fastServer = null
        runCatching { fastSocket?.close() }
        fastSocket = null
    }

    // ---------- Nearby (yedek) yolu ----------

    private suspend fun awaitFastLink() {
        var waited = 0
        while (_state.value.linkQuality < 3 && waited < 8000) {
            delay(200)
            waited += 200
        }
    }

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
                fail(app.getString(R.string.core_err_file_open_failed, e.message.orEmpty()))
            }
        }
        outgoingTotal = outgoing.size
        _state.update { it.copy(transfers = items) }
        if (outgoing.isEmpty()) fail(app.getString(R.string.core_err_no_files_to_send))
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
                .onFailure { fail(app.getString(R.string.core_err_save_failed, it.message.orEmpty())) }
        }
    }

    private fun displayName(uri: Uri): String =
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            ?: uri.lastPathSegment
            ?: app.getString(R.string.core_default_file_name)

    private fun fail(message: String?) {
        if (System.currentTimeMillis() - cancelAt < 2500) return
        setError(message ?: app.getString(R.string.core_err_unknown))
    }

    private companion object {
        const val SERVICE_ID = "com.kshare.v1"
        const val TOKEN_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789"
        const val TYPE_TAG = "~k:"
        const val CANCEL_MSG = "KSHARE_CANCEL"
        const val DISCOVERY_REFRESH_MS = 4_000L
        const val PEER_STALE_MS = 6_500L
        const val ERROR_DISPLAY_MS = 5_000L
        val STRATEGY: Strategy = Strategy.P2P_POINT_TO_POINT
    }
}
