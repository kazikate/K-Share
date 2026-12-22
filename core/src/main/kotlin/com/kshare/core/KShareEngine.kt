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
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.KeyAgreement
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private data class FastAddr(
    val ip: String,
    val port: Int,
    val token: String,
    val isV2: Boolean = false,
    val maxStreams: Int = 1,
    val aesKey: SecretKeySpec? = null,
    val supportsResume: Boolean = false,
)

private data class QueuedFile(
    val id: Long,
    val uri: Uri,
    val name: String,
    val size: Long,
)

private data class NearbyPeerInfo(
    val endpointId: String,
    val name: String,
    val isWatch: Boolean,
)

private class ItemCancelledException : Exception()

/**
 * Quick Share tarzı aktarım motoru.
 * Cihaz keşfi Google Nearby Connections, yerel ağ (mDNS + UDP Broadcast) ve WebRTC P2P (tarayıcılar)
 * üzerinden paralel yapılır.
 */
class KShareEngine(context: Context, deviceName: String) {

    var deviceName: String = deviceName
        set(value) {
            field = value
            if (webRtcTouched) webRtcEngine.updateDeviceName(value)
        }

    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("kshare", 0)
    private var nearbyTouched = false
    private val client: ConnectionsClient by lazy {
        nearbyTouched = true
        Nearby.getConnectionsClient(app)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val saver = FileSaver(app)
    private val resumeStore = ResumeStore(app)
    private val wifi = WifiKeeper(app)
    private val secureRandom: SecureRandom by lazy { SecureRandom() }

    private val myType: String =
        if (app.packageManager.hasSystemFeature(PackageManager.FEATURE_WATCH)) "W" else "P"

    /** Paralel aktarım tercihi (saatte daima 1 akış kullanılır). */
    @Volatile var parallelEnabled: Boolean = true

    /** Kurulum başına sabit kriptografik cihaz kimliği. */
    private val myUid: String = prefs.getString("uid", null)?.takeIf { it.isNotBlank() }
        ?: UUID.randomUUID().toString().replace("-", "").take(12).also {
            prefs.edit().putString("uid", it).apply()
        }

    private val myDeviceId: String get() = "$myType:$myUid"

    private val lanDiscovery by lazy {
        LanDiscovery(
            context = app,
            myDeviceId = myDeviceId,
            onPeerFound = { peer -> scope.launch { onLanPeerFound(peer) } },
            onPeerLost = { deviceId -> scope.launch { onLanPeerLost(deviceId) } },
        )
    }
    private var lanTouched = false

    private var webRtcTouched = false
    @Volatile private var webSessionActive = false
    private val webPeers = HashMap<String, WebP2pPeer>()

    private val webRtcEngine by lazy {
        WebRtcP2pEngine(
            context = app,
            saver = saver,
            cb = object : WebRtcP2pCallbacks {
                override fun onPeersChanged(peers: List<WebP2pPeer>) {
                    scope.launch { onWebPeersChanged(peers) }
                }

                override fun onIncomingOffer(offer: WebP2pIncomingOffer) {
                    scope.launch { onWebIncomingOffer(offer) }
                }

                override fun onTransferStarted(sending: Boolean) {
                    scope.launch { onWebTransferStarted(sending) }
                }

                override fun onTransferItemAdded(item: TransferItem) {
                    scope.launch {
                        _state.update { s ->
                            if (s.transfers.any { it.id == item.id }) s
                            else s.copy(transfers = s.transfers + item)
                        }
                    }
                }

                override fun onTransferItemProgress(id: Long, done: Long, total: Long) {
                    scope.launch {
                        updateItem(id) { it.copy(done = done, total = if (total > 0) total else it.total) }
                    }
                }

                override fun onTransferItemCompleted(id: Long, name: String, size: Long, uri: String?, sending: Boolean) {
                    scope.launch {
                        _state.update { s ->
                            val updatedTransfers = s.transfers.map {
                                if (it.id == id) it.copy(done = size, total = size, finished = true, uri = uri) else it
                            }
                            val updatedReceived = if (!sending && uri != null) {
                                listOf(ReceivedFile(name, uri, System.currentTimeMillis())) + s.received
                            } else {
                                s.received
                            }
                            s.copy(transfers = updatedTransfers, received = updatedReceived)
                        }
                    }
                }

                override fun onTransferAllSent(count: Int) {
                    scope.launch {
                        webSessionActive = false
                        _state.update { it.copy(stage = Stage.Done, sentCount = count, paused = false) }
                    }
                }

                override fun onTransferEnded(remoteCancel: Boolean, error: String?) {
                    scope.launch {
                        val wasSending = sending
                        val wasReceiving = receiving
                        webSessionActive = false
                        val msg = if (remoteCancel) app.getString(R.string.core_err_remote_canceled) else error
                        when {
                            wasSending -> recoverDiscovery(msg)
                            wasReceiving -> {
                                if (msg != null) fail(msg)
                                recoverReceiving(startGen, preserveError = true)
                            }
                        }
                    }
                }
            },
        )
    }

    private val _state = MutableStateFlow(ShareState())
    val state: StateFlow<ShareState> = _state.asStateFlow()

    @Volatile private var sending = false
    @Volatile private var receiving = false
    @Volatile private var transferPaused = false
    private var pendingUris: List<Uri> = emptyList()
    private var activeEndpoint: String? = null
    private var outgoingTotal = 0
    private val names = HashMap<Long, String>()
    private val incomingFiles = HashMap<Long, Payload>()
    private val outgoing = HashSet<Long>()

    // Nearby + LAN + WebRTC birleşik cihaz tablosu (anahtar: deviceId)
    private val peerOrder = LinkedHashSet<String>()
    private val nearbyPeers = HashMap<String, NearbyPeerInfo>()
    private val endpointToDeviceId = HashMap<String, String>()
    private val peerLastSeen = HashMap<String, Long>()
    private val lanPeers = HashMap<String, LanPeer>()

    private var startJob: Job? = null
    @Volatile private var fastActive = false
    private val savingCount = AtomicInteger(0)
    @Volatile private var deferredDisconnect: String? = null
    @Volatile private var startGen = 0
    private var discoveryRefreshJob: Job? = null
    private var errorClearJob: Job? = null
    private var pendingRetryJob: Job? = null
    private var retryPeerDeferred: CompletableDeferred<String>? = null
    private var retryTargetKey: String? = null
    private var retryOldPeerId: String? = null

    // Kriptografik güvenilir cihaz doğrulama durumu (Nearby)
    private val pendingAuthDigits = HashMap<String, String>()
    private val pendingPeerKeys = HashMap<String, String>()
    private val pendingPeerNames = HashMap<String, String>()
    private var activeAuthDigits: String = ""
    private var activePeerKey: String? = null
    private var activePeerName: String? = null
    @Volatile private var awaitingAuth = false
    private var activeAuthNonce: String? = null
    private var activePinnedPubKey: String? = null
    private var authTimeoutJob: Job? = null
    private var outgoingAuthGate: CompletableDeferred<Boolean>? = null

    // Doğrudan LAN kontrol kanalı (mDNS/UDP -> TCP ECDH el sıkışması + heartbeat)
    private var lanServerJob: Job? = null
    @Volatile private var lanControlServer: ServerSocket? = null
    private var lanSessionJob: Job? = null
    private var lanPingJob: Job? = null
    @Volatile private var lanControlSocket: Socket? = null
    @Volatile private var lanControlOut: DataOutputStream? = null
    private val lanControlWriteLock = Any()
    @Volatile private var lanSessionActive = false
    private var lanAcceptDeferred: CompletableDeferred<Boolean>? = null
    private var lanSessionSeq = 0L

    // Wi-Fi (doğrudan şifreli paralel TCP) veri yolu
    private var fastAddr: CompletableDeferred<FastAddr>? = null
    private var fastJob: Job? = null
    @Volatile private var fastServer: ServerSocket? = null
    @Volatile private var fastDone = false
    private val fastSockets = ConcurrentHashMap.newKeySet<Socket>()
    private val activeItemSockets = ConcurrentHashMap<Long, Socket>()
    private val cancelledItems = ConcurrentHashMap.newKeySet<Long>()
    private var fastIdSeq = 0L

    @Volatile private var cancelAt = 0L
    @Volatile private var lastItemCancelAt = 0L

    private fun secureToken(length: Int): String = buildString(length) {
        repeat(length) {
            append(TOKEN_CHARS[secureRandom.nextInt(TOKEN_CHARS.length)])
        }
    }

    private fun randomNonceBase64(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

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

    private fun publishPeers() {
        val merged = peerOrder.mapNotNull { devId ->
            val lan = lanPeers[devId]
            val nb = nearbyPeers[devId]
            val web = webPeers[devId]
            when {
                lan != null -> Peer(devId, lan.name, lan.isWatch)
                nb != null -> Peer(devId, nb.name, nb.isWatch)
                web != null -> Peer(devId, web.name, isWatch = false)
                else -> null
            }
        }
        _state.update { s -> s.copy(peers = merged) }
    }

    private fun onLanPeerFound(peer: LanPeer) {
        if (!sending) return
        lanPeers[peer.deviceId] = peer
        peerOrder.add(peer.deviceId)
        if (_state.value.stage == Stage.Discovering || _state.value.stage == Stage.Idle) {
            if (_state.value.stage == Stage.Idle) {
                _state.update { it.copy(stage = Stage.Discovering) }
            }
            publishPeers()
        }
    }

    private fun onLanPeerLost(deviceId: String) {
        lanPeers.remove(deviceId)
        if (deviceId !in nearbyPeers && deviceId !in webPeers) {
            peerOrder.remove(deviceId)
        }
        if (_state.value.stage == Stage.Discovering) {
            publishPeers()
        }
    }

    private fun onWebPeersChanged(list: List<WebP2pPeer>) {
        val nextKeys = HashSet<String>()
        val nextMap = HashMap<String, WebP2pPeer>()
        for (p in list) {
            val key = "$WEB_PEER_PREFIX${p.peerId}"
            nextKeys.add(key)
            nextMap[key] = p
        }
        val removedKeys = webPeers.keys.filter { it !in nextKeys }
        removedKeys.forEach { key ->
            webPeers.remove(key)
            if (key !in lanPeers && key !in nearbyPeers) {
                peerOrder.remove(key)
            }
        }
        nextMap.forEach { (key, p) ->
            webPeers[key] = p
            peerOrder.add(key)
        }
        if (sending && (_state.value.stage == Stage.Discovering || _state.value.stage == Stage.Idle)) {
            if (_state.value.stage == Stage.Idle && nextMap.isNotEmpty()) {
                _state.update { it.copy(stage = Stage.Discovering) }
            }
            publishPeers()
        }
    }

    private fun onWebIncomingOffer(offer: WebP2pIncomingOffer) {
        if (!receiving || lanSessionActive || activeEndpoint != null || webSessionActive || _state.value.incoming != null) {
            webRtcEngine.respondIncoming(offer.transferId, accept = false)
            return
        }
        _state.update {
            it.copy(
                incoming = IncomingRequest(
                    endpointId = "$WEB_ENDPOINT_PREFIX${offer.transferId}",
                    name = offer.senderName,
                    code = offer.code,
                    deviceId = "$WEB_PEER_PREFIX${offer.peerId}",
                ),
            )
        }
    }

    private fun onWebTransferStarted(isSending: Boolean) {
        webSessionActive = true
        discoveryRefreshJob?.cancel()
        discoveryRefreshJob = null
        if (nearbyTouched) {
            client.stopDiscovery()
            client.stopAdvertising()
        }
        if (lanTouched) lanDiscovery.stopAll()
        transferPaused = false
        _state.update {
            it.copy(
                stage = Stage.Transferring,
                incoming = null,
                outgoingCode = null,
                peers = emptyList(),
                error = null,
                linkQuality = 3,
                paused = false,
                transfers = emptyList(),
            )
        }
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

    private fun clearAuthState() {
        authTimeoutJob?.cancel()
        authTimeoutJob = null
        awaitingAuth = false
        activeAuthNonce = null
        activePinnedPubKey = null
        outgoingAuthGate?.complete(false)
        outgoingAuthGate = null
        activeAuthDigits = ""
        activePeerKey = null
        activePeerName = null
    }

    private fun describeNearbyError(e: Exception): String {
        val m = e.message.orEmpty()
        return if ("8007" in m || "STATUS_RADIO_ERROR" in m) {
            app.getString(R.string.core_err_radio)
        } else {
            m.ifBlank { app.getString(R.string.core_err_unknown) }
        }
    }

    private fun isRetryableRadioError(e: Exception): Boolean {
        val m = e.message.orEmpty()
        return "8007" in m ||
            "STATUS_RADIO_ERROR" in m ||
            "8001" in m ||
            "8002" in m ||
            "STATUS_ALREADY_" in m
    }

    private fun sendControlMessage(msg: String) {
        val lanOut = lanControlOut
        if (lanSessionActive && lanOut != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    synchronized(lanControlWriteLock) {
                        lanOut.writeUTF(msg)
                        lanOut.flush()
                    }
                }
            }
            return
        }
        activeEndpoint?.let { ep ->
            runCatching { client.sendPayload(ep, Payload.fromBytes(msg.toByteArray())) }
        }
    }

    private fun recoverDiscovery(errorMsg: String? = null) {
        if (!sending) return
        val savedError = errorMsg
        startDiscovery()
        if (savedError != null && System.currentTimeMillis() - cancelAt >= 2500L) {
            setError(savedError)
        }
    }

    private fun recoverReceiving(gen: Int, endpointToDisconnect: String? = null, preserveError: Boolean = true) {
        scope.launch {
            delay(DISCONNECT_SETTLE_MS)
            var waited = 0L
            while (savingCount.get() > 0 && waited < SAVE_WAIT_MAX_MS) {
                delay(200)
                waited += 200
            }
            if (!receiving || gen != startGen) return@launch
            val savedError = if (preserveError) _state.value.error else null
            if (endpointToDisconnect != null && nearbyTouched) {
                runCatching { client.disconnectFromEndpoint(endpointToDisconnect) }
            }
            startReceiving()
            if (savedError != null) setError(savedError)
        }
    }

    // ---------- genel API ----------

    fun clearTransfers() {
        errorClearJob?.cancel()
        errorClearJob = null
        transferPaused = false
        _state.update { it.copy(transfers = emptyList(), error = null, paused = false) }
    }

    fun pauseTransfer() {
        if (_state.value.stage != Stage.Transferring || transferPaused || webSessionActive) return
        transferPaused = true
        _state.update { it.copy(paused = true) }
        sendControlMessage(PAUSE_MSG)
    }

    fun resumeTransfer() {
        if (_state.value.stage != Stage.Transferring || !transferPaused) return
        transferPaused = false
        _state.update { it.copy(paused = false) }
        sendControlMessage(RESUME_MSG)
    }

    fun togglePause() {
        if (transferPaused) resumeTransfer() else pauseTransfer()
    }

    private fun onRemotePause() {
        if (_state.value.stage != Stage.Transferring) return
        transferPaused = true
        _state.update { it.copy(paused = true) }
    }

    private fun onRemoteResume() {
        if (_state.value.stage != Stage.Transferring) return
        transferPaused = false
        _state.update { it.copy(paused = false) }
    }

    fun startReceiving() {
        reset()
        receiving = true
        wifi.start()
        scope.launch(Dispatchers.IO) { resumeStore.cleanupExpired() }
        val gen = startGen
        startLanControlServer(gen)
        webRtcTouched = true
        webRtcEngine.start(deviceName, acceptIncoming = true)
        startAdvertisingWithRetry(attempt = 0, gen = gen)
    }

    private fun startAdvertisingWithRetry(attempt: Int, gen: Int) {
        startJob?.cancel()
        startJob = scope.launch {
            val waitMs = when (attempt) {
                0 -> RADIO_SETTLE_MS
                1 -> 800L
                2 -> 1_600L
                else -> 2_500L
            }
            delay(waitMs)
            if (!receiving || gen != startGen) return@launch
            val options = AdvertisingOptions.Builder()
                .setStrategy(STRATEGY)
                .setConnectionType(ConnectionType.NON_DISRUPTIVE)
                .build()
            client.startAdvertising(advName(), SERVICE_ID, connectionCallback, options)
                .addOnSuccessListener {
                    if (!receiving || gen != startGen) return@addOnSuccessListener
                    _state.update { s -> if (s.stage == Stage.Idle) s.copy(stage = Stage.Advertising) else s }
                }
                .addOnFailureListener { e ->
                    if (!receiving || gen != startGen) return@addOnFailureListener
                    if (isRetryableRadioError(e) && attempt < MAX_RADIO_RETRIES) {
                        client.stopAdvertising()
                        startAdvertisingWithRetry(attempt + 1, gen)
                    } else if (lanControlServer == null) {
                        fail(describeNearbyError(e))
                    }
                }
        }
    }

    fun startDiscovery() {
        reset()
        sending = true
        wifi.start()
        val gen = startGen
        lanTouched = true
        lanDiscovery.startDiscovery()
        webRtcTouched = true
        webRtcEngine.start(deviceName, acceptIncoming = false)
        startDiscoveryWithRetry(attempt = 0, gen = gen)
    }

    private fun startDiscoveryWithRetry(attempt: Int, gen: Int) {
        startJob?.cancel()
        startJob = scope.launch {
            val waitMs = when (attempt) {
                0 -> RADIO_SETTLE_MS
                1 -> 800L
                2 -> 1_600L
                else -> 2_500L
            }
            delay(waitMs)
            if (!sending || gen != startGen) return@launch
            val options = DiscoveryOptions.Builder().setStrategy(STRATEGY).build()
            client.startDiscovery(SERVICE_ID, discoveryCallback, options)
                .addOnSuccessListener {
                    if (!sending || gen != startGen) return@addOnSuccessListener
                    _state.update { s -> if (s.stage == Stage.Idle) s.copy(stage = Stage.Discovering) else s }
                    startDiscoveryRefresh()
                }
                .addOnFailureListener { e ->
                    if (!sending || gen != startGen) return@addOnFailureListener
                    if (isRetryableRadioError(e) && attempt < MAX_RADIO_RETRIES) {
                        client.stopDiscovery()
                        startDiscoveryWithRetry(attempt + 1, gen)
                    } else if (lanPeers.isEmpty() && webPeers.isEmpty()) {
                        fail(describeNearbyError(e))
                    } else {
                        _state.update { s -> if (s.stage == Stage.Idle) s.copy(stage = Stage.Discovering) else s }
                    }
                }
        }
    }

    private fun startDiscoveryRefresh() {
        discoveryRefreshJob?.cancel()
        discoveryRefreshJob = scope.launch {
            while (sending) {
                delay(DISCOVERY_REFRESH_MS)
                if (!sending || _state.value.stage != Stage.Discovering) break
                if (nearbyPeers.isEmpty()) continue

                val now = System.currentTimeMillis()
                val expiredKeys = nearbyPeers.keys
                    .filter { key -> now - (peerLastSeen[key] ?: 0L) > PEER_STALE_MS }
                if (expiredKeys.isNotEmpty()) {
                    expiredKeys.forEach { key ->
                        val removed = nearbyPeers.remove(key)
                        if (removed != null) endpointToDeviceId.remove(removed.endpointId)
                        peerLastSeen.remove(key)
                        if (key !in lanPeers && key !in webPeers) peerOrder.remove(key)
                    }
                    publishPeers()
                }
            }
        }
    }

    fun sendTo(peerId: String, uris: List<Uri>) {
        if (uris.isEmpty()) return
        discoveryRefreshJob?.cancel()
        errorClearJob?.cancel()
        clearRetry()
        cancelledItems.clear()
        lastItemCancelAt = 0L
        transferPaused = false
        pendingUris = uris
        fastAddr = CompletableDeferred()
        _state.update {
            it.copy(
                stage = Stage.Connecting,
                outgoingCode = null,
                transfers = emptyList(),
                error = null,
                paused = false,
            )
        }

        val lanPeer = lanPeers[peerId]
        val nearbyInfo = nearbyPeers[peerId]
        val webPeer = webPeers[peerId]

        when {
            lanPeer != null -> connectViaLan(lanPeer, fallbackNearbyId = nearbyInfo?.endpointId)
            nearbyInfo != null -> requestPeerConnection(nearbyInfo.endpointId, peerId, allowRetry = true)
            webPeer != null -> webRtcEngine.sendFiles(webPeer.peerId, uris)
            else -> recoverDiscovery(app.getString(R.string.core_err_connection_failed))
        }
    }

    private fun requestPeerConnection(
        endpointId: String,
        targetKey: String?,
        allowRetry: Boolean,
        radioAttempt: Int = 0,
    ) {
        val options = ConnectionOptions.Builder()
            .setConnectionType(ConnectionType.NON_DISRUPTIVE)
            .build()
        client.requestConnection(advName(), endpointId, connectionCallback, options)
            .addOnFailureListener { e ->
                val isUnknown = e.message?.contains("8011") == true ||
                    e.message?.contains("STATUS_ENDPOINT_UNKNOWN") == true
                if (!isUnknown && isRetryableRadioError(e) && radioAttempt < MAX_RADIO_RETRIES &&
                    sending && _state.value.stage == Stage.Connecting
                ) {
                    pendingRetryJob?.cancel()
                    pendingRetryJob = scope.launch {
                        delay(RADIO_RETRY_BACKOFF_MS * (radioAttempt + 1))
                        if (sending && _state.value.stage == Stage.Connecting) {
                            requestPeerConnection(endpointId, targetKey, allowRetry, radioAttempt + 1)
                        }
                    }
                } else if (allowRetry && isUnknown && sending && _state.value.stage == Stage.Connecting) {
                    retryUnknownEndpoint(endpointId, targetKey)
                } else {
                    recoverDiscovery(
                        if (isUnknown) app.getString(R.string.core_err_connection_failed) else describeNearbyError(e),
                    )
                }
            }
    }

    private fun retryUnknownEndpoint(oldEndpointId: String, targetKey: String?) {
        clearRetry()
        pendingRetryJob = scope.launch {
            val freshExisting = targetKey?.let { key ->
                nearbyPeers[key]?.endpointId?.takeIf { it != oldEndpointId }
            }
            if (freshExisting != null && sending && _state.value.stage == Stage.Connecting) {
                requestPeerConnection(freshExisting, targetKey, allowRetry = false)
                return@launch
            }

            val deferred = CompletableDeferred<String>()
            retryPeerDeferred = deferred
            retryTargetKey = targetKey
            retryOldPeerId = oldEndpointId

            val options = DiscoveryOptions.Builder().setStrategy(STRATEGY).build()
            client.stopDiscovery()
            delay(RADIO_REFRESH_GAP_MS)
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
                recoverDiscovery(app.getString(R.string.core_err_connection_failed))
            }
        }
    }

