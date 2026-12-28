package com.kshare.desktop.net

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class DesktopListenEndpoint(
    val ip: String,
    val port: Int,
    val deviceId: String,
)

class DesktopEngine(
    private val settings: DesktopSettings,
    private val statsStore: DesktopStatsStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val resumeStore = DesktopResumeStore()
    private val secureRandom by lazy { SecureRandom() }
    private val myDeviceId: String get() = DesktopIdentity.deviceId

    private val discovery by lazy {
        DesktopLanDiscovery(
            myDeviceId = myDeviceId,
            onPeerFound = ::onLanPeerFound,
            onPeerLost = ::onLanPeerLost,
        )
    }

    private val _state = MutableStateFlow(ShareState())
    val state: StateFlow<ShareState> = _state.asStateFlow()

    private val _listenEndpoint = MutableStateFlow<DesktopListenEndpoint?>(null)
    val listenEndpoint: StateFlow<DesktopListenEndpoint?> = _listenEndpoint.asStateFlow()

    private val _savedFiles = MutableStateFlow<List<ReceivedFile>>(emptyList())
    val savedFiles: StateFlow<List<ReceivedFile>> = _savedFiles.asStateFlow()

    @Volatile private var sending = false
    @Volatile private var receiving = false
    @Volatile private var transferPaused = false
    @Volatile private var startGen = 0
    @Volatile private var cancelAt = 0L
    @Volatile private var lastItemCancelAt = 0L

    private var pendingFiles: List<File> = emptyList()
    private val cancelledItems = ConcurrentHashMap.newKeySet<Long>()
    private val peerLock = Any()
    private val peerOrder = LinkedHashSet<String>()
    private val lanPeers = HashMap<String, LanPeer>()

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

    @Volatile private var activePeerName = "K-Share"
    @Volatile private var activeTransferStartedAt = 0L

    private val transport = DesktopV3Transport(
        scope = scope,
        resumeStore = resumeStore,
        downloadDir = { settings.state.value.downloadDir },
        state = _state,
        cancelledItems = cancelledItems,
        isSending = { sending },
        isReceiving = { receiving },
        isPaused = { transferPaused },
        isParallelEnabled = { settings.state.value.parallelEnabled },
        getCancelAt = { cancelAt },
        getLastItemCancelAt = { lastItemCancelAt },
        sendControlMessage = ::sendControlMessage,
        onFail = ::fail,
        onClearPause = { transferPaused = false },
        onSendCompleted = { completedCount ->
            recordActiveStats(success = true, isSend = true)
            _state.update { s ->
                s.copy(
                    stage = ShareStage.Done,
                    sentCount = completedCount,
                    paused = false,
                    transfers = s.transfers.map {
                        if (it.sending && !it.finished) it.copy(finished = true, done = it.total) else it
                    },
                )
            }
        },
        onSendAbortedEmpty = { scope.launch { cancelTransfer() } },
        onSendFailedRecover = { errMsg ->
            recordActiveStats(success = false, isSend = true)
            recoverDiscovery(errMsg)
        },
        onSendPartialDone = { completedCount, errMsg ->
            recordActiveStats(success = false, isSend = true)
            _state.update { s -> s.copy(stage = ShareStage.Done, sentCount = completedCount, paused = false) }
            fail(errMsg)
        },
    )

    init {
        refreshSavedFiles()
    }

    fun refreshSavedFiles() {
        scope.launch(Dispatchers.IO) {
            val dir = settings.state.value.downloadDir
            val list = dir.listFiles()
                ?.filter { it.isFile && !it.name.endsWith(".part") }
                ?.sortedByDescending { it.lastModified() }
                ?.take(40)
                ?.map { ReceivedFile(it.name, it, it.length(), it.lastModified()) }
                .orEmpty()
            _savedFiles.value = list
        }
    }

    fun startReceiving() {
        reset()
        receiving = true
        scope.launch(Dispatchers.IO) { resumeStore.cleanupExpired() }
        val gen = startGen
        _state.update { it.copy(stage = ShareStage.Advertising) }
        startLanControlServer(gen)
    }

    fun startDiscovery() {
        reset()
        sending = true
        discovery.startDiscovery()
        _state.update { it.copy(stage = ShareStage.Discovering) }
    }

    fun sendTo(peerId: String, files: List<File>) {
        val valid = files.filter { it.isFile && it.canRead() }
        if (valid.isEmpty()) return

        val target = synchronized(peerLock) { lanPeers[peerId] }
        if (target == null) {
            recoverDiscovery("Device is no longer available on LAN.")
            return
        }

        errorClearJob?.cancel()
        cancelledItems.clear()
        lastItemCancelAt = 0L
        transferPaused = false
        pendingFiles = valid
        activePeerName = target.name
        _state.update {
            it.copy(
                stage = ShareStage.Connecting,
                outgoingCode = null,
                transfers = emptyList(),
                error = null,
                paused = false,
            )
        }
        connectViaLan(target)
    }

    fun accept() {
        val req = _state.value.incoming ?: return
        _state.update { it.copy(incoming = null) }
        if (req.endpointId.startsWith(DesktopProtocol.LAN_ENDPOINT_PREFIX)) {
            lanAcceptDeferred?.complete(true)
        }
    }

    fun trustAndAccept() {
        val req = _state.value.incoming ?: return
        DesktopTrustedKeyStore.markPendingTrust(req.deviceId, req.name)
        accept()
    }

    fun decline() {
        val req = _state.value.incoming ?: return
        _state.update { it.copy(incoming = null) }
        if (req.endpointId.startsWith(DesktopProtocol.LAN_ENDPOINT_PREFIX)) {
            lanAcceptDeferred?.complete(false)
        }
    }

    fun togglePause() {
        if (_state.value.stage != ShareStage.Transferring) return
        transferPaused = !transferPaused
        _state.update { it.copy(paused = transferPaused) }
        sendControlMessage(if (transferPaused) DesktopProtocol.PAUSE_MSG else DesktopProtocol.RESUME_MSG)
    }

    fun cancelItem(id: Long) {
        val existing = _state.value.transfers.firstOrNull { it.id == id } ?: return
        if (existing.finished) return
        lastItemCancelAt = System.currentTimeMillis()
        cancelledItems.add(id)
        _state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == id }) }
        sendControlMessage("${DesktopProtocol.CANCEL_ITEM_PREFIX}$id")
        transport.closeSocketForItem(id, delayMs = 180L)
        if (sending && _state.value.transfers.isEmpty() && _state.value.stage == ShareStage.Transferring) {
            cancelTransfer()
        }
    }

    fun cancelTransfer() {
        sendControlMessage(DesktopProtocol.CANCEL_MSG)
        endTransfer(remote = false)
    }

    fun stopAll() {
        reset()
        scope.cancel()
    }

    private fun reset() {
        startGen++
        transferPaused = false
        errorClearJob?.cancel()
        errorClearJob = null
        transport.closeAll()
        closeLanServer()
        closeLanSession()
        discovery.stopAll()
        sending = false
        receiving = false
        cancelledItems.clear()
        synchronized(peerLock) {
            peerOrder.clear()
            lanPeers.clear()
        }
        _state.update { ShareState(received = it.received) }
    }

    private fun onLanPeerFound(peer: LanPeer) {
        if (!sending) return
        synchronized(peerLock) {
            lanPeers[peer.deviceId] = peer
            peerOrder.add(peer.deviceId)
        }
        if (_state.value.stage == ShareStage.Discovering || _state.value.stage == ShareStage.Idle) {
            publishPeers()
        }
    }

    private fun onLanPeerLost(deviceId: String) {
        synchronized(peerLock) {
            lanPeers.remove(deviceId)
            peerOrder.remove(deviceId)
        }
        if (_state.value.stage == ShareStage.Discovering) {
            publishPeers()
        }
    }

    private fun publishPeers() {
        val list = synchronized(peerLock) { peerOrder.mapNotNull { lanPeers[it] } }
        _state.update { it.copy(peers = list) }
    }

    private fun startLanControlServer(gen: Int) {
        closeLanServer()
        lanServerJob = scope.launch(Dispatchers.IO) {
            var ip: String? = null
            var tries = 0
            while (ip == null && tries < 15 && receiving && gen == startGen) {
                ip = DesktopLanDiscovery.findLocalLanIp()
                if (ip == null) {
                    delay(300L)
                    tries++
                }
            }
            val bindIp = ip ?: return@launch
            if (!receiving || gen != startGen) return@launch

            val server = runCatching { ServerSocket(0, 8, InetAddress.getByName(bindIp)) }.getOrNull() ?: return@launch
            if (!receiving || gen != startGen) {
                runCatching { server.close() }
                return@launch
            }

            lanControlServer = server
            _listenEndpoint.value = DesktopListenEndpoint(bindIp, server.localPort, myDeviceId)
            discovery.startAdvertising(settings.state.value.deviceName, server.localPort)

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

            val hs = DesktopHandshake.performServerHandshake(
                inp = inp,
                out = out,
                writeLock = lanControlWriteLock,
                myDeviceId = myDeviceId,
                random = secureRandom,
            ) ?: return

            activePeerName = hs.peerName
            val autoAccepted = settings.isTrustedOrAutoAccept(hs.peerDeviceId)
            val accepted = if (autoAccepted) {
                true
            } else {
                val deferred = CompletableDeferred<Boolean>()
                lanAcceptDeferred = deferred
                _state.update {
                    it.copy(
                        incoming = IncomingRequest(
                            endpointId = "${DesktopProtocol.LAN_ENDPOINT_PREFIX}$sessionId",
                            name = hs.peerName,
                            code = hs.authDigits,
                            deviceId = hs.peerDeviceId,
                        ),
                    )
                }
                val res = withTimeoutOrNull(60_000L) { deferred.await() } ?: false
                lanAcceptDeferred = null
                res
            }

            if (!accepted || !receiving || gen != startGen) {
                _state.update { it.copy(incoming = null) }
                synchronized(lanControlWriteLock) {
                    out.writeInt(DesktopProtocol.LAN_STATUS_REJECT)
                    out.flush()
                }
                return
            }

            DesktopTrustedKeyStore.consumePendingTrust(hs.peerDeviceId)?.let { pendingName ->
                if (hs.peerIdentityPub.isNotEmpty()) {
                    DesktopTrustedKeyStore.pin(hs.peerDeviceId, pendingName.ifBlank { hs.peerName }, hs.peerIdentityPub)
                }
            }

            val bindIp = DesktopLanDiscovery.findLocalLanIp() ?: return
            val dataServer = runCatching { ServerSocket(0, 16, InetAddress.getByName(bindIp)) }.getOrNull() ?: return
            transport.fastServer = dataServer
            transport.fastDone = false
            transferPaused = false
            activeTransferStartedAt = System.currentTimeMillis()
            val token = secureToken(16)
            val streams = if (settings.state.value.parallelEnabled) DesktopProtocol.MAX_PARALLEL_STREAMS else 1

            discovery.stopAdvertising()
            cancelledItems.clear()
            lastItemCancelAt = 0L
            _state.update {
                it.copy(
                    stage = ShareStage.Transferring,
                    incoming = null,
                    outgoingCode = null,
                    error = null,
                    transfers = emptyList(),
                    paused = false,
                )
            }

            synchronized(lanControlWriteLock) {
                out.writeInt(DesktopProtocol.LAN_STATUS_ACCEPT)
                out.writeInt(dataServer.localPort)
                out.writeUTF(token)
                out.writeInt(streams)
                out.flush()
            }

            startedTransfer = true
            socket.soTimeout = DesktopProtocol.LAN_PING_TIMEOUT_MS
            val controlReader = scope.launch(Dispatchers.IO) { readLanControlLoop(inp) }
            lanPingJob = startLanPingLoop()
            transport.fastActive = true
            try {
                transport.receiveViaWifi(dataServer, token, hs.sessionKey)
                val finishedAll = _state.value.transfers.any { it.finished }
                recordActiveStats(success = finishedAll, isSend = false)
                refreshSavedFiles()
            } finally {
                transport.fastActive = false
                lanPingJob?.cancel()
                lanPingJob = null
                controlReader.cancel()
            }
        } catch (_: Exception) {
            _state.update { it.copy(incoming = null) }
        } finally {
            lanAcceptDeferred?.complete(false)
            lanAcceptDeferred = null
            closeLanSession(expectedSocket = socket)
            if (startedTransfer && receiving && gen == startGen) {
                recoverReceiving(gen)
            }
        }
    }

    private fun connectViaLan(target: LanPeer) {
        closeLanSession()
        lanSessionJob = scope.launch(Dispatchers.IO) {
            val sock = Socket()
            val connected = try {
                sock.connect(InetSocketAddress(target.host, target.port), DesktopProtocol.LAN_CONNECT_TIMEOUT_MS)
                true
            } catch (_: Exception) {
                runCatching { sock.close() }
                false
            }
            if (!connected) {
                onLanPeerLost(target.deviceId)
                if (sending) recoverDiscovery("Could not connect to ${target.name}.")
                return@launch
            }

            lanSessionActive = true
            lanControlSocket = sock
            var fastAddr: FastAddr? = null
            var controlInp: DataInputStream? = null

            try {
                sock.tcpNoDelay = true
                sock.soTimeout = 65_000
                val out = DataOutputStream(BufferedOutputStream(sock.getOutputStream()))
                val inp = DataInputStream(BufferedInputStream(sock.getInputStream()))
                lanControlOut = out
                controlInp = inp

                val hs = DesktopHandshake.performClientHandshake(
                    inp = inp,
                    out = out,
                    writeLock = lanControlWriteLock,
                    myDeviceId = myDeviceId,
                    myDeviceName = settings.state.value.deviceName,
                    expectedPeerDeviceId = target.deviceId,
                    random = secureRandom,
                    onAuthDigits = { digits ->
                        if (sending && _state.value.stage == ShareStage.Connecting) {
                            _state.update { it.copy(outgoingCode = digits) }
                        }
                    },
                ) ?: return@launch

                val status = inp.readInt()
                if (status != DesktopProtocol.LAN_STATUS_ACCEPT) return@launch

                val dataPort = inp.readInt()
                val dataToken = inp.readUTF()
                val maxStreams = inp.readInt().coerceIn(1, DesktopProtocol.MAX_PARALLEL_STREAMS)
                fastAddr = FastAddr(target.host, dataPort, dataToken, maxStreams, hs.sessionKey)
            } catch (_: Exception) {
                fastAddr = null
            }

            val addr = fastAddr
            if (addr == null) {
                closeLanSession(expectedSocket = sock)
                if (sending) recoverDiscovery("Connection was declined or failed.")
                return@launch
            }

            discovery.stopDiscovery()
            transferPaused = false
            activeTransferStartedAt = System.currentTimeMillis()
            _state.update {
                it.copy(
                    stage = ShareStage.Transferring,
                    incoming = null,
                    outgoingCode = null,
                    error = null,
                    paused = false,
                )
            }

            val reader = controlInp?.let { inp ->
                sock.soTimeout = DesktopProtocol.LAN_PING_TIMEOUT_MS
                scope.launch(Dispatchers.IO) { readLanControlLoop(inp) }
            }
            lanPingJob = startLanPingLoop()

            transport.fastActive = true
            val ok = try {
                transport.sendViaWifi(addr, pendingFiles)
            } finally {
                transport.fastActive = false
            }
            lanPingJob?.cancel()
            lanPingJob = null
            reader?.cancel()

            if (!ok && sending) {
                closeLanSession(expectedSocket = sock)
                recoverDiscovery("Transfer failed to start.")
            } else {
                delay(1_500L)
                closeLanSession(expectedSocket = sock)
            }
        }
    }

    private fun startLanPingLoop(): Job = scope.launch(Dispatchers.IO) {
        while (lanSessionActive) {
            delay(DesktopProtocol.LAN_PING_INTERVAL_MS)
            val out = lanControlOut ?: break
            val ok = runCatching {
                synchronized(lanControlWriteLock) {
                    out.writeUTF(DesktopProtocol.LAN_PING_MSG)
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
                when {
                    msg == DesktopProtocol.LAN_PING_MSG -> Unit
                    msg == DesktopProtocol.CANCEL_MSG -> endTransfer(remote = true)
                    msg == DesktopProtocol.PAUSE_MSG -> {
                        if (_state.value.stage == ShareStage.Transferring) {
                            transferPaused = true
                            _state.update { it.copy(paused = true) }
                        }
                    }
                    msg == DesktopProtocol.RESUME_MSG -> {
                        if (_state.value.stage == ShareStage.Transferring) {
                            transferPaused = false
                            _state.update { it.copy(paused = false) }
                        }
                    }
                    msg == DesktopProtocol.FAST_DONE_MSG -> transport.markDone()
                    msg.startsWith(DesktopProtocol.CANCEL_ITEM_PREFIX) -> {
                        msg.removePrefix(DesktopProtocol.CANCEL_ITEM_PREFIX).toLongOrNull()?.let { pid ->
                            lastItemCancelAt = System.currentTimeMillis()
                            cancelledItems.add(pid)
                            _state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == pid }) }
                            transport.closeSocketForItem(pid, delayMs = 150L)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            if (lanSessionActive && !transport.fastDone && _state.value.stage == ShareStage.Transferring) {
                transport.onLinkLost()
            }
        }
    }

    private fun sendControlMessage(msg: String) {
        val out = lanControlOut ?: return
        if (!lanSessionActive) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                synchronized(lanControlWriteLock) {
                    out.writeUTF(msg)
                    out.flush()
                }
            }
        }
    }

    private fun endTransfer(remote: Boolean) {
        cancelAt = System.currentTimeMillis()
        transferPaused = false
        val wasSending = sending
        transport.closeAll()
        closeLanSession()
        cancelledItems.clear()
        _state.update {
            it.copy(
                stage = ShareStage.Idle,
                incoming = null,
                outgoingCode = null,
                transfers = emptyList(),
                error = null,
                paused = false,
            )
        }
        scope.launch {
            if (!remote) delay(350L)
            if (wasSending) startDiscovery() else startReceiving()
            if (remote) setError("Transfer was canceled by the other device.")
        }
    }

    private fun recoverDiscovery(errorMsg: String? = null) {
        if (!sending) return
        startDiscovery()
        if (errorMsg != null && System.currentTimeMillis() - cancelAt >= 2_500L) {
            setError(errorMsg)
        }
    }

    private fun recoverReceiving(gen: Int) {
        scope.launch {
            delay(1_200L)
            if (!receiving || gen != startGen) return@launch
            val savedError = _state.value.error
            startReceiving()
            if (savedError != null) setError(savedError)
        }
    }

    private fun recordActiveStats(success: Boolean, isSend: Boolean) {
        if (!settings.state.value.statsEnabled) return
        val items = _state.value.transfers
        val bytes = items.sumOf { if (it.finished) it.total else it.done }
        val duration = (System.currentTimeMillis() - activeTransferStartedAt).coerceAtLeast(1L)
        statsStore.recordTransfer(
            peerName = activePeerName,
            bytes = bytes,
            durationMs = duration,
            success = success,
            sampleFileName = items.firstOrNull()?.name,
            sending = isSend,
        )
    }

    private fun setError(message: String?) {
        errorClearJob?.cancel()
        errorClearJob = null
        val text = message?.takeIf { it.isNotBlank() }
        _state.update { it.copy(error = text) }
        if (text != null) {
            errorClearJob = scope.launch {
                delay(DesktopProtocol.ERROR_DISPLAY_MS)
                _state.update { s -> if (s.error == text) s.copy(error = null) else s }
            }
        }
    }

    private fun fail(message: String?) {
        if (System.currentTimeMillis() - cancelAt < 2_500L) return
        setError(message ?: "Unknown transfer error.")
    }

    private fun closeLanServer() {
        lanServerJob?.cancel()
        lanServerJob = null
        val srv = lanControlServer
        lanControlServer = null
        _listenEndpoint.value = null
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

    private fun secureToken(length: Int): String = buildString(length) {
        repeat(length) {
            append(DesktopProtocol.TOKEN_CHARS[secureRandom.nextInt(DesktopProtocol.TOKEN_CHARS.length)])
        }
    }
}
