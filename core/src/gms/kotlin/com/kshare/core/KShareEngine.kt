package com.kshare.core

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Network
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
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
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

data class LanListenEndpoint(
    val ip: String,
    val port: Int,
    val deviceId: String,
)

class KShareEngine(context: Context, var deviceName: String) {

    private data class DirectLanTarget(
        val deviceId: String,
        val name: String,
        val host: String,
        val port: Int,
        val isTv: Boolean = false,
        val isDesktop: Boolean = false,
    )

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
    @Volatile private var latestWifiNetwork: Network? = null
    private val wifi = WifiKeeper(app) { network ->
        latestWifiNetwork = network
        if (lanTouched) lanDiscovery.onWifiNetworkChanged(network)
    }
    private val secureRandom: SecureRandom by lazy { SecureRandom() }

    private val isWatchDevice: Boolean =
        app.packageManager.hasSystemFeature(PackageManager.FEATURE_WATCH)

    private val isTvDevice: Boolean = !isWatchDevice && (
        app.getSystemService(UiModeManager::class.java)?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            app.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        )

    private val myType: String = when {
        isWatchDevice -> "W"
        isTvDevice -> "T"
        else -> "P"
    }

    @Volatile var parallelEnabled: Boolean = true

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

    private val _state = MutableStateFlow(ShareState())
    val state: StateFlow<ShareState> = _state.asStateFlow()

    private val _lanListenEndpoint = MutableStateFlow<LanListenEndpoint?>(null)
    val lanListenEndpoint: StateFlow<LanListenEndpoint?> = _lanListenEndpoint.asStateFlow()

    @Volatile private var sending = false
    @Volatile private var receiving = false
    @Volatile private var transferPaused = false
    private var pendingUris: List<Uri> = emptyList()
    private var activeEndpoint: String? = null
    private var outgoingTotal = 0
    private val names = HashMap<Long, String>()
    private val incomingFiles = HashMap<Long, Payload>()
    private val outgoing = HashSet<Long>()
    private val cancelledItems = ConcurrentHashMap.newKeySet<Long>()

    private val peerOrder = LinkedHashSet<String>()
    private val nearbyPeers = HashMap<String, NearbyPeerInfo>()
    private val endpointToDeviceId = HashMap<String, String>()
    private val peerLastSeen = HashMap<String, Long>()
    private val lanPeers = HashMap<String, LanPeer>()
    private val directLanPeers = HashMap<String, DirectLanTarget>()

    private var startJob: Job? = null
    private val savingCount = AtomicInteger(0)
    @Volatile private var deferredDisconnect: String? = null
    @Volatile private var startGen = 0
    private var discoveryRefreshJob: Job? = null
    private var errorClearJob: Job? = null
    private var pendingRetryJob: Job? = null
    private var retryPeerDeferred: CompletableDeferred<String>? = null
    private var retryTargetKey: String? = null
    private var retryOldPeerId: String? = null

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

    private var fastAddr: CompletableDeferred<FastAddr>? = null
    @Volatile private var cancelAt = 0L
    @Volatile private var lastItemCancelAt = 0L

    private val wifiTransport = WifiTransferTransport(
        app = app,
        scope = scope,
        saver = saver,
        resumeStore = resumeStore,
        myType = myType,
        state = _state,
        cancelledItems = cancelledItems,
        isSending = { sending },
        isReceiving = { receiving },
        isPaused = { transferPaused },
        isParallelEnabled = { parallelEnabled },
        getCancelAt = { cancelAt },
        getLastItemCancelAt = { lastItemCancelAt },
        setLastItemCancelAt = { lastItemCancelAt = it },
        sendControlMessage = ::sendControlMessage,
        displayName = ::displayName,
        onFail = ::fail,
        onClearPause = { transferPaused = false },
        onSendCompleted = { completedCount ->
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
        },
        onSendAbortedEmpty = { scope.launch { cancelTransfer() } },
        onSendFailedRecover = { errMsg -> recoverDiscovery(errMsg) },
        onSendPartialDone = { completedCount, errMsg ->
            _state.update { s -> s.copy(stage = Stage.Done, sentCount = completedCount, paused = false) }
            fail(errMsg)
            val endpoint = activeEndpoint
            scope.launch {
                delay(1500)
                if (endpoint != null && nearbyTouched) client.disconnectFromEndpoint(endpoint)
            }
        },
    )