    fun confirmOutgoing() {
        // Gönderici tarafında manuel onay kaldırıldı; ViewModel uyumluluğu için korunur.
    }

    fun declineOutgoing() {
        cancelTransfer()
    }

    fun accept() {
        val req = _state.value.incoming ?: return
        _state.update { it.copy(incoming = null) }
        if (req.endpointId.startsWith(WEB_ENDPOINT_PREFIX)) {
            webRtcEngine.respondIncoming(req.endpointId.removePrefix(WEB_ENDPOINT_PREFIX), accept = true)
            return
        }
        if (req.endpointId.startsWith(LAN_ENDPOINT_PREFIX)) {
            lanAcceptDeferred?.complete(true)
            return
        }
        client.acceptConnection(req.endpointId, payloadCallback)
    }

    fun decline() {
        val req = _state.value.incoming ?: return
        _state.update { it.copy(incoming = null) }
        if (req.endpointId.startsWith(WEB_ENDPOINT_PREFIX)) {
            webRtcEngine.respondIncoming(req.endpointId.removePrefix(WEB_ENDPOINT_PREFIX), accept = false)
            return
        }
        if (req.endpointId.startsWith(LAN_ENDPOINT_PREFIX)) {
            lanAcceptDeferred?.complete(false)
            return
        }
        pendingAuthDigits.remove(req.endpointId)
        pendingPeerKeys.remove(req.endpointId)
        pendingPeerNames.remove(req.endpointId)
        client.rejectConnection(req.endpointId)
    }

