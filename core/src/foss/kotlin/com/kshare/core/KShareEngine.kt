package com.kshare.core

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Network
import android.net.Uri
import android.provider.OpenableColumns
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
    private val cancelledItems = ConcurrentHashMap.newKeySet<Long>()

    private val peerOrder = LinkedHashSet<String>()
    private val lanPeers = HashMap<String, LanPeer>()
    private val directLanPeers = HashMap<String, DirectLanTarget>()

    @Volatile private var startGen = 0
    private var errorClearJob: Job? = null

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
        },
        onSendAbortedEmpty = { scope.launch { cancelTransfer() } },
        onSendFailedRecover = { errMsg -> recoverDiscovery(errMsg) },
        onSendPartialDone = { completedCount, errMsg ->
            _state.update { s -> s.copy(stage = Stage.Done, sentCount = completedCount, paused = false) }
            fail(errMsg)
        },
    )

    private fun secureToken(length: Int): String = buildString(length) {
        repeat(length) {
            append(TransferProtocol.TOKEN_CHARS[secureRandom.nextInt(TransferProtocol.TOKEN_CHARS.length)])
        }
    }

    private fun publishPeers() {
        val merged = peerOrder.mapNotNull { devId ->
            val lan = lanPeers[devId]
            val direct = directLanPeers[devId]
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
        if (deviceId !in directLanPeers) {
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

    private fun sendControlMessage(msg: String) {
        val lanOut = lanControlOut ?: return
        if (!lanSessionActive) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                synchronized(lanControlWriteLock) {
                    lanOut.writeUTF(msg)
                    lanOut.flush()
                }
            }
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

    private fun recoverReceiving(gen: Int, preserveError: Boolean = true) {
        scope.launch {
            delay(TransferProtocol.DISCONNECT_SETTLE_MS)
            if (!receiving || gen != startGen) return@launch
            val savedError = if (preserveError) _state.value.error else null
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
        _state.update { s -> if (s.stage == Stage.Idle) s.copy(stage = Stage.Advertising) else s }
        startLanControlServer(gen)
    }

    fun startDiscovery() {
        reset()
        sending = true
        lanTouched = true
        lanDiscovery.onWifiNetworkChanged(latestWifiNetwork)
        lanDiscovery.startDiscovery()
        wifi.start()
        _state.update { s -> if (s.stage == Stage.Idle) s.copy(stage = Stage.Discovering) else s }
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
        errorClearJob?.cancel()
        cancelledItems.clear()
        lastItemCancelAt = 0L
        transferPaused = false
        pendingUris = uris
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

        when {
            lanPeer != null -> connectViaLan(
                host = lanPeer.host,
                port = lanPeer.port,
                peerDeviceId = lanPeer.deviceId,
            )
            directPeer != null -> connectViaLan(
                host = directPeer.host,
                port = directPeer.port,
                peerDeviceId = directPeer.deviceId,
            )
            else -> recoverDiscovery(app.getString(R.string.core_err_connection_failed))
        }
    }

    fun confirmOutgoing() {}
    fun declineOutgoing() { cancelTransfer() }

    fun accept() {
        val req = _state.value.incoming ?: return
        _state.update { it.copy(incoming = null) }
        if (req.endpointId.startsWith(TransferProtocol.LAN_ENDPOINT_PREFIX)) {
            lanAcceptDeferred?.complete(true)
        }
    }

    fun decline() {
        val req = _state.value.incoming ?: return
        _state.update { it.copy(incoming = null) }
        if (req.endpointId.startsWith(TransferProtocol.LAN_ENDPOINT_PREFIX)) {
            lanAcceptDeferred?.complete(false)
        }
    }

    fun cancelItem(id: Long) {
        val existing = _state.value.transfers.firstOrNull { it.id == id } ?: return
        if (existing.finished) return
        lastItemCancelAt = System.currentTimeMillis()
        cancelledItems.add(id)
        _state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == id }) }
        sendControlMessage("${TransferProtocol.CANCEL_ITEM_PREFIX}$id")
        wifiTransport.closeSocketForItem(id, delayMs = 180L)
        if (sending && _state.value.transfers.isEmpty() && _state.value.stage == Stage.Transferring) {
            cancelTransfer()
        }
    }

    private fun onRemoteCancelItem(id: Long) {
        lastItemCancelAt = System.currentTimeMillis()
        cancelledItems.add(id)
        _state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == id }) }
        wifiTransport.closeSocketForItem(id, delayMs = 150L)
    }

    fun cancelTransfer() {
        sendControlMessage(TransferProtocol.CANCEL_MSG)
        endTransfer(remote = false)
    }

    private fun onRemoteCancel() {
        endTransfer(remote = true)
    }

    private fun endTransfer(remote: Boolean) {
        cancelAt = System.currentTimeMillis()
        transferPaused = false
        val wasSending = sending
        wifiTransport.closeAll()
        closeLanSession()
        cancelledItems.clear()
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
        transferPaused = false
        errorClearJob?.cancel()
        errorClearJob = null
        wifiTransport.closeAll()
        closeLanServer()
        closeLanSession()
        if (lanTouched) lanDiscovery.stopAll()
        sending = false
        receiving = false
        cancelledItems.clear()
        peerOrder.clear()
        lanPeers.clear()
        directLanPeers.clear()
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
                    if (!receiving || gen != startGen || lanSessionActive) {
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
                if (sending) {
                    recoverDiscovery(app.getString(R.string.core_err_connection_failed))
                }
                return@launch
            }

            lanSessionActive = true
            lanControlSocket = connectResult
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
                if (sending) {
                    recoverDiscovery(app.getString(R.string.core_err_connection_failed))
                }
                return@launch
            }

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
                recoverDiscovery(app.getString(R.string.core_err_connection_failed))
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

    private suspend fun sendViaWifiTracked(addr: FastAddr): Boolean {
        wifiTransport.fastActive = true
        return try {
            wifiTransport.sendViaWifi(addr, pendingUris)
        } finally {
            wifiTransport.fastActive = false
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
}