    private fun secureToken(length: Int): String = buildString(length) {
        repeat(length) {
            append(TransferProtocol.TOKEN_CHARS[secureRandom.nextInt(TransferProtocol.TOKEN_CHARS.length)])
        }
    }

    private fun advName() = "$deviceName${TransferProtocol.TYPE_TAG}$myType:$myUid"

    /** Returns Quad(name, isWatch, isTv, deviceKey). */
    private fun parseName(raw: String): Quad<String, Boolean, Boolean, String> {
        val i = raw.lastIndexOf(TransferProtocol.TYPE_TAG)
        if (i >= 0) {
            val name = raw.substring(0, i)
            val tail = raw.substring(i + TransferProtocol.TYPE_TAG.length)
            if (tail.length >= 3 && tail[1] == ':') {
                val type = tail[0]
                val uid = tail.substring(2)
                return Quad(name, type == 'W', type == 'T', "$type:$uid")
            }
            if (tail.length == 1) {
                val t = tail[0]
                return Quad(name, t == 'W', t == 'T', "legacy:$t:$name")
            }
        }
        return Quad(raw, false, false, "legacy:$raw")
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private fun publishPeers() {
        val merged = peerOrder.mapNotNull { devId ->
            val lan = lanPeers[devId]
            val direct = directLanPeers[devId]
            val nb = nearbyPeers[devId]
            when {
                lan != null -> Peer(
                    id = devId,
                    name = lan.name,
                    isWatch = lan.isWatch,
                    isTv = lan.deviceId.startsWith("T:"),
                    isDesktop = lan.isDesktop || lan.deviceId.startsWith("D:"),
                )
                direct != null -> Peer(
                    id = devId,
                    name = direct.name,
                    isWatch = false,
                    isTv = direct.isTv,
                    isDesktop = direct.isDesktop,
                )
                nb != null -> Peer(
                    id = devId,
                    name = nb.name,
                    isWatch = nb.isWatch,
                    isTv = nb.isTv,
                    isDesktop = false,
                )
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
        if (deviceId !in nearbyPeers && deviceId !in directLanPeers) {
            peerOrder.remove(deviceId)
        }
        if (_state.value.stage == Stage.Discovering) {
            publishPeers()
        }
    }

    private fun setError(message: String?) {
        errorClearJob?.cancel()
        errorClearJob = null
        val text = message?.takeIf { it.isNotBlank() }
        _state.update { it.copy(error = text) }
        if (text != null) {
            errorClearJob = scope.launch {
                delay(TransferProtocol.ERROR_DISPLAY_MS)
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
            delay(TransferProtocol.DISCONNECT_SETTLE_MS)
            var waited = 0L
            while (savingCount.get() > 0 && waited < TransferProtocol.SAVE_WAIT_MAX_MS) {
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

    fun clearTransfers() {
        errorClearJob?.cancel()
        errorClearJob = null
        transferPaused = false
        _state.update { it.copy(transfers = emptyList(), error = null, paused = false) }
    }

    fun pauseTransfer() {
        if (_state.value.stage != Stage.Transferring || transferPaused) return
        transferPaused = true
        _state.update { it.copy(paused = true) }
        sendControlMessage(TransferProtocol.PAUSE_MSG)
    }

    fun resumeTransfer() {
        if (_state.value.stage != Stage.Transferring || !transferPaused) return
        transferPaused = false
        _state.update { it.copy(paused = false) }
        sendControlMessage(TransferProtocol.RESUME_MSG)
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
        startAdvertisingWithRetry(attempt = 0, gen = gen)
    }

    private fun startAdvertisingWithRetry(attempt: Int, gen: Int) {
        startJob?.cancel()
        startJob = scope.launch {
            val waitMs = when (attempt) {
                0 -> TransferProtocol.RADIO_SETTLE_MS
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
            client.startAdvertising(advName(), TransferProtocol.SERVICE_ID, connectionCallback, options)
                .addOnSuccessListener {
                    if (!receiving || gen != startGen) return@addOnSuccessListener
                    _state.update { s -> if (s.stage == Stage.Idle) s.copy(stage = Stage.Advertising) else s }
                }
                .addOnFailureListener { e ->
                    if (!receiving || gen != startGen) return@addOnFailureListener
                    if (isRetryableRadioError(e) && attempt < TransferProtocol.MAX_RADIO_RETRIES) {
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
        lanTouched = true
        lanDiscovery.onWifiNetworkChanged(latestWifiNetwork)
        lanDiscovery.startDiscovery()
        wifi.start()
        val gen = startGen
        startDiscoveryWithRetry(attempt = 0, gen = gen)
    }

    private fun startDiscoveryWithRetry(attempt: Int, gen: Int) {
        startJob?.cancel()
        startJob = scope.launch {
            val waitMs = when (attempt) {
                0 -> TransferProtocol.RADIO_SETTLE_MS
                1 -> 800L
                2 -> 1_600L
                else -> 2_500L
            }
            delay(waitMs)
            if (!sending || gen != startGen) return@launch
            val options = DiscoveryOptions.Builder().setStrategy(STRATEGY).build()
            client.startDiscovery(TransferProtocol.SERVICE_ID, discoveryCallback, options)
                .addOnSuccessListener {
                    if (!sending || gen != startGen) return@addOnSuccessListener
                    _state.update { s -> if (s.stage == Stage.Idle) s.copy(stage = Stage.Discovering) else s }
                    startDiscoveryRefresh()
                }
                .addOnFailureListener { e ->
                    if (!sending || gen != startGen) return@addOnFailureListener
                    if (isRetryableRadioError(e) && attempt < TransferProtocol.MAX_RADIO_RETRIES) {
                        client.stopDiscovery()
                        startDiscoveryWithRetry(attempt + 1, gen)
                    } else if (lanPeers.isEmpty() && directLanPeers.isEmpty()) {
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
                delay(TransferProtocol.DISCOVERY_REFRESH_MS)
                if (!sending || _state.value.stage != Stage.Discovering) break
                if (nearbyPeers.isEmpty()) continue

                val now = System.currentTimeMillis()
                val expiredKeys = nearbyPeers.keys
                    .filter { key -> now - (peerLastSeen[key] ?: 0L) > TransferProtocol.PEER_STALE_MS }
                if (expiredKeys.isNotEmpty()) {
                    expiredKeys.forEach { key ->
                        val removed = nearbyPeers.remove(key)
                        if (removed != null) endpointToDeviceId.remove(removed.endpointId)
                        peerLastSeen.remove(key)
                        if (key !in lanPeers && key !in directLanPeers) peerOrder.remove(key)
                    }
                    publishPeers()
                }
            }
        }
    }

    fun registerDirectLanPeer(host: String, port: Int, deviceId: String, name: String): Peer {
        val safeId = deviceId.trim().ifEmpty { "P:lan_${host}_$port" }
        val safeName = name.trim().ifEmpty { host }
        val isTv = safeId.startsWith("T:")
        val isDesktop = safeId.startsWith("D:")
        directLanPeers[safeId] = DirectLanTarget(safeId, safeName, host, port, isTv, isDesktop)
        peerOrder.add(safeId)
        if (_state.value.stage == Stage.Idle) {
            _state.update { it.copy(stage = Stage.Discovering) }
        }
        publishPeers()
        return Peer(safeId, safeName, false, isTv = isTv, isDesktop = isDesktop)
    }

    fun sendDirectLan(host: String, port: Int, deviceId: String, name: String, uris: List<Uri>) {
        if (uris.isEmpty()) return
        sending = true
        receiving = false
        wifi.start()
        val peer = registerDirectLanPeer(host, port, deviceId, name)
        sendTo(peer.id, uris)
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
        val directPeer = directLanPeers[peerId]
        val nearbyInfo = nearbyPeers[peerId]

        when {
            lanPeer != null -> connectViaLan(
                host = lanPeer.host,
                port = lanPeer.port,
                peerDeviceId = lanPeer.deviceId,
                fallbackNearbyId = nearbyInfo?.endpointId,
            )
            directPeer != null -> connectViaLan(
                host = directPeer.host,
                port = directPeer.port,
                peerDeviceId = directPeer.deviceId,
                fallbackNearbyId = nearbyInfo?.endpointId,
            )
            nearbyInfo != null -> requestPeerConnection(nearbyInfo.endpointId, peerId, allowRetry = true)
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
                if (!isUnknown && isRetryableRadioError(e) && radioAttempt < TransferProtocol.MAX_RADIO_RETRIES &&
                    sending && _state.value.stage == Stage.Connecting
                ) {
                    pendingRetryJob?.cancel()
                    pendingRetryJob = scope.launch {
                        delay(TransferProtocol.RADIO_RETRY_BACKOFF_MS * (radioAttempt + 1))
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
            delay(TransferProtocol.RADIO_REFRESH_GAP_MS)
            if (!sending || _state.value.stage != Stage.Connecting) {
                clearRetry()
                return@launch
            }
            client.startDiscovery(TransferProtocol.SERVICE_ID, discoveryCallback, options)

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

    fun confirmOutgoing() {}
    fun declineOutgoing() { cancelTransfer() }

    fun accept() {
        val req = _state.value.incoming ?: return
        _state.update { it.copy(incoming = null) }
        if (req.endpointId.startsWith(TransferProtocol.LAN_ENDPOINT_PREFIX)) {
            lanAcceptDeferred?.complete(true)
            return
        }
        client.acceptConnection(req.endpointId, payloadCallback)
    }

    fun decline() {
        val req = _state.value.incoming ?: return
        _state.update { it.copy(incoming = null) }
        if (req.endpointId.startsWith(TransferProtocol.LAN_ENDPOINT_PREFIX)) {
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
        lastItemCancelAt = System.currentTimeMillis()
        cancelledItems.add(id)
        _state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == id }) }

        sendControlMessage("${TransferProtocol.CANCEL_ITEM_PREFIX}$id")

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

        wifiTransport.closeSocketForItem(id, delayMs = 180L)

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
        wifiTransport.closeSocketForItem(id, delayMs = 150L)
    }

    fun cancelTransfer() {
        val ep = activeEndpoint
        sendControlMessage(TransferProtocol.CANCEL_MSG)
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
        wifiTransport.closeAll()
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
        wifiTransport.closeAll()
        closeLanServer()
        closeLanSession()
        if (lanTouched) lanDiscovery.stopAll()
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
        directLanPeers.clear()
        pendingAuthDigits.clear()
        pendingPeerKeys.clear()
        pendingPeerNames.clear()
        outgoingTotal = 0
        activeEndpoint = null
        _state.update { ShareState(received = it.received, transfers = it.transfers) }
    }

    private fun startLanControlServer(gen: Int) {
        closeLanServer()
        lanServerJob = scope.launch {
            var ip: String? = null
            var tries = 0
            while (ip == null && tries < 15 && receiving && gen == startGen) {
                ip = withContext(Dispatchers.IO) { wifiTransport.localIp() }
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
            _lanListenEndpoint.value = LanListenEndpoint(bindIp, server.localPort, myDeviceId)
            lanTouched = true
            lanDiscovery.onWifiNetworkChanged(latestWifiNetwork)
            lanDiscovery.startAdvertising(deviceName, server.localPort)
            _state.update { s -> if (s.stage == Stage.Idle) s.copy(stage = Stage.Advertising) else s }

            withContext(Dispatchers.IO) {
                while (!server.isClosed && receiving && gen == startGen) {
                    val sock = try {
                        server.accept()
                    } catch (_: Exception) {
                        break
                    }
                    if (!receiving || gen != startGen || lanSessionActive || activeEndpoint != null) {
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

            val hs = LanHandshake.performServerHandshake(
                inp = inp,
                out = out,
                writeLock = lanControlWriteLock,
                myDeviceId = myDeviceId,
                random = secureRandom,
                pinnedKeyLookup = { devId -> TrustedKeyStore.getPublicKey(app, devId) },
            ) ?: return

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
                            endpointId = "${TransferProtocol.LAN_ENDPOINT_PREFIX}$sessionId",
                            name = hs.peerName,
                            code = hs.authDigits,
                            deviceId = hs.peerDeviceId,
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
                    out.writeInt(TransferProtocol.LAN_STATUS_REJECT)
                    out.flush()
                }
                return
            }

            val pendingTrustName = TrustedKeyStore.consumePendingTrust(hs.peerDeviceId)
            if (pendingTrustName != null && hs.peerIdentityPub.isNotEmpty()) {
                TrustedKeyStore.pin(app, hs.peerDeviceId, pendingTrustName.ifBlank { hs.peerName }, hs.peerIdentityPub)
            }

            val bindIp = wifiTransport.localIp() ?: return
            val dataServer = runCatching { ServerSocket(0, 16, InetAddress.getByName(bindIp)) }.getOrNull() ?: return
            wifiTransport.fastServer = dataServer
            wifiTransport.fastDone = false
            transferPaused = false
            val token = secureToken(16)
            val advertisedStreams = if (myType == "W" || !parallelEnabled) 1 else TransferProtocol.MAX_PARALLEL_STREAMS

            withContext(Dispatchers.Main.immediate) {
                if (nearbyTouched) client.stopAdvertising()
                lanDiscovery.stopAdvertising()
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
                out.writeInt(TransferProtocol.LAN_STATUS_ACCEPT)
                out.writeInt(dataServer.localPort)
                out.writeUTF(token)
                out.writeInt(advertisedStreams)
                out.flush()
            }

            startedTransfer = true
            socket.soTimeout = TransferProtocol.LAN_PING_TIMEOUT_MS
            val controlReader = scope.launch(Dispatchers.IO) { readLanControlLoop(inp) }
            lanPingJob = startLanPingLoop()
            wifiTransport.fastActive = true
            try {
                wifiTransport.receiveViaWifi(dataServer, token, hs.sessionKey)
            } finally {
                wifiTransport.fastActive = false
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

    private fun connectViaLan(
        host: String,
        port: Int,
        peerDeviceId: String,
        fallbackNearbyId: String?,
    ) {
        closeLanSession()
        lanSessionJob = scope.launch {
            val connectResult = withContext(Dispatchers.IO) {
                val sock = Socket()
                try {
                    sock.connect(InetSocketAddress(host, port), TransferProtocol.LAN_CONNECT_TIMEOUT_MS)
                    sock
                } catch (_: Exception) {
                    runCatching { sock.close() }
                    null
                }
            }

            if (connectResult == null) {
                lanPeers.remove(peerDeviceId)
                directLanPeers.remove(peerDeviceId)
                if (fallbackNearbyId != null && sending && _state.value.stage == Stage.Connecting) {
                    requestPeerConnection(fallbackNearbyId, peerDeviceId, allowRetry = true)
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

                    val hs = LanHandshake.performClientHandshake(
                        inp = inp,
                        out = out,
                        writeLock = lanControlWriteLock,
                        myDeviceId = myDeviceId,
                        myDeviceName = deviceName,
                        expectedPeerDeviceId = peerDeviceId,
                        random = secureRandom,
                        pinnedKeyLookup = { devId -> TrustedKeyStore.getPublicKey(app, devId) },
                        onAuthDigits = { digits ->
                            scope.launch(Dispatchers.Main.immediate) {
                                if (sending && _state.value.stage == Stage.Connecting) {
                                    _state.update { it.copy(outgoingCode = digits) }
                                }
                            }
                        },
                    ) ?: return@withContext

                    val status = inp.readInt()
                    if (status != TransferProtocol.LAN_STATUS_ACCEPT) {
                        declined = true
                        return@withContext
                    }

                    val dataPort = inp.readInt()
                    val dataToken = inp.readUTF()
                    val maxStreams = inp.readInt().coerceIn(1, TransferProtocol.MAX_PARALLEL_STREAMS)
                    fastAddress = FastAddr(
                        ip = host,
                        port = dataPort,
                        token = dataToken,
                        isV2 = true,
                        maxStreams = maxStreams,
                        aesKey = hs.sessionKey,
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
                    requestPeerConnection(fallbackNearbyId, peerDeviceId, allowRetry = true)
                } else if (sending) {
                    recoverDiscovery(app.getString(R.string.core_err_connection_failed))
                }
                return@launch
            }

            if (nearbyTouched) client.stopDiscovery()
            lanDiscovery.stopDiscovery()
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
                connectResult.soTimeout = TransferProtocol.LAN_PING_TIMEOUT_MS
                scope.launch(Dispatchers.IO) { readLanControlLoop(inp) }
            }
            lanPingJob = startLanPingLoop()

            val ok = sendViaWifiTracked(fastAddress!!)
            lanPingJob?.cancel()
            lanPingJob = null
            reader?.cancel()

            if (!ok && sending) {
                closeLanSession(expectedSocket = connectResult)
                if (fallbackNearbyId != null) {
                    requestPeerConnection(fallbackNearbyId, peerDeviceId, allowRetry = true)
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
            delay(TransferProtocol.LAN_PING_INTERVAL_MS)
            val out = lanControlOut ?: break
            val ok = runCatching {
                synchronized(lanControlWriteLock) {
                    out.writeUTF(TransferProtocol.LAN_PING_MSG)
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
                if (msg == TransferProtocol.LAN_PING_MSG) continue
                withContext(Dispatchers.Main.immediate) {
                    when {
                        msg == TransferProtocol.CANCEL_MSG -> onRemoteCancel()
                        msg == TransferProtocol.PAUSE_MSG -> onRemotePause()
                        msg == TransferProtocol.RESUME_MSG -> onRemoteResume()
                        msg == TransferProtocol.FAST_DONE_MSG -> wifiTransport.markDone()
                        msg.startsWith(TransferProtocol.CANCEL_ITEM_PREFIX) -> {
                            val pid = msg.removePrefix(TransferProtocol.CANCEL_ITEM_PREFIX).toLongOrNull()
                            if (pid != null) onRemoteCancelItem(pid)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            if (lanSessionActive && !wifiTransport.fastDone && _state.value.stage == Stage.Transferring) {
                withContext(Dispatchers.Main.immediate) {
                    wifiTransport.onLinkLost()
                }
            }
        }
    }

    private fun closeLanServer() {
        lanServerJob?.cancel()
        lanServerJob = null
        val srv = lanControlServer
        lanControlServer = null
        _lanListenEndpoint.value = null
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

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
            val (n, isWatch, isTv, key) = parseName(info.endpointName)
            val prev = nearbyPeers[key]
            if (prev != null && prev.endpointId != id) {
                endpointToDeviceId.remove(prev.endpointId)
            }
            nearbyPeers[key] = NearbyPeerInfo(id, n, isWatch, isTv = isTv)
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
                if (key !in lanPeers && key !in directLanPeers) peerOrder.remove(key)
                if (_state.value.stage == Stage.Discovering) {
                    publishPeers()
                }
            }
        }
    }

    private val connectionCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            pendingAuthDigits[id] = info.authenticationDigits
            val (n, _, _, key) = parseName(info.endpointName)
            pendingPeerKeys[id] = key
            pendingPeerNames[id] = n
            if (sending) {
                _state.update { it.copy(outgoingCode = info.authenticationDigits) }
                client.acceptConnection(id, payloadCallback)
            } else {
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
                    wifiTransport.fastJob = scope.launch {
                        val addr = withTimeoutOrNull(9_000) { fastAddr?.await() }
                        val peerAuthenticated = authGate?.let {
                            withTimeoutOrNull(TransferProtocol.AUTH_TIMEOUT_MS + 2_000L) { it.await() }
                        } ?: true
                        if (!peerAuthenticated) return@launch
                        val viaWifi = addr != null && sendViaWifiTracked(addr)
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
            if (wifiTransport.fastActive && (sending || receiving)) {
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
                    Payload.fromBytes("${TransferProtocol.IDENTITY_PREFIX}$pub|$sig".toByteArray()),
                )
            }
        }
    }

    private fun startChallengeResponse(endpointId: String, pinnedPubKey: String) {
        val nonce = LanHandshake.randomNonceBase64(secureRandom)
        awaitingAuth = true
        activeAuthNonce = nonce
        activePinnedPubKey = pinnedPubKey
        runCatching {
            client.sendPayload(endpointId, Payload.fromBytes("${TransferProtocol.AUTH_CHALLENGE_PREFIX}$nonce".toByteArray()))
        }
        authTimeoutJob?.cancel()
        authTimeoutJob = scope.launch {
            delay(TransferProtocol.AUTH_TIMEOUT_MS)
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
                        s == TransferProtocol.CANCEL_MSG -> onRemoteCancel()
                        s == TransferProtocol.PAUSE_MSG -> onRemotePause()
                        s == TransferProtocol.RESUME_MSG -> onRemoteResume()
                        s == TransferProtocol.FAST_DONE_MSG -> wifiTransport.markDone()
                        s.startsWith(TransferProtocol.RECEIVED_ACK_PREFIX) -> {
                            val pid = s.removePrefix(TransferProtocol.RECEIVED_ACK_PREFIX).toLongOrNull()
                            if (sending && pid != null && id == activeEndpoint) onOutgoingSuccess(pid)
                        }
                        s.startsWith(TransferProtocol.CANCEL_ITEM_PREFIX) -> {
                            val pid = s.removePrefix(TransferProtocol.CANCEL_ITEM_PREFIX).toLongOrNull()
                            if (pid != null) onRemoteCancelItem(pid)
                        }
                        s.startsWith(TransferProtocol.IDENTITY_PREFIX) -> {
                            if (receiving) {
                                val parts = s.removePrefix(TransferProtocol.IDENTITY_PREFIX).split("|")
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
                        s.startsWith(TransferProtocol.AUTH_CHALLENGE_PREFIX) -> {
                            if ((sending || receiving) && id == activeEndpoint) {
                                val nonce = s.removePrefix(TransferProtocol.AUTH_CHALLENGE_PREFIX)
                                if (nonce.length in 16..128) {
                                    val digits = activeAuthDigits
                                    scope.launch(Dispatchers.IO) {
                                        val sig = DeviceIdentity.sign("KSHARE_AUTH|$nonce|$digits|$myDeviceId") ?: return@launch
                                        runCatching {
                                            client.sendPayload(id, Payload.fromBytes("${TransferProtocol.AUTH_RESPONSE_PREFIX}$sig".toByteArray()))
                                        }
                                    }
                                }
                            }
                        }
                        s.startsWith(TransferProtocol.AUTH_RESPONSE_PREFIX) -> {
                            if (awaitingAuth && id == activeEndpoint) {
                                val sig = s.removePrefix(TransferProtocol.AUTH_RESPONSE_PREFIX)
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
                                val maxStreams = p.getOrNull(5)?.toIntOrNull()?.coerceIn(1, TransferProtocol.MAX_PARALLEL_STREAMS) ?: 1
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

    private fun startFastServer(endpointId: String) {
        val gen = startGen
        wifiTransport.fastDone = false
        wifiTransport.fastJob = scope.launch {
            var ip: String? = null
            var tries = 0
            while (ip == null && tries < 25) {
                ip = withContext(Dispatchers.IO) { wifiTransport.localIp() }
                if (ip == null) {
                    delay(200)
                    tries++
                }
            }
            val addr = ip ?: return@launch
            val server = withContext(Dispatchers.IO) {
                runCatching { ServerSocket(0, 16, InetAddress.getByName(addr)) }.getOrNull()
            } ?: return@launch
            wifiTransport.fastServer = server
            val token = secureToken(16)
            val sessionKey = TransferCrypto.generateKey()
            val encodedKey = TransferCrypto.encodeKey(sessionKey)
            val advertisedStreams = if (myType == "W" || !parallelEnabled) 1 else TransferProtocol.MAX_PARALLEL_STREAMS
            client.sendPayload(
                endpointId,
                Payload.fromBytes("FASTADDR|$addr|${server.localPort}|$token|V2|$advertisedStreams|$encodedKey|R1".toByteArray()),
            )
            wifiTransport.fastActive = true
            try {
                withContext(Dispatchers.IO) { wifiTransport.receiveViaWifi(server, token, sessionKey) }
            } finally {
                wifiTransport.fastActive = false
                val discId = deferredDisconnect
                deferredDisconnect = null
                if (receiving && gen == startGen && (discId != null || !wifiTransport.fastDone)) {
                    recoverReceiving(gen, endpointToDisconnect = endpointId, preserveError = true)
                }
            }
        }
    }

    private suspend fun sendViaWifiTracked(addr: FastAddr): Boolean {
        wifiTransport.fastActive = true
        try {
            return wifiTransport.sendViaWifi(addr, pendingUris)
        } finally {
            wifiTransport.fastActive = false
            val id = deferredDisconnect
            deferredDisconnect = null
            if (id != null && sending && _state.value.stage != Stage.Done) {
                val savedErr = _state.value.error
                recoverDiscovery(savedErr)
            }
        }
    }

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
                            client.sendPayload(ep, Payload.fromBytes("${TransferProtocol.RECEIVED_ACK_PREFIX}$pid".toByteArray()))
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
        val STRATEGY: Strategy = Strategy.P2P_POINT_TO_POINT
    }
}