    fun cancelItem(id: Long) {
        val existing = _state.value.transfers.firstOrNull { it.id == id } ?: return
        if (existing.finished) return
        if (webSessionActive) {
            cancelTransfer()
            return
        }
        lastItemCancelAt = System.currentTimeMillis()
        cancelledItems.add(id)
        _state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == id }) }

        sendControlMessage("$CANCEL_ITEM_PREFIX$id")

        if (id in outgoing) {
            runCatching { client.cancelPayload(id) }
            outgoing.remove(id)
            outgoingTotal = (outgoingTotal - 1).coerceAtLeast(0)
            if (outgoing.isEmpty()) {
                val doneCount = _state.value.transfers.count { it.finished }
                if (doneCount > 0) {
                    _state.update { it.copy(stage = Stage.Done, sentCount = doneCount, paused = false) }
                    val ep = activeEndpoint
                    scope.launch {
                        delay(1500)
                        if (ep != null) client.disconnectFromEndpoint(ep)
                    }
                } else {
                    cancelTransfer()
                }
            }
            return
        }

        if (id in incomingFiles) {
            runCatching { client.cancelPayload(id) }
            incomingFiles.remove(id)
            names.remove(id)
            return
        }

        val sockToClose = activeItemSockets.remove(id)
        if (sockToClose != null) {
            scope.launch(Dispatchers.IO) {
                delay(180)
                runCatching { sockToClose.close() }
            }
        }

        if (sending && _state.value.transfers.isEmpty() && _state.value.stage == Stage.Transferring) {
            cancelTransfer()
        }
    }

    private fun onRemoteCancelItem(id: Long) {
        lastItemCancelAt = System.currentTimeMillis()
        cancelledItems.add(id)
        _state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == id }) }
        if (id in outgoing) {
            runCatching { client.cancelPayload(id) }
            outgoing.remove(id)
            outgoingTotal = (outgoingTotal - 1).coerceAtLeast(0)
        }
        if (id in incomingFiles) {
            runCatching { client.cancelPayload(id) }
            incomingFiles.remove(id)
            names.remove(id)
        }
        val sockToClose = activeItemSockets.remove(id)
        if (sockToClose != null) {
            scope.launch(Dispatchers.IO) {
                delay(150)
                runCatching { sockToClose.close() }
            }
        }
    }

    fun cancelTransfer() {
        val ep = activeEndpoint
        if (webSessionActive && webRtcTouched) {
            webRtcEngine.cancelActiveTransfer()
            webSessionActive = false
        } else {
            sendControlMessage(CANCEL_MSG)
        }
        endTransfer(ep, remote = false)
    }

    private fun onRemoteCancel() {
        endTransfer(activeEndpoint, remote = true)
    }

    private fun endTransfer(endpoint: String?, remote: Boolean) {
        cancelAt = System.currentTimeMillis()
        transferPaused = false
        val wasSending = sending
        if (nearbyTouched) {
            runCatching { outgoing.toList().forEach { client.cancelPayload(it) } }
            runCatching { incomingFiles.keys.toList().forEach { client.cancelPayload(it) } }
        }
        if (webSessionActive && webRtcTouched) {
            webRtcEngine.cancelActiveTransfer()
            webSessionActive = false
        }
        closeFast()
        closeLanSession()
        clearAuthState()
        startJob?.cancel()
        startJob = null
        discoveryRefreshJob?.cancel()
        discoveryRefreshJob = null
        clearRetry()
        fastAddr = null
        names.clear()
        incomingFiles.clear()
        outgoing.clear()
        cancelledItems.clear()
        outgoingTotal = 0
        activeEndpoint = null
        clearTransfers()
        _state.update {
            it.copy(
                stage = Stage.Idle,
                incoming = null,
                outgoingCode = null,
                linkQuality = 0,
                error = null,
                paused = false,
            )
        }
        scope.launch {
            if (!remote) delay(350)
            if (endpoint != null && nearbyTouched) runCatching { client.disconnectFromEndpoint(endpoint) }
            if (wasSending) startDiscovery() else startReceiving()
            if (remote) setError(app.getString(R.string.core_err_remote_canceled))
        }
    }

    fun stopAll() {
        reset()
        wifi.stop()
    }

    private fun reset() {
        startGen++
        deferredDisconnect = null
        transferPaused = false
        startJob?.cancel()
        startJob = null
        discoveryRefreshJob?.cancel()
        discoveryRefreshJob = null
        errorClearJob?.cancel()
        errorClearJob = null
        clearRetry()
        clearAuthState()
        closeFast()
        closeLanServer()
        closeLanSession()
        if (lanTouched) {
            lanDiscovery.stopAll()
        }
        if (webRtcTouched) {
            webRtcEngine.stop()
        }
        webSessionActive = false
        webPeers.clear()
        fastAddr = null
        if (nearbyTouched) {
            client.stopAdvertising()
            client.stopDiscovery()
            client.stopAllEndpoints()
        }
        sending = false
        receiving = false
        names.clear()
        incomingFiles.clear()
        outgoing.clear()
        cancelledItems.clear()
        peerOrder.clear()
        nearbyPeers.clear()
        endpointToDeviceId.clear()
        peerLastSeen.clear()
        lanPeers.clear()
        pendingAuthDigits.clear()
        pendingPeerKeys.clear()
        pendingPeerNames.clear()
        outgoingTotal = 0
        activeEndpoint = null
        _state.update { ShareState(received = it.received, transfers = it.transfers) }
    }

    // ---------- Doğrudan LAN (mDNS + UDP + ECDH kontrol kanalı) ----------

    private fun generateEphemeralEcKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        return kpg.generateKeyPair()
    }

    private fun deriveLanSecrets(myPair: KeyPair, peerPubBase64: String): Pair<SecretKeySpec, String> {
        val peerBytes = Base64.getDecoder().decode(peerPubBase64)
        val peerPub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(peerBytes))
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(myPair.private)
        ka.doPhase(peerPub, true)
        val shared = ka.generateSecret()

        val mdKey = MessageDigest.getInstance("SHA-256").apply {
            update("KSHARE_LAN_KEY|".toByteArray(StandardCharsets.UTF_8))
            update(shared)
        }.digest()

        val mdCode = MessageDigest.getInstance("SHA-256").apply {
            update("KSHARE_LAN_CODE|".toByteArray(StandardCharsets.UTF_8))
            update(shared)
        }.digest()
        val rawInt = ((mdCode[0].toInt() and 0x7F) shl 24) or
            ((mdCode[1].toInt() and 0xFF) shl 16) or
            ((mdCode[2].toInt() and 0xFF) shl 8) or
            (mdCode[3].toInt() and 0xFF)
        val digits = String.format(Locale.US, "%04d", rawInt % 10_000)

        return SecretKeySpec(mdKey, "AES") to digits
    }

    private fun startLanControlServer(gen: Int) {
        closeLanServer()
        lanServerJob = scope.launch {
            var ip: String? = null
            var tries = 0
            while (ip == null && tries < 15 && receiving && gen == startGen) {
                ip = withContext(Dispatchers.IO) { localIp() }
                if (ip == null) {
                    delay(300)
                    tries++
                }
            }
            val bindIp = ip ?: return@launch
            if (!receiving || gen != startGen) return@launch

            val server = withContext(Dispatchers.IO) {
                runCatching { ServerSocket(0, 8, InetAddress.getByName(bindIp)) }.getOrNull()
            } ?: return@launch
            if (!receiving || gen != startGen) {
                runCatching { server.close() }
                return@launch
            }

            lanControlServer = server
            lanTouched = true
            lanDiscovery.startAdvertising(deviceName, server.localPort)
            _state.update { s -> if (s.stage == Stage.Idle) s.copy(stage = Stage.Advertising) else s }

            withContext(Dispatchers.IO) {
                while (!server.isClosed && receiving && gen == startGen) {
                    val sock = try {
                        server.accept()
                    } catch (_: Exception) {
                        break
                    }
                    if (!receiving || gen != startGen || lanSessionActive || activeEndpoint != null || webSessionActive) {
                        runCatching { sock.close() }
                        continue
                    }
                    handleIncomingLanControl(sock, gen)
                }
            }
        }
    }

    private suspend fun handleIncomingLanControl(socket: Socket, gen: Int) {
        val sessionId = ++lanSessionSeq
        lanSessionActive = true
        lanControlSocket = socket
        var startedTransfer = false
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = 15_000
            val inp = DataInputStream(BufferedInputStream(socket.getInputStream()))
            val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
            lanControlOut = out

            if (inp.readInt() != LAN_CTRL_MAGIC) return
            val peerDeviceId = inp.readUTF().trim()
            val peerName = inp.readUTF().trim().ifEmpty { "K-Share" }
            val peerEcdhPub = inp.readUTF()
            val peerIdentityPub = inp.readUTF()

            val myEcdh = generateEphemeralEcKeyPair()
            val (sessionKey, authDigits) = deriveLanSecrets(myEcdh, peerEcdhPub)
            val pinnedPubKey = TrustedKeyStore.getPublicKey(app, peerDeviceId)
            val authNonce = if (pinnedPubKey != null) randomNonceBase64() else ""

            val myEcdhPub = Base64.getEncoder().encodeToString(myEcdh.public.encoded)
            val myIdPub = DeviceIdentity.publicKeyBase64().orEmpty()
            synchronized(lanControlWriteLock) {
                out.writeUTF(myEcdhPub)
                out.writeUTF(myIdPub)
                out.writeUTF(authNonce)
                out.flush()
            }

            val peerIdSig = inp.readUTF()
            val peerAuthSig = inp.readUTF()

            if (pinnedPubKey != null) {
                val verified = DeviceIdentity.verify(
                    pinnedPubKey,
                    "KSHARE_AUTH|$authNonce|$authDigits|$peerDeviceId",
                    peerAuthSig,
                )
                if (!verified) {
                    synchronized(lanControlWriteLock) {
                        out.writeInt(LAN_STATUS_REJECT)
                        out.flush()
                    }
                    return
                }
            }

            val acceptDeferred = CompletableDeferred<Boolean>()
            lanAcceptDeferred = acceptDeferred
            withContext(Dispatchers.Main.immediate) {
                if (!receiving || gen != startGen) {
                    acceptDeferred.complete(false)
                    return@withContext
                }
                _state.update {
                    it.copy(
                        incoming = IncomingRequest(
                            endpointId = "$LAN_ENDPOINT_PREFIX$sessionId",
                            name = peerName,
                            code = authDigits,
                            deviceId = peerDeviceId,
                        ),
                    )
                }
            }

            val accepted = withTimeoutOrNull(60_000L) { acceptDeferred.await() } ?: false
            lanAcceptDeferred = null

            if (!accepted || !receiving || gen != startGen) {
                withContext(Dispatchers.Main.immediate) {
                    _state.update { it.copy(incoming = null) }
                }
                synchronized(lanControlWriteLock) {
                    out.writeInt(LAN_STATUS_REJECT)
                    out.flush()
                }
                return
            }

            val pendingTrustName = TrustedKeyStore.consumePendingTrust(peerDeviceId)
            if (pendingTrustName != null && peerIdentityPub.isNotEmpty() && peerIdSig.isNotEmpty()) {
                val ok = DeviceIdentity.verify(peerIdentityPub, "KSHARE_ID|$authDigits|$peerDeviceId", peerIdSig)
                if (ok) {
                    TrustedKeyStore.pin(app, peerDeviceId, pendingTrustName.ifBlank { peerName }, peerIdentityPub)
                }
            }

            val bindIp = localIp() ?: return
            val dataServer = runCatching { ServerSocket(0, 16, InetAddress.getByName(bindIp)) }.getOrNull() ?: return
            fastServer = dataServer
            fastDone = false
            transferPaused = false
            val token = secureToken(16)
            val advertisedStreams = if (myType == "W" || !parallelEnabled) 1 else MAX_PARALLEL_STREAMS

            withContext(Dispatchers.Main.immediate) {
                if (nearbyTouched) client.stopAdvertising()
                lanDiscovery.stopAdvertising()
                if (webRtcTouched) webRtcEngine.stop()
                cancelledItems.clear()
                lastItemCancelAt = 0L
                _state.update {
                    it.copy(
                        stage = Stage.Transferring,
                        incoming = null,
                        outgoingCode = null,
                        error = null,
                        transfers = emptyList(),
                        linkQuality = 3,
                        paused = false,
                    )
                }
            }

            synchronized(lanControlWriteLock) {
                out.writeInt(LAN_STATUS_ACCEPT)
                out.writeInt(dataServer.localPort)
                out.writeUTF(token)
                out.writeInt(advertisedStreams)
                out.flush()
            }

            startedTransfer = true
            socket.soTimeout = LAN_PING_TIMEOUT_MS
            val controlReader = scope.launch(Dispatchers.IO) { readLanControlLoop(inp) }
            lanPingJob = startLanPingLoop()
            fastActive = true
            try {
                receiveViaWifi(dataServer, token, sessionKey)
            } finally {
                fastActive = false
                lanPingJob?.cancel()
                lanPingJob = null
                controlReader.cancel()
            }
        } catch (_: Exception) {
            withContext(Dispatchers.Main.immediate) {
                _state.update { it.copy(incoming = null) }
            }
        } finally {
            lanAcceptDeferred?.complete(false)
            lanAcceptDeferred = null
            closeLanSession(expectedSocket = socket)
            if (startedTransfer && receiving && gen == startGen) {
                recoverReceiving(gen, preserveError = true)
            }
        }
    }

    private fun connectViaLan(peer: LanPeer, fallbackNearbyId: String?) {
        closeLanSession()
        lanSessionJob = scope.launch {
            val connectResult = withContext(Dispatchers.IO) {
                val sock = Socket()
                try {
                    sock.connect(InetSocketAddress(peer.host, peer.port), LAN_CONNECT_TIMEOUT_MS)
                    sock
                } catch (_: Exception) {
                    runCatching { sock.close() }
                    null
                }
            }

            if (connectResult == null) {
                lanPeers.remove(peer.deviceId)
                if (fallbackNearbyId != null && sending && _state.value.stage == Stage.Connecting) {
                    requestPeerConnection(fallbackNearbyId, peer.deviceId, allowRetry = true)
                } else if (sending) {
                    recoverDiscovery(app.getString(R.string.core_err_connection_failed))
                }
                return@launch
            }

            lanSessionActive = true
            lanControlSocket = connectResult
            var declined = false
            var handshakeOk = false
            var fastAddress: FastAddr? = null
            var controlInp: DataInputStream? = null

            try {
                withContext(Dispatchers.IO) {
                    connectResult.tcpNoDelay = true
                    connectResult.soTimeout = 65_000
                    val out = DataOutputStream(BufferedOutputStream(connectResult.getOutputStream()))
                    val inp = DataInputStream(BufferedInputStream(connectResult.getInputStream()))
                    lanControlOut = out
                    controlInp = inp

                    val myEcdh = generateEphemeralEcKeyPair()
                    val myEcdhPub = Base64.getEncoder().encodeToString(myEcdh.public.encoded)
                    val myIdPub = DeviceIdentity.publicKeyBase64().orEmpty()

                    synchronized(lanControlWriteLock) {
                        out.writeInt(LAN_CTRL_MAGIC)
                        out.writeUTF(myDeviceId)
                        out.writeUTF(deviceName)
                        out.writeUTF(myEcdhPub)
                        out.writeUTF(myIdPub)
                        out.flush()
                    }

                    val peerEcdhPub = inp.readUTF()
                    inp.readUTF()
                    val authNonce = inp.readUTF()

                    val (sessionKey, authDigits) = deriveLanSecrets(myEcdh, peerEcdhPub)
                    withContext(Dispatchers.Main.immediate) {
                        if (sending && _state.value.stage == Stage.Connecting) {
                            _state.update { it.copy(outgoingCode = authDigits) }
                        }
                    }

                    val idSig = DeviceIdentity.sign("KSHARE_ID|$authDigits|$myDeviceId").orEmpty()
                    val authSig = if (authNonce.isNotEmpty()) {
                        DeviceIdentity.sign("KSHARE_AUTH|$authNonce|$authDigits|$myDeviceId").orEmpty()
                    } else {
                        ""
                    }

                    synchronized(lanControlWriteLock) {
                        out.writeUTF(idSig)
                        out.writeUTF(authSig)
                        out.flush()
                    }

                    val status = inp.readInt()
                    if (status != LAN_STATUS_ACCEPT) {
                        declined = true
                        return@withContext
                    }

                    val dataPort = inp.readInt()
                    val dataToken = inp.readUTF()
                    val maxStreams = inp.readInt().coerceIn(1, MAX_PARALLEL_STREAMS)
                    fastAddress = FastAddr(
                        ip = peer.host,
                        port = dataPort,
                        token = dataToken,
                        isV2 = true,
                        maxStreams = maxStreams,
                        aesKey = sessionKey,
                        supportsResume = true,
                    )
                    handshakeOk = true
                }
            } catch (_: Exception) {
                handshakeOk = false
            }

            if (!handshakeOk || fastAddress == null) {
                closeLanSession(expectedSocket = connectResult)
                if (!declined && fallbackNearbyId != null && sending && _state.value.stage == Stage.Connecting) {
                    requestPeerConnection(fallbackNearbyId, peer.deviceId, allowRetry = true)
                } else if (sending) {
                    recoverDiscovery(app.getString(R.string.core_err_connection_failed))
                }
                return@launch
            }

            if (nearbyTouched) client.stopDiscovery()
            lanDiscovery.stopDiscovery()
            if (webRtcTouched) webRtcEngine.stop()
            transferPaused = false
            _state.update {
                it.copy(
                    stage = Stage.Transferring,
                    incoming = null,
                    outgoingCode = null,
                    peers = emptyList(),
                    error = null,
                    linkQuality = 3,
                    paused = false,
                )
            }

            val reader = controlInp?.let { inp ->
                connectResult.soTimeout = LAN_PING_TIMEOUT_MS
                scope.launch(Dispatchers.IO) { readLanControlLoop(inp) }
            }
            lanPingJob = startLanPingLoop()

            val ok = sendViaWifi(fastAddress!!)
            lanPingJob?.cancel()
            lanPingJob = null
            reader?.cancel()

            if (!ok && sending) {
                closeLanSession(expectedSocket = connectResult)
                if (fallbackNearbyId != null) {
                    requestPeerConnection(fallbackNearbyId, peer.deviceId, allowRetry = true)
                } else {
                    recoverDiscovery(app.getString(R.string.core_err_connection_failed))
                }
            } else {
                scope.launch {
                    delay(1500)
                    closeLanSession(expectedSocket = connectResult)
                }
            }
        }
    }

    private fun startLanPingLoop(): Job = scope.launch(Dispatchers.IO) {
        while (lanSessionActive) {
            delay(LAN_PING_INTERVAL_MS)
            val out = lanControlOut ?: break
            val ok = runCatching {
                synchronized(lanControlWriteLock) {
                    out.writeUTF(LAN_PING_MSG)
                    out.flush()
                }
                true
            }.getOrDefault(false)
            if (!ok) break
        }
    }

    private suspend fun readLanControlLoop(inp: DataInputStream) {
        try {
            while (lanSessionActive) {
                val msg = inp.readUTF()
                if (msg == LAN_PING_MSG) continue
                withContext(Dispatchers.Main.immediate) {
                    when {
                        msg == CANCEL_MSG -> onRemoteCancel()
                        msg == PAUSE_MSG -> onRemotePause()
                        msg == RESUME_MSG -> onRemoteResume()
                        msg == FAST_DONE_MSG -> {
                            fastDone = true
                            runCatching { fastServer?.close() }
                        }
                        msg.startsWith(CANCEL_ITEM_PREFIX) -> {
                            val pid = msg.removePrefix(CANCEL_ITEM_PREFIX).toLongOrNull()
                            if (pid != null) onRemoteCancelItem(pid)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            if (lanSessionActive && !fastDone && _state.value.stage == Stage.Transferring) {
                withContext(Dispatchers.Main.immediate) {
                    onLanLinkLost()
                }
            }
        }
    }

    private fun onLanLinkLost() {
        if (!lanSessionActive || fastDone) return
        fastSockets.toList().forEach { runCatching { it.close() } }
        runCatching { fastServer?.close() }
    }

    private fun closeLanServer() {
        lanServerJob?.cancel()
        lanServerJob = null
        val srv = lanControlServer
        lanControlServer = null
        runCatching { srv?.close() }
    }

    private fun closeLanSession(expectedSocket: Socket? = null) {
        if (expectedSocket != null && lanControlSocket !== expectedSocket) return
        lanSessionActive = false
        lanPingJob?.cancel()
        lanPingJob = null
        if (expectedSocket == null) {
            lanSessionJob?.cancel()
            lanSessionJob = null
        }
        lanAcceptDeferred?.complete(false)
        lanAcceptDeferred = null
        lanControlOut = null
        val sock = lanControlSocket
        lanControlSocket = null
        runCatching { sock?.close() }
    }

    // ---------- Nearby geri çağrıları ----------

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
            val (n, isWatch, key) = parseName(info.endpointName)
            val prev = nearbyPeers[key]
            if (prev != null && prev.endpointId != id) {
                endpointToDeviceId.remove(prev.endpointId)
            }
            nearbyPeers[key] = NearbyPeerInfo(id, n, isWatch)
            endpointToDeviceId[id] = key
            peerLastSeen[key] = System.currentTimeMillis()
            peerOrder.add(key)

            if (_state.value.stage == Stage.Discovering) {
                publishPeers()
            }

            val waiting = retryPeerDeferred
            if (waiting != null && !waiting.isCompleted &&
                ((retryTargetKey != null && key == retryTargetKey) || id == retryOldPeerId)
            ) {
                waiting.complete(id)
            }
        }

        override fun onEndpointLost(id: String) {
            val key = endpointToDeviceId.remove(id) ?: return
            if (nearbyPeers[key]?.endpointId == id) {
                nearbyPeers.remove(key)
                peerLastSeen.remove(key)
                if (key !in lanPeers && key !in webPeers) peerOrder.remove(key)
                if (_state.value.stage == Stage.Discovering) {
                    publishPeers()
                }
            }
        }
    }

    private val connectionCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            pendingAuthDigits[id] = info.authenticationDigits
            if (sending) {
                _state.update { it.copy(outgoingCode = info.authenticationDigits) }
                client.acceptConnection(id, payloadCallback)
            } else {
                val (n, _, key) = parseName(info.endpointName)
                pendingPeerKeys[id] = key
                pendingPeerNames[id] = n
                _state.update {
                    it.copy(
                        incoming = IncomingRequest(
                            endpointId = id,
                            name = n,
                            code = info.authenticationDigits,
                            deviceId = key,
                        ),
                    )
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
                clearAuthState()
                cancelledItems.clear()
                lastItemCancelAt = 0L
                transferPaused = false
                client.stopDiscovery()
                client.stopAdvertising()
                if (lanTouched) lanDiscovery.stopAll()
                if (webRtcTouched) webRtcEngine.stop()
                activeEndpoint = id
                activeAuthDigits = pendingAuthDigits.remove(id).orEmpty()
                activePeerKey = pendingPeerKeys.remove(id)
                activePeerName = pendingPeerNames.remove(id)
                _state.update {
                    it.copy(
                        stage = Stage.Transferring,
                        incoming = null,
                        outgoingCode = null,
                        peers = emptyList(),
                        error = null,
                        paused = false,
                        transfers = if (sending) it.transfers else emptyList(),
                    )
                }
                if (sending) {
                    val pinnedReceiverKey = activePeerKey?.let { TrustedKeyStore.getPublicKey(app, it) }
                    val authGate = if (pinnedReceiverKey != null) {
                        CompletableDeferred<Boolean>().also { outgoingAuthGate = it }
                    } else {
                        outgoingAuthGate = null
                        null
                    }
                    if (pinnedReceiverKey != null) startChallengeResponse(id, pinnedReceiverKey)
                    sendIdentityAnnouncement(id)
                    fastJob = scope.launch {
                        val addr = withTimeoutOrNull(9_000) { fastAddr?.await() }
                        val peerAuthenticated = authGate?.let {
                            withTimeoutOrNull(AUTH_TIMEOUT_MS + 2_000L) { it.await() }
                        } ?: true
                        if (!peerAuthenticated) return@launch
                        val viaWifi = addr != null && sendViaWifi(addr)
                        if (!viaWifi && sending) {
                            awaitFastLink()
                            if (sending) sendFiles(id)
                        }
                    }
                } else {
                    val peerKey = activePeerKey
                    val pinnedPubKey = peerKey?.let { TrustedKeyStore.getPublicKey(app, it) }
                    if (pinnedPubKey != null) {
                        startChallengeResponse(id, pinnedPubKey)
                    } else {
                        startFastServer(id)
                    }
                }
            } else {
                pendingAuthDigits.remove(id)
                pendingPeerKeys.remove(id)
                pendingPeerNames.remove(id)
                _state.update { it.copy(incoming = null, outgoingCode = null) }
                if (sending) {
                    recoverDiscovery(app.getString(R.string.core_err_connection_failed))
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
            if (fastActive && (sending || receiving)) {
                deferredDisconnect = id
                return
            }
            val interrupted = _state.value.stage == Stage.Transferring &&
                (outgoing.isNotEmpty() || incomingFiles.isNotEmpty())
            val errMsg = if (interrupted) app.getString(R.string.core_err_disconnected) else null
            when {
                receiving -> {
                    if (errMsg != null) fail(errMsg)
                    recoverReceiving(startGen, preserveError = true)
                }
                sending && _state.value.stage != Stage.Done -> {
                    recoverDiscovery(errMsg)
                }
            }
        }
    }

    private fun sendIdentityAnnouncement(endpointId: String) {
        val authDigits = activeAuthDigits
        scope.launch(Dispatchers.IO) {
            val pub = DeviceIdentity.publicKeyBase64() ?: return@launch
            val sig = DeviceIdentity.sign("KSHARE_ID|$authDigits|$myDeviceId") ?: return@launch
            runCatching {
                client.sendPayload(
                    endpointId,
                    Payload.fromBytes("$IDENTITY_PREFIX$pub|$sig".toByteArray()),
                )
            }
        }
    }

    private fun startChallengeResponse(endpointId: String, pinnedPubKey: String) {
        val nonce = randomNonceBase64()
        awaitingAuth = true
        activeAuthNonce = nonce
        activePinnedPubKey = pinnedPubKey
        runCatching {
            client.sendPayload(endpointId, Payload.fromBytes("$AUTH_CHALLENGE_PREFIX$nonce".toByteArray()))
        }
        authTimeoutJob?.cancel()
        authTimeoutJob = scope.launch {
            delay(AUTH_TIMEOUT_MS)
            if (awaitingAuth && activeEndpoint == endpointId) {
                rejectFailedAuth(endpointId)
            }
        }
    }

    private fun rejectFailedAuth(endpointId: String) {
        clearAuthState()
        runCatching { client.disconnectFromEndpoint(endpointId) }
        fail(app.getString(R.string.core_err_connection_failed))
        if (receiving) recoverReceiving(startGen, preserveError = true)
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(id: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> payload.asBytes()?.let { bytes ->
                    val s = String(bytes)
                    when {
                        s == CANCEL_MSG -> onRemoteCancel()
                        s == PAUSE_MSG -> onRemotePause()
                        s == RESUME_MSG -> onRemoteResume()
                        s == FAST_DONE_MSG -> {
                            fastDone = true
                            runCatching { fastServer?.close() }
                        }
                        s.startsWith(RECEIVED_ACK_PREFIX) -> {
                            val pid = s.removePrefix(RECEIVED_ACK_PREFIX).toLongOrNull()
                            if (sending && pid != null && id == activeEndpoint) onOutgoingSuccess(pid)
                        }
                        s.startsWith(CANCEL_ITEM_PREFIX) -> {
                            val pid = s.removePrefix(CANCEL_ITEM_PREFIX).toLongOrNull()
                            if (pid != null) onRemoteCancelItem(pid)
                        }
                        s.startsWith(IDENTITY_PREFIX) -> {
                            if (receiving) {
                                val parts = s.removePrefix(IDENTITY_PREFIX).split("|")
                                val pub = parts.getOrNull(0).orEmpty()
                                val sig = parts.getOrNull(1).orEmpty()
                                val peerKey = activePeerKey
                                val digits = activeAuthDigits
                                val peerName = activePeerName
                                if (peerKey != null && pub.isNotEmpty() && sig.isNotEmpty()) {
                                    scope.launch(Dispatchers.IO) {
                                        val ok = DeviceIdentity.verify(pub, "KSHARE_ID|$digits|$peerKey", sig)
                                        if (ok) {
                                            val pendingName = TrustedKeyStore.consumePendingTrust(peerKey)
                                            if (pendingName != null) {
                                                TrustedKeyStore.pin(app, peerKey, pendingName.ifBlank { peerName ?: peerKey }, pub)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        s.startsWith(AUTH_CHALLENGE_PREFIX) -> {
                            if ((sending || receiving) && id == activeEndpoint) {
                                val nonce = s.removePrefix(AUTH_CHALLENGE_PREFIX)
                                if (nonce.length in 16..128) {
                                    val digits = activeAuthDigits
                                    scope.launch(Dispatchers.IO) {
                                        val sig = DeviceIdentity.sign("KSHARE_AUTH|$nonce|$digits|$myDeviceId") ?: return@launch
                                        runCatching {
                                            client.sendPayload(id, Payload.fromBytes("$AUTH_RESPONSE_PREFIX$sig".toByteArray()))
                                        }
                                    }
                                }
                            }
                        }
                        s.startsWith(AUTH_RESPONSE_PREFIX) -> {
                            if (awaitingAuth && id == activeEndpoint) {
                                val sig = s.removePrefix(AUTH_RESPONSE_PREFIX)
                                val nonce = activeAuthNonce
                                val pub = activePinnedPubKey
                                val peerKey = activePeerKey
                                val digits = activeAuthDigits
                                scope.launch(Dispatchers.IO) {
                                    val verified = nonce != null && pub != null && peerKey != null &&
                                        DeviceIdentity.verify(pub, "KSHARE_AUTH|$nonce|$digits|$peerKey", sig)
                                    withContext(Dispatchers.Main.immediate) {
                                        if (id != activeEndpoint || !awaitingAuth) return@withContext
                                        if (verified) {
                                            authTimeoutJob?.cancel()
                                            authTimeoutJob = null
                                            awaitingAuth = false
                                            activeAuthNonce = null
                                            activePinnedPubKey = null
                                            if (receiving) {
                                                startFastServer(id)
                                            } else {
                                                outgoingAuthGate?.complete(true)
                                                outgoingAuthGate = null
                                            }
                                        } else {
                                            rejectFailedAuth(id)
                                        }
                                    }
                                }
                            }
                        }
                        s.startsWith("FASTADDR|") -> {
                            val p = s.split("|")
                            val port = p.getOrNull(2)?.toIntOrNull()
                            if (p.size >= 4 && port != null) {
                                val isV2 = p.getOrNull(4) == "V2"
                                val maxStreams = p.getOrNull(5)?.toIntOrNull()?.coerceIn(1, MAX_PARALLEL_STREAMS) ?: 1
                                val aesKey = TransferCrypto.decodeKey(p.getOrNull(6))
                                val supportsResume = p.getOrNull(7) == "R1"
                                fastAddr?.complete(FastAddr(p[1], port, p[3], isV2, maxStreams, aesKey, supportsResume))
                            }
                        }
                        else -> {
                            if (receiving && awaitingAuth) return
                            val i = s.indexOf('|')
                            val pid = if (i > 0) s.substring(0, i).toLongOrNull() else null
                            if (pid != null) {
                                val fileName = FileSaver.sanitizeFileName(s.substring(i + 1))
                                names[pid] = fileName
                                updateItem(pid) { it.copy(name = fileName) }
                            }
                        }
                    }
                }
                Payload.Type.FILE -> {
                    if (receiving && awaitingAuth) {
                        runCatching { client.cancelPayload(payload.id) }
                        return
                    }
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
            if (pid in cancelledItems) return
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

    // ---------- Wi-Fi (V3E Resumable + V2E/V2/V1 uyumlu) yolu ----------

    private fun startFastServer(endpointId: String) {
        val gen = startGen
        fastDone = false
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
                runCatching { ServerSocket(0, 16, InetAddress.getByName(addr)) }.getOrNull()
            } ?: return@launch
            fastServer = server
            val token = secureToken(16)
            val sessionKey = TransferCrypto.generateKey()
            val encodedKey = TransferCrypto.encodeKey(sessionKey)
            val advertisedStreams = if (myType == "W" || !parallelEnabled) 1 else MAX_PARALLEL_STREAMS
            client.sendPayload(
                endpointId,
                Payload.fromBytes("FASTADDR|$addr|${server.localPort}|$token|V2|$advertisedStreams|$encodedKey|R1".toByteArray()),
            )
            fastActive = true
            try {
                withContext(Dispatchers.IO) { receiveViaWifi(server, token, sessionKey) }
            } finally {
                fastActive = false
                val discId = deferredDisconnect
                deferredDisconnect = null
                if (receiving && gen == startGen && (discId != null || !fastDone)) {
                    recoverReceiving(gen, endpointToDisconnect = endpointId, preserveError = true)
                }
            }
        }
    }

    private suspend fun receiveViaWifi(
        server: ServerSocket,
        token: String,
        sessionKey: SecretKeySpec,
    ) = coroutineScope {
        val activeWorkers = AtomicInteger(0)
        val workerJobs = ArrayList<Job>()
        try {
            server.soTimeout = 15_000
            while (!server.isClosed && !fastDone && receiving) {
                val socket = try {
                    server.accept()
                } catch (_: SocketTimeoutException) {
                    if (activeWorkers.get() > 0) continue else break
                } catch (_: Exception) {
                    break
                }

                fastSockets.add(socket)
                activeWorkers.incrementAndGet()
                val job = launch(Dispatchers.IO) {
                    var currentFileId: Long? = null
                    var currentResume: ResumeSession? = null
                    var isV2Stream = false
                    try {
                        socket.tcpNoDelay = true
                        socket.receiveBufferSize = 1 shl 20
                        socket.soTimeout = DATA_READ_TIMEOUT_MS
                        val rawIn = DataInputStream(BufferedInputStream(socket.getInputStream(), 256 * 1024))
                        val rawOut = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 64 * 1024))
                        if (rawIn.readUTF() != token) return@launch

                        val header = rawIn.readInt()
                        _state.update { it.copy(linkQuality = 3) }

                        if (header == V3E_STREAM_MAGIC) {
                            receiveViaWifiV3(
                                socket = socket,
                                rawIn = rawIn,
                                rawOut = rawOut,
                                sessionKey = sessionKey,
                                onTrack = { fid, res ->
                                    currentFileId = fid
                                    currentResume = res
                                },
                            )
                            return@launch
                        }

                        isV2Stream = header == V2_STREAM_MAGIC || header == V2E_STREAM_MAGIC

                        if (!isV2Stream) {
                            repeat(header) {
                                val name = FileSaver.sanitizeFileName(rawIn.readUTF())
                                val size = rawIn.readLong()
                                val id = -(++fastIdSeq)
                                currentFileId = id
                                activeItemSockets[id] = socket
                                _state.update {
                                    it.copy(transfers = it.transfers + TransferItem(id, name, sending = false, total = size))
                                }
                                var lastUi = 0L
                                val uri = saver.saveFrom(name, size, rawIn) { done ->
                                    val now = System.nanoTime()
                                    if (now - lastUi > 120_000_000L) {
                                        lastUi = now
                                        updateItem(id) { it.copy(done = done) }
                                    }
                                }
                                activeItemSockets.remove(id)
                                currentFileId = null
                                _state.update { s ->
                                    s.copy(
                                        transfers = s.transfers.map {
                                            if (it.id == id) it.copy(done = size, total = size, finished = true, uri = uri.toString()) else it
                                        },
                                        received = listOf(ReceivedFile(name, uri.toString(), System.currentTimeMillis())) + s.received,
                                    )
                                }
                            }
                            rawOut.writeInt(1)
                            rawOut.flush()
                            fastDone = true
                            runCatching { server.close() }
                            return@launch
                        }

                        val streamIn = if (header == V2E_STREAM_MAGIC) {
                            val salt = ByteArray(TransferCrypto.SALT_BYTES)
                            rawIn.readFully(salt)
                            DataInputStream(TransferCrypto.ChunkedGcmInputStream(rawIn, sessionKey, salt))
                        } else {
                            rawIn
                        }

                        while (!fastDone && receiving) {
                            val id = streamIn.readLong()
                            if (id == 0L) break
                            val name = FileSaver.sanitizeFileName(streamIn.readUTF())
                            val size = streamIn.readLong()
                            if (id in cancelledItems) {
                                runCatching {
                                    rawOut.write(V2_CANCEL_BYTE)
                                    rawOut.flush()
                                }
                                delay(120)
                                return@launch
                            }

                            currentFileId = id
                            activeItemSockets[id] = socket
                            _state.update { s ->
                                if (s.transfers.any { it.id == id }) s
                                else s.copy(transfers = s.transfers + TransferItem(id, name, sending = false, total = size))
                            }
                            var lastUi = 0L
                            val uri = saver.saveFrom(name, size, streamIn) { done ->
                                val now = System.nanoTime()
                                if (now - lastUi > 120_000_000L) {
                                    lastUi = now
                                    updateItem(id) { it.copy(done = done) }
                                }
                            }
                            activeItemSockets.remove(id)
                            currentFileId = null

                            if (id !in cancelledItems) {
                                _state.update { s ->
                                    s.copy(
                                        transfers = s.transfers.map {
                                            if (it.id == id) it.copy(done = size, total = size, finished = true, uri = uri.toString()) else it
                                        },
                                        received = listOf(ReceivedFile(name, uri.toString(), System.currentTimeMillis())) + s.received,
                                    )
                                }
                            }
                        }
                        rawOut.writeInt(V2_ACK_OK)
                        rawOut.flush()
                    } catch (e: Exception) {
                        val cid = currentFileId
                        val res = currentResume
                        val explicitItemCancel = cid != null && cid in cancelledItems
                        if (explicitItemCancel) {
                            if (res != null) resumeStore.discard(res)
                            _state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == cid }) }
                        } else {
                            if (res != null) resumeStore.releaseKeepPartial(res)
                            val isAnyCancel = waitIfItemCancelled(cid)
                            if (isAnyCancel) {
                                if (cid != null) {
                                    _state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == cid }) }
                                }
                            } else if (!fastDone && System.currentTimeMillis() - cancelAt >= 2500) {
                                if (isV2Stream) {
                                    runCatching {
                                        DataOutputStream(socket.getOutputStream()).apply {
                                            writeInt(V2_ACK_ERROR)
                                            flush()
                                        }
                                    }
                                }
                                android.util.Log.e("KShare", "Wi-Fi receive failed: ${e.javaClass.simpleName}: ${e.message}", e)
                                fail(app.getString(R.string.core_err_wifi_interrupted, "Alıcı: ${e.javaClass.simpleName}: ${e.message.orEmpty()}"))
                                runCatching { server.close() }
                            }
                        }
                    } finally {
                        currentFileId?.let { activeItemSockets.remove(it) }
                        fastSockets.remove(socket)
                        runCatching { socket.close() }
                        activeWorkers.decrementAndGet()
                    }
                }
                workerJobs += job
            }
            workerJobs.forEach { it.join() }
        } finally {
            runCatching { server.close() }
            if (fastServer === server) fastServer = null
        }
    }

    private suspend fun receiveViaWifiV3(
        socket: Socket,
        rawIn: DataInputStream,
        rawOut: DataOutputStream,
        sessionKey: SecretKeySpec,
        onTrack: (Long?, ResumeSession?) -> Unit,
    ) {
        val c2sSalt = ByteArray(TransferCrypto.SALT_BYTES)
        rawIn.readFully(c2sSalt)
        val s2cSalt = TransferCrypto.randomSalt()
        rawOut.write(s2cSalt)
        rawOut.flush()

        val encIn = DataInputStream(TransferCrypto.ChunkedGcmInputStream(rawIn, sessionKey, c2sSalt))
        val encOut = DataOutputStream(TransferCrypto.ChunkedGcmOutputStream(rawOut, sessionKey, s2cSalt))

        val chunkBuf = ByteArray(RESUME_CHUNK_BYTES)
        val chunkDigest = MessageDigest.getInstance("SHA-256")
        val expectedChunkHash = ByteArray(32)
        val expectedFullHash = ByteArray(32)

        while (!fastDone && receiving) {
            socket.soTimeout = DATA_READ_TIMEOUT_MS
            val id = encIn.readLong()
            if (id == 0L) break

            val name = FileSaver.sanitizeFileName(encIn.readUTF())
            val size = encIn.readLong()
            val quickHash = encIn.readUTF()
            val chunkSize = encIn.readInt().coerceIn(64 * 1024, RESUME_CHUNK_BYTES)

            if (id in cancelledItems) {
                encOut.writeLong(-1L)
                encOut.flush()
                continue
            }

            val session = resumeStore.prepareReceive(quickHash, size, chunkSize)
            onTrack(id, session)
            activeItemSockets[id] = socket

            _state.update { s ->
                if (s.transfers.any { it.id == id }) {
                    s.copy(
                        transfers = s.transfers.map {
                            if (it.id == id) it.copy(done = session.resumeOffset, total = size) else it
                        },
                    )
                } else {
                    s.copy(
                        transfers = s.transfers + TransferItem(
                            id = id,
                            name = name,
                            sending = false,
                            done = session.resumeOffset,
                            total = size,
                        ),
                    )
                }
            }

            encOut.writeLong(session.resumeOffset)
            encOut.flush()

            val fullDigest = if (session.resumeOffset == 0L) MessageDigest.getInstance("SHA-256") else null
            var written = session.resumeOffset
            var lastUi = 0L

            RandomAccessFile(session.partFile, "rw").use { raf ->
                raf.seek(session.resumeOffset)
                while (written < size) {
                    if (id in cancelledItems) throw ItemCancelledException()
                    val chunkOff = encIn.readLong()
                    if (chunkOff == V3_KEEPALIVE_OFFSET) continue
                    val chunkLen = encIn.readInt()
                    if (chunkOff != written || chunkLen <= 0 || chunkLen > chunkBuf.size || written + chunkLen > size) {
                        throw IOException("Geçersiz parça başlığı (off=$chunkOff, len=$chunkLen)")
                    }
                    encIn.readFully(expectedChunkHash)
                    encIn.readFully(chunkBuf, 0, chunkLen)

                    chunkDigest.reset()
                    chunkDigest.update(chunkBuf, 0, chunkLen)
                    if (!MessageDigest.isEqual(chunkDigest.digest(), expectedChunkHash)) {
                        throw IOException("Parça SHA-256 doğrulaması başarısız ($name)")
                    }

                    raf.write(chunkBuf, 0, chunkLen)
                    fullDigest?.update(chunkBuf, 0, chunkLen)
                    written += chunkLen
                    resumeStore.recordCheckpoint(session, written)

                    val now = System.nanoTime()
                    if (now - lastUi > 120_000_000L) {
                        lastUi = now
                        updateItem(id) { it.copy(done = written) }
                    }
                }
                raf.fd.sync()
            }

            socket.soTimeout = FINALIZE_TIMEOUT_MS
            encIn.readFully(expectedFullHash)
            val actualFullHash = fullDigest?.digest() ?: resumeStore.computeFileSha256(session.partFile)
            if (!MessageDigest.isEqual(actualFullHash, expectedFullHash)) {
                resumeStore.discard(session)
                onTrack(null, null)
                encOut.writeInt(V3_FILE_HASH_MISMATCH)
                encOut.flush()
                throw IOException("Dosya SHA-256 bütünlük doğrulaması başarısız ($name)")
            }

            val savedUri = FileInputStream(session.partFile).use { fis ->
                saver.save(name, fis)
            }
            resumeStore.discard(session)
            activeItemSockets.remove(id)
            onTrack(null, null)

            if (id !in cancelledItems) {
                _state.update { s ->
                    s.copy(
                        transfers = s.transfers.map {
                            if (it.id == id) it.copy(done = size, total = size, finished = true, uri = savedUri.toString()) else it
                        },
                        received = listOf(ReceivedFile(name, savedUri.toString(), System.currentTimeMillis())) + s.received,
                    )
                }
            }

            encOut.writeInt(V3_FILE_OK)
            encOut.flush()
        }

        encOut.writeInt(V2_ACK_OK)
        encOut.flush()
    }

    private suspend fun waitIfItemCancelled(cid: Long?): Boolean {
        if (cid != null && cid in cancelledItems) return true
        if (System.currentTimeMillis() - lastItemCancelAt < 2000L) return true
        repeat(20) {
            delay(50)
            if (cid != null && cid in cancelledItems) return true
            if (System.currentTimeMillis() - lastItemCancelAt < 2000L) return true
            if (System.currentTimeMillis() - cancelAt < 2500L) return true
        }
        return false
    }

    private suspend fun sendViaWifi(addr: FastAddr): Boolean {
        fastActive = true
        try {
            return sendViaWifiInner(addr)
        } finally {
            fastActive = false
            val id = deferredDisconnect
            deferredDisconnect = null
            if (id != null && sending && _state.value.stage != Stage.Done) {
                val savedErr = _state.value.error
                recoverDiscovery(savedErr)
            }
        }
    }

    private suspend fun sendViaWifiInner(addr: FastAddr): Boolean = withContext(Dispatchers.IO) {
        val queuedFiles = pendingUris.mapIndexedNotNull { i, uri ->
            val size = runCatching {
                app.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }
            }.getOrNull() ?: -1L
            if (size >= 0) QueuedFile(-(i + 1L), uri, displayName(uri), size) else null
        }
        if (queuedFiles.isEmpty() || queuedFiles.size != pendingUris.size) return@withContext false

        if (!addr.isV2) {
            return@withContext sendViaWifiLegacyV1(addr, queuedFiles)
        }

        val probe = Socket()
        try {
            probe.connect(InetSocketAddress(addr.ip, addr.port), 3000)
        } catch (_: Exception) {
            runCatching { probe.close() }
            return@withContext false
        }

        val items = queuedFiles.map { f ->
            TransferItem(f.id, f.name, sending = true, total = f.size, uri = f.uri.toString())
        }
        _state.update { it.copy(transfers = items, linkQuality = 3) }

        val workerCount = computeWorkerCount(queuedFiles, addr.maxStreams)
        val queue = ConcurrentLinkedQueue(queuedFiles)
        val sentCounter = AtomicInteger(0)

        try {
            coroutineScope {
                val jobs = (0 until workerCount).map { idx ->
                    async(Dispatchers.IO) {
                        val initial = if (idx == 0) probe else null
                        if (addr.supportsResume && addr.aesKey != null) {
                            runSendWorkerV3(addr, queue, sentCounter, initial)
                        } else {
                            runSendWorkerV2(addr, queue, sentCounter, initial)
                        }
                    }
                }
                jobs.awaitAll()
            }

            val completedCount = sentCounter.get()
            sendControlMessage(FAST_DONE_MSG)

            if (completedCount > 0) {
                transferPaused = false
                _state.update { s ->
                    s.copy(
                        stage = Stage.Done,
                        sentCount = completedCount,
                        paused = false,
                        transfers = s.transfers.map {
                            if (it.sending && !it.finished) it.copy(finished = true, done = it.total) else it
                        },
                    )
                }
                val endpoint = activeEndpoint
                scope.launch {
                    delay(1500)
                    if (endpoint != null && nearbyTouched) client.disconnectFromEndpoint(endpoint)
                }
            } else if (sending) {
                scope.launch { cancelTransfer() }
            }
        } catch (e: Exception) {
            runCatching { probe.close() }
            transferPaused = false
            val completedCount = sentCounter.get()
            android.util.Log.w(
                "KShare",
                "Wi-Fi gönderim istisnası (tamamlanan=$completedCount): ${e.javaClass.simpleName}: ${e.message}",
            )
            if (completedCount > 0) {
                _state.update { s -> s.copy(stage = Stage.Done, sentCount = completedCount, paused = false) }
                fail(app.getString(R.string.core_err_wifi_interrupted, e.message ?: e.javaClass.simpleName))
                val endpoint = activeEndpoint
                scope.launch {
                    delay(1500)
                    if (endpoint != null && nearbyTouched) client.disconnectFromEndpoint(endpoint)
                }
            } else if (sending) {
                val now = System.currentTimeMillis()
                val errMsg = if (now - lastItemCancelAt >= 2000L) {
                    app.getString(R.string.core_err_wifi_interrupted, e.message ?: e.javaClass.simpleName)
                } else {
                    null
                }
                withContext(Dispatchers.Main.immediate) {
                    recoverDiscovery(errMsg)
                }
            }
        }
        true
    }

    private fun computeWorkerCount(files: List<QueuedFile>, peerMaxStreams: Int): Int {
        if (!parallelEnabled || myType == "W" || peerMaxStreams <= 1 || files.size <= 1) return 1
        val allLarge = files.all { it.size >= LARGE_FILE_BYTES }
        val target = if (allLarge) 2 else MAX_PARALLEL_STREAMS
        return minOf(target, peerMaxStreams, files.size)
    }

    private suspend fun runSendWorkerV3(
        addr: FastAddr,
        queue: ConcurrentLinkedQueue<QueuedFile>,
        sentCounter: AtomicInteger,
        initialSocket: Socket?,
    ) {
        val aesKey = addr.aesKey ?: return
        var reusableSocket = initialSocket
        var retryFile: QueuedFile? = null
        var handshakeRetries = 0
        val chunkBuf = ByteArray(RESUME_CHUNK_BYTES)
        val chunkDigest = MessageDigest.getInstance("SHA-256")

        while (sending) {
            if (retryFile == null && queue.isEmpty() && reusableSocket == null) break

            val socket = reusableSocket ?: Socket().also { s ->
                s.connect(InetSocketAddress(addr.ip, addr.port), 4000)
            }
            reusableSocket = null
            fastSockets.add(socket)

            var currentFile: QueuedFile? = null
            var bytesSentOnCurrent = false
            try {
                socket.tcpNoDelay = true
                socket.sendBufferSize = 1 shl 20
                socket.soTimeout = DATA_READ_TIMEOUT_MS

                val rawOut = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 256 * 1024))
                val rawIn = DataInputStream(BufferedInputStream(socket.getInputStream(), 64 * 1024))

                val c2sSalt = TransferCrypto.randomSalt()
                rawOut.writeUTF(addr.token)
                rawOut.writeInt(V3E_STREAM_MAGIC)
                rawOut.write(c2sSalt)
                rawOut.flush()

                val s2cSalt = ByteArray(TransferCrypto.SALT_BYTES)
                rawIn.readFully(s2cSalt)

                val encOut = DataOutputStream(TransferCrypto.ChunkedGcmOutputStream(rawOut, aesKey, c2sSalt))
                val encIn = DataInputStream(TransferCrypto.ChunkedGcmInputStream(rawIn, aesKey, s2cSalt))

                while (sending) {
                    val f = retryFile?.also { retryFile = null } ?: queue.poll() ?: break
                    if (f.id in cancelledItems) continue

                    currentFile = f
                    bytesSentOnCurrent = false
                    activeItemSockets[f.id] = socket
                    socket.soTimeout = DATA_READ_TIMEOUT_MS

                    val quickHash = resumeStore.computeQuickFingerprint(f.uri, f.size)
                    encOut.writeLong(f.id)
                    encOut.writeUTF(f.name)
                    encOut.writeLong(f.size)
                    encOut.writeUTF(quickHash)
                    encOut.writeInt(RESUME_CHUNK_BYTES)
                    encOut.flush()

                    val resumeOffset = encIn.readLong()
                    if (resumeOffset < 0L) {
                        cancelledItems.add(f.id)
                        _state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == f.id }) }
                        activeItemSockets.remove(f.id)
                        currentFile = null
                        continue
                    }

                    val startOffset = resumeOffset.coerceIn(0L, f.size)
                    if (startOffset > 0L) {
                        updateItem(f.id) { it.copy(done = startOffset) }
                    }

                    val fullDigest = if (startOffset == 0L) MessageDigest.getInstance("SHA-256") else null
                    var sent = startOffset
                    var chunksSinceFlush = 0
                    var lastUi = 0L

                    (app.contentResolver.openInputStream(f.uri) ?: throw EOFException()).use { ins ->
                        if (startOffset > 0L) {
                            skipFullyStream(ins, startOffset)
                        }
                        while (sent < f.size) {
                            while (transferPaused && sending && f.id !in cancelledItems) {
                                encOut.writeLong(V3_KEEPALIVE_OFFSET)
                                encOut.flush()
                                delay(1_500L)
                            }
                            if (!sending) return
                            if (f.id in cancelledItems) throw ItemCancelledException()

                            val targetLen = minOf(RESUME_CHUNK_BYTES.toLong(), f.size - sent).toInt()
                            val n = readFullyChunk(ins, chunkBuf, targetLen)
                            if (n <= 0) throw EOFException()

                            chunkDigest.reset()
                            chunkDigest.update(chunkBuf, 0, n)
                            val chunkHash = chunkDigest.digest()
                            fullDigest?.update(chunkBuf, 0, n)

                            encOut.writeLong(sent)
                            encOut.writeInt(n)
                            encOut.write(chunkHash)
                            encOut.write(chunkBuf, 0, n)
                            bytesSentOnCurrent = true
                            if (++chunksSinceFlush >= 2) {
                                encOut.flush()
                                chunksSinceFlush = 0
                            }

                            sent += n
                            val now = System.nanoTime()
                            if (now - lastUi > 120_000_000L) {
                                lastUi = now
                                updateItem(f.id) { it.copy(done = sent) }
                            }
                        }
                    }

                    if (f.id in cancelledItems) throw ItemCancelledException()
                    socket.soTimeout = FINALIZE_TIMEOUT_MS
                    val fullHash = fullDigest?.digest() ?: resumeStore.computeUriSha256(f.uri, f.size)
                    encOut.write(fullHash)
                    encOut.flush()

                    val fileStatus = encIn.readInt()
                    if (fileStatus == V3_FILE_HASH_MISMATCH) {
                        throw IOException("Alıcıda SHA-256 bütünlük doğrulaması eşleşmedi (${f.name})")
                    }
                    if (fileStatus != V3_FILE_OK) {
                        throw IOException("Alıcı dosyayı onaylamadı (kod=$fileStatus)")
                    }

                    updateItem(f.id) { it.copy(done = f.size, finished = true) }
                    sentCounter.incrementAndGet()
                    activeItemSockets.remove(f.id)
                    currentFile = null
                }

                socket.soTimeout = FINALIZE_TIMEOUT_MS
                encOut.writeLong(0L)
                encOut.flush()
                val ack = try {
                    encIn.readInt()
                } catch (e: EOFException) {
                    throw IOException("Alıcı bağlantıyı tamamlanma onayı göndermeden kapattı", e)
                } catch (e: SocketTimeoutException) {
                    throw IOException("Alıcının dosyaları kaydetme onayı zaman aşımına uğradı", e)
                }
                if (ack != V2_ACK_OK) {
                    throw IOException("Geçersiz alıcı onayı: $ack")
                }
                return
            } catch (_: ItemCancelledException) {
                currentFile?.id?.let { activeItemSockets.remove(it) }
                fastSockets.remove(socket)
                runCatching { socket.close() }
                continue
            } catch (e: Exception) {
                val cf = currentFile
                val cid = cf?.id
                cid?.let { activeItemSockets.remove(it) }
                fastSockets.remove(socket)
                runCatching { socket.close() }

                if (!sending || System.currentTimeMillis() - cancelAt < 2500L) return

                if (e is EOFException && !bytesSentOnCurrent && handshakeRetries < 1) {
                    handshakeRetries++
                    if (cf != null) retryFile = cf
                    delay(200L)
                    continue
                }

                if (cid != null && waitIfItemCancelled(cid)) {
                    cancelledItems.add(cid)
                    _state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == cid }) }
                    continue
                }
                if (cid == null && waitIfItemCancelled(null)) {
                    return
                }
                throw e
            } finally {
                currentFile?.id?.let { activeItemSockets.remove(it) }
                fastSockets.remove(socket)
                runCatching { socket.close() }
            }
        }
    }

    private fun skipFullyStream(ins: InputStream, bytesToSkip: Long) {
        if (bytesToSkip <= 0L) return
        if (ins is FileInputStream) {
            val moved = runCatching {
                ins.channel.position(bytesToSkip)
                true
            }.getOrDefault(false)
            if (moved) return
        }
        var remaining = bytesToSkip
        val discard = ByteArray(64 * 1024)
        while (remaining > 0L) {
            val skipped = ins.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val n = ins.read(discard, 0, minOf(discard.size.toLong(), remaining).toInt())
                if (n <= 0) throw EOFException()
                remaining -= n
            }
        }
    }

    private fun readFullyChunk(ins: InputStream, buf: ByteArray, targetLen: Int): Int {
        var total = 0
        while (total < targetLen) {
            val n = ins.read(buf, total, targetLen - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    private suspend fun runSendWorkerV2(
        addr: FastAddr,
        queue: ConcurrentLinkedQueue<QueuedFile>,
        sentCounter: AtomicInteger,
        initialSocket: Socket?,
    ) {
        var reusableSocket = initialSocket
        val buf = ByteArray(256 * 1024)
        val completedOnThisSocket = ArrayList<QueuedFile>()

        while (sending) {
            if (queue.isEmpty() && reusableSocket == null) break

            val socket = reusableSocket ?: Socket().also { s ->
                s.connect(InetSocketAddress(addr.ip, addr.port), 4000)
            }
            reusableSocket = null
            fastSockets.add(socket)

            var currentItemId: Long? = null
            var rawIn: InputStream? = null
            try {
                socket.tcpNoDelay = true
                socket.sendBufferSize = 1 shl 20
                socket.soTimeout = FINALIZE_TIMEOUT_MS
                val rawOut = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 256 * 1024))
                val inp = DataInputStream(socket.getInputStream())
                rawIn = inp

                rawOut.writeUTF(addr.token)
                val aesKey = addr.aesKey
                val out = if (aesKey != null) {
                    val salt = TransferCrypto.randomSalt()
                    rawOut.writeInt(V2E_STREAM_MAGIC)
                    rawOut.write(salt)
                    rawOut.flush()
                    DataOutputStream(TransferCrypto.ChunkedGcmOutputStream(rawOut, aesKey, salt))
                } else {
                    rawOut.writeInt(V2_STREAM_MAGIC)
                    rawOut
                }

                while (sending) {
                    val f = queue.poll() ?: break
                    if (f.id in cancelledItems) continue

                    currentItemId = f.id
                    activeItemSockets[f.id] = socket
                    out.writeLong(f.id)
                    out.writeUTF(f.name)
                    out.writeLong(f.size)

                    var sent = 0L
                    var lastUi = 0L
                    (app.contentResolver.openInputStream(f.uri) ?: throw EOFException()).use { ins ->
                        while (sent < f.size) {
                            while (transferPaused && sending && f.id !in cancelledItems) {
                                delay(250L)
                            }
                            if (f.id in cancelledItems) throw ItemCancelledException()
                            if (runCatching { inp.available() > 0 }.getOrDefault(false)) {
                                cancelledItems.add(f.id)
                                lastItemCancelAt = System.currentTimeMillis()
                                _state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == f.id }) }
                                throw ItemCancelledException()
                            }
                            val n = ins.read(buf, 0, minOf(buf.size.toLong(), f.size - sent).toInt())
                            if (n < 0) throw EOFException()
                            out.write(buf, 0, n)
                            sent += n
                            val now = System.nanoTime()
                            if (now - lastUi > 120_000_000L) {
                                lastUi = now
                                updateItem(f.id) { it.copy(done = sent) }
                            }
                        }
                    }
                    if (f.id in cancelledItems) throw ItemCancelledException()
                    updateItem(f.id) { it.copy(done = f.size) }
                    out.flush()
                    activeItemSockets.remove(f.id)
                    currentItemId = null
                    completedOnThisSocket += f
                }

                out.writeLong(0L)
                out.flush()
                val ack = try {
                    inp.readInt()
                } catch (e: EOFException) {
                    throw IOException("Alıcı bağlantıyı tamamlanma onayı göndermeden kapattı", e)
                } catch (e: SocketTimeoutException) {
                    throw IOException("Alıcının dosyaları kaydetme onayı zaman aşımına uğradı", e)
                }
                if (ack != V2_ACK_OK) {
                    if (ack == V2_ACK_ERROR) {
                        throw IOException("Alıcı dosyayı kaydedemedi; alıcı günlüklerini kontrol edin")
                    }
                    throw IOException("Geçersiz alıcı onayı: $ack")
                }
                completedOnThisSocket.forEach { f ->
                    updateItem(f.id) { it.copy(done = f.size, finished = true) }
                    sentCounter.incrementAndGet()
                }
                completedOnThisSocket.clear()
                return
            } catch (_: ItemCancelledException) {
                currentItemId?.let { activeItemSockets.remove(it) }
                completedOnThisSocket.clear()
                fastSockets.remove(socket)
                runCatching { socket.close() }
                continue
            } catch (e: Exception) {
                val cid = currentItemId
                val peerSentCancelByte = runCatching { (rawIn?.available() ?: 0) > 0 }.getOrDefault(false)
                currentItemId?.let { activeItemSockets.remove(it) }
                fastSockets.remove(socket)
                runCatching { socket.close() }

                if (!sending || System.currentTimeMillis() - cancelAt < 2500L) return

                if (cid != null && (peerSentCancelByte || waitIfItemCancelled(cid))) {
                    cancelledItems.add(cid)
                    _state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == cid }) }
                    continue
                }
                if (cid == null && waitIfItemCancelled(null)) {
                    return
                }
                throw e
            } finally {
                currentItemId?.let { activeItemSockets.remove(it) }
                fastSockets.remove(socket)
                runCatching { socket.close() }
            }
        }
    }

    private fun sendViaWifiLegacyV1(addr: FastAddr, files: List<QueuedFile>): Boolean {
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(addr.ip, addr.port), 3000)
        } catch (_: Exception) {
            runCatching { socket.close() }
            return false
        }
        fastSockets.add(socket)
        try {
            socket.tcpNoDelay = true
            socket.sendBufferSize = 1 shl 20
            socket.soTimeout = 30_000
            val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 1 shl 16))
            val inp = DataInputStream(socket.getInputStream())

            val items = files.map { f ->
                TransferItem(f.id, f.name, sending = true, total = f.size, uri = f.uri.toString())
            }
            _state.update { it.copy(transfers = items, linkQuality = 3) }

            out.writeUTF(addr.token)
            out.writeInt(files.size)
            val buf = ByteArray(256 * 1024)
            files.forEach { f ->
                out.writeUTF(f.name)
                out.writeLong(f.size)
                var sent = 0L
                var lastUi = 0L
                (app.contentResolver.openInputStream(f.uri) ?: throw EOFException()).use { ins ->
                    while (sent < f.size) {
                        val n = ins.read(buf, 0, minOf(buf.size.toLong(), f.size - sent).toInt())
                        if (n < 0) throw EOFException()
                        out.write(buf, 0, n)
                        sent += n
                        val now = System.nanoTime()
                        if (now - lastUi > 120_000_000L) {
                            lastUi = now
                            updateItem(f.id) { it.copy(done = sent) }
                        }
                    }
                }
                updateItem(f.id) { it.copy(done = f.size, finished = true) }
            }
            out.flush()
            val ack = inp.readInt()
            if (ack != 1) throw IOException("Alıcı dosyaları kaydedemedi (V1 ACK=$ack)")

            _state.update { it.copy(stage = Stage.Done, sentCount = files.size, paused = false) }
            val endpoint = activeEndpoint
            scope.launch {
                delay(1500)
                if (endpoint != null && nearbyTouched) client.disconnectFromEndpoint(endpoint)
            }
        } catch (e: Exception) {
            fail(app.getString(R.string.core_err_wifi_interrupted, e.message.orEmpty()))
        } finally {
            fastSockets.remove(socket)
            runCatching { socket.close() }
        }
        return true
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
        fastDone = true
        fastJob?.cancel()
        fastJob = null
        runCatching { fastServer?.close() }
        fastServer = null
        activeItemSockets.clear()
        fastSockets.toList().forEach { runCatching { it.close() } }
        fastSockets.clear()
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
        if (pid !in outgoing) return
        updateItem(pid) { it.copy(finished = true, done = if (it.total > 0) it.total else it.done) }
        outgoing.remove(pid)
        if (outgoing.isEmpty()) {
            _state.update { it.copy(stage = Stage.Done, sentCount = outgoingTotal, paused = false) }
            val id = activeEndpoint
            scope.launch {
                delay(1500)
                if (id != null && nearbyTouched) client.disconnectFromEndpoint(id)
            }
        }
    }

    private fun saveReceived(pid: Long, totalBytes: Long) {
        val payload = incomingFiles.remove(pid) ?: return
        val name = FileSaver.sanitizeFileName(names.remove(pid) ?: "kshare_$pid")
        val pfd = payload.asFile()?.asParcelFileDescriptor() ?: return
        savingCount.incrementAndGet()
        scope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    runCatching {
                        ParcelFileDescriptor.AutoCloseInputStream(pfd).use { saver.save(name, it) }
                    }
                }
            } finally {
                savingCount.decrementAndGet()
            }
            result
                .onSuccess { uri ->
                    if (pid in cancelledItems) return@onSuccess
                    activeEndpoint?.let { ep ->
                        runCatching {
                            client.sendPayload(ep, Payload.fromBytes("$RECEIVED_ACK_PREFIX$pid".toByteArray()))
                        }
                    }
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
                .onFailure {
                    android.util.Log.w("KShare", "Alınan dosya kaydedilemedi ($name): ${it.javaClass.simpleName}: ${it.message}")
                    fail(app.getString(R.string.core_err_save_failed, it.message.orEmpty()))
                }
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
        const val LAN_ENDPOINT_PREFIX = "lan:"
        const val WEB_PEER_PREFIX = "web:"
        const val WEB_ENDPOINT_PREFIX = "web_req:"
        const val LAN_CTRL_MAGIC = 0x4B534C31 // "KSL1"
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
        const val DISCOVERY_REFRESH_MS = 4_000L
        const val RADIO_SETTLE_MS = 450L
        const val RADIO_REFRESH_GAP_MS = 450L
        const val RADIO_RETRY_BACKOFF_MS = 700L
        const val DISCONNECT_SETTLE_MS = 1_200L
        const val SAVE_WAIT_MAX_MS = 60_000L
        const val MAX_RADIO_RETRIES = 3
        const val PEER_STALE_MS = 12_000L
        const val ERROR_DISPLAY_MS = 5_000L
        val STRATEGY: Strategy = Strategy.P2P_POINT_TO_POINT
    }
}
