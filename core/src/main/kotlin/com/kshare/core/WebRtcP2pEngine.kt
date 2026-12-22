package com.kshare.core

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription

internal data class WebP2pPeer(
    val peerId: String,
    val name: String,
)

internal data class WebP2pIncomingOffer(
    val peerId: String,
    val transferId: String,
    val senderName: String,
    val code: String,
    val fileCount: Int,
)

internal interface WebRtcP2pCallbacks {
    fun onPeersChanged(peers: List<WebP2pPeer>)
    fun onIncomingOffer(offer: WebP2pIncomingOffer)
    fun onTransferStarted(sending: Boolean)
    fun onTransferItemAdded(item: TransferItem)
    fun onTransferItemProgress(id: Long, done: Long, total: Long)
    fun onTransferItemCompleted(id: Long, name: String, size: Long, uri: String?, sending: Boolean)
    fun onTransferAllSent(count: Int)
    fun onTransferEnded(remoteCancel: Boolean, error: String?)
}

internal class WebRtcP2pEngine(
    context: Context,
    private val saver: FileSaver,
    private val cb: WebRtcP2pCallbacks,
) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val random = SecureRandom()
    private val idSeq = AtomicLong(100_000L)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .pingInterval(20, TimeUnit.SECONDS)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS)
            .build()
    }

    private val factory: PeerConnectionFactory by lazy {
        if (rtcInitialized.compareAndSet(false, true)) {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(app)
                    .createInitializationOptions(),
            )
        }
        PeerConnectionFactory.builder().createPeerConnectionFactory()
    }

    private val iceServers: List<PeerConnection.IceServer> by lazy {
        ICE_URLS.map { PeerConnection.IceServer.builder(it).createIceServer() }
    }

    @Volatile private var running = false
    @Volatile private var deviceName = "K-Share"
    @Volatile private var allowIncoming = false
    @Volatile private var myPeerId = ""
    @Volatile private var infoHash = ""

    private val sockets = ConcurrentHashMap<String, WebSocket>()
    private val pendingOffers = ConcurrentHashMap<String, PendingOffer>()
    private val peers = ConcurrentHashMap<String, PeerSession>()

    private var startJob: Job? = null
    private var announceJob: Job? = null
    private var sendJob: Job? = null

    @Volatile private var pendingIncomingPeerId: String? = null
    @Volatile private var pendingIncomingTransferId: String? = null
    @Volatile private var activeSendCancelled = false
    @Volatile private var activeSendPeerId: String? = null
    @Volatile private var activeSendTransferId: String? = null

    private class PendingOffer(
        val pc: PeerConnection,
        val dc: DataChannel,
        val createdAt: Long = System.currentTimeMillis(),
    )

    private class IncomingFileState(
        val itemId: Long,
        val name: String,
        val size: Long,
        val tempFile: File,
        val out: BufferedOutputStream,
        var receivedBytes: Long = 0L,
        var lastUiNs: Long = 0L,
    )

    private class PeerSession(
        val peerId: String,
        @Volatile var name: String = "K-Share",
        @Volatile var pc: PeerConnection,
        @Volatile var dc: DataChannel,
        @Volatile var incomingTransferId: String? = null,
        @Volatile var incomingFile: IncomingFileState? = null,
        val pendingApprovals: ConcurrentHashMap<String, CompletableDeferred<Boolean>> = ConcurrentHashMap(),
    )

    fun start(name: String, acceptIncoming: Boolean) {
        stop()
        deviceName = name.ifBlank { "K-Share" }
        allowIncoming = acceptIncoming
        running = true
        myPeerId = "-KS0001-" + randomId(12)

        startJob = scope.launch {
            val ip = detectPublicIp() ?: return@launch
            if (!running) return@launch
            infoHash = hashTo20Hex("kshare-lan-v1:$ip")
            connectTrackers()
        }
    }

    fun updateDeviceName(name: String) {
        deviceName = name.ifBlank { "K-Share" }
        val hello = JSONObject().put("type", "hello").put("name", deviceName).toString()
        peers.values.forEach { sendText(it.dc, hello) }
    }

    fun stop() {
        running = false
        activeSendCancelled = true
        startJob?.cancel()
        startJob = null
        announceJob?.cancel()
        announceJob = null
        sendJob?.cancel()
        sendJob = null
        pendingIncomingPeerId = null
        pendingIncomingTransferId = null

        sockets.values.forEach { runCatching { it.close(1000, "stop") } }
        sockets.clear()

        val oldOffers = pendingOffers.values.toList()
        pendingOffers.clear()
        val oldPeers = peers.values.toList()
        peers.clear()

        scope.launch {
            oldOffers.forEach {
                runCatching { it.dc.close() }
                runCatching { it.pc.close() }
            }
            oldPeers.forEach { session ->
                cleanupIncomingFile(session)
                session.pendingApprovals.values.forEach { it.complete(false) }
                runCatching { session.dc.close() }
                runCatching { session.pc.close() }
            }
        }
        cb.onPeersChanged(emptyList())
    }

    fun respondIncoming(transferId: String, accept: Boolean) {
        val peerId = pendingIncomingPeerId
        if (peerId == null || pendingIncomingTransferId != transferId) return
        pendingIncomingPeerId = null
        pendingIncomingTransferId = null

        val session = peers[peerId] ?: return
        if (accept) {
            session.incomingTransferId = transferId
            cb.onTransferStarted(sending = false)
            sendText(
                session.dc,
                JSONObject().put("type", "accept-files").put("transferId", transferId).toString(),
            )
        } else {
            sendText(
                session.dc,
                JSONObject().put("type", "decline-files").put("transferId", transferId).toString(),
            )
        }
    }

    fun sendFiles(peerId: String, uris: List<Uri>) {
        val session = peers[peerId]
        if (session == null || session.dc.state() != DataChannel.State.OPEN || uris.isEmpty()) {
            cb.onTransferEnded(remoteCancel = false, error = app.getString(R.string.core_err_connection_failed))
            return
        }

        sendJob?.cancel()
        activeSendCancelled = false
        val transferId = randomId(12)
        activeSendPeerId = peerId
        activeSendTransferId = transferId

        sendJob = scope.launch {
            val files = uris.mapNotNull { resolveFile(it) }
            if (files.isEmpty()) {
                cb.onTransferEnded(remoteCancel = false, error = app.getString(R.string.core_err_no_files_to_send))
                return@launch
            }

            val code = String.format(Locale.US, "%04d", 1000 + random.nextInt(9000))
            val filesJson = JSONArray()
            files.forEach { f ->
                filesJson.put(
                    JSONObject()
                        .put("name", f.name)
                        .put("size", f.size)
                        .put("mime", f.mime)
                        .put("isText", false),
                )
            }

            val approval = CompletableDeferred<Boolean>()
            session.pendingApprovals[transferId] = approval

            sendText(
                session.dc,
                JSONObject()
                    .put("type", "offer-files")
                    .put("transferId", transferId)
                    .put("code", code)
                    .put("files", filesJson)
                    .toString(),
            )

            val accepted = withTimeoutOrNull(45_000L) { approval.await() } ?: false
            session.pendingApprovals.remove(transferId)
            if (!accepted || activeSendCancelled) {
                if (!activeSendCancelled) {
                    cb.onTransferEnded(remoteCancel = true, error = null)
                }
                return@launch
            }

            cb.onTransferStarted(sending = true)
            files.forEach { f ->
                cb.onTransferItemAdded(
                    TransferItem(f.id, f.name, sending = true, total = f.size, uri = f.uri.toString()),
                )
            }

            var sentCount = 0
            val buf = ByteArray(CHUNK_SIZE)
            try {
                for ((idx, f) in files.withIndex()) {
                    if (activeSendCancelled || session.dc.state() != DataChannel.State.OPEN) {
                        throw IllegalStateException("Cancelled")
                    }
                    sendText(
                        session.dc,
                        JSONObject()
                            .put("type", "file-start")
                            .put("transferId", transferId)
                            .put("index", idx)
                            .put("name", f.name)
                            .put("size", f.size)
                            .put("mime", f.mime)
                            .put("isText", false)
                            .toString(),
                    )

                    var sent = 0L
                    var lastUiNs = 0L
                    (app.contentResolver.openInputStream(f.uri) ?: throw IllegalStateException("Unreadable")).use { ins ->
                        while (sent < f.size) {
                            if (activeSendCancelled || session.dc.state() != DataChannel.State.OPEN) {
                                throw IllegalStateException("Cancelled")
                            }
                            while (session.dc.bufferedAmount() >= HIGH_WATER && !activeSendCancelled) {
                                delay(25)
                                if (session.dc.state() != DataChannel.State.OPEN) {
                                    throw IllegalStateException("Closed")
                                }
                            }
                            val toRead = minOf(buf.size.toLong(), f.size - sent).toInt()
                            val n = ins.read(buf, 0, toRead)
                            if (n <= 0) break

                            val chunk = ByteArray(n)
                            System.arraycopy(buf, 0, chunk, 0, n)
                            session.dc.send(DataChannel.Buffer(ByteBuffer.wrap(chunk), true))
                            sent += n

                            val now = System.nanoTime()
                            if (now - lastUiNs > 120_000_000L || sent >= f.size) {
                                lastUiNs = now
                                cb.onTransferItemProgress(f.id, sent, f.size)
                            }
                        }
                    }

                    sendText(
                        session.dc,
                        JSONObject()
                            .put("type", "file-end")
                            .put("transferId", transferId)
                            .put("index", idx)
                            .toString(),
                    )
                    sentCount++
                    cb.onTransferItemCompleted(f.id, f.name, f.size, f.uri.toString(), sending = true)
                }

                activeSendPeerId = null
                activeSendTransferId = null
                cb.onTransferAllSent(sentCount)
            } catch (_: Exception) {
                activeSendPeerId = null
                activeSendTransferId = null
                if (!activeSendCancelled) {
                    cb.onTransferEnded(remoteCancel = false, error = app.getString(R.string.core_err_transfer_failed))
                }
            }
        }
    }

    fun cancelActiveTransfer() {
        activeSendCancelled = true
        val peerId = activeSendPeerId
        val transferId = activeSendTransferId
        activeSendPeerId = null
        activeSendTransferId = null
        if (peerId != null && transferId != null) {
            peers[peerId]?.let { session ->
                sendText(
                    session.dc,
                    JSONObject().put("type", "cancel").put("transferId", transferId).toString(),
                )
            }
        }
        sendJob?.cancel()
        sendJob = null
        peers.values.forEach { cleanupIncomingFile(it) }
    }

    // ---------- Tracker & WebRTC Signaling ----------

    private fun connectTrackers() {
        TRACKERS.forEach { url ->
            val req = Request.Builder().url(url).build()
            val ws = httpClient.newWebSocket(
                req,
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        sockets[url] = webSocket
                        scope.launch { announceOffers(webSocket) }
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        scope.launch { handleTrackerMessage(webSocket, text) }
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        sockets.remove(url, webSocket)
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        sockets.remove(url, webSocket)
                    }
                },
            )
            sockets[url] = ws
        }

        announceJob?.cancel()
        announceJob = scope.launch {
            while (running) {
                delay(25_000L)
                if (!running) break
                val now = System.currentTimeMillis()
                pendingOffers.entries.removeIf { (_, po) ->
                    val expired = now - po.createdAt > 40_000L
                    if (expired) {
                        runCatching { po.dc.close() }
                        runCatching { po.pc.close() }
                    }
                    expired
                }
                sockets.values.forEach { ws -> announceOffers(ws) }
            }
        }
    }

    private suspend fun announceOffers(ws: WebSocket) {
        if (!running || infoHash.isEmpty()) return
        val offersArr = JSONArray()
        repeat(2) {
            val built = createOfferEntry() ?: return@repeat
            offersArr.put(built)
        }
        if (offersArr.length() == 0) return
        val payload = JSONObject()
            .put("action", "announce")
            .put("info_hash", infoHash)
            .put("peer_id", myPeerId)
            .put("numwant", 10)
            .put("uploaded", 0)
            .put("downloaded", 0)
            .put("left", 1)
            .put("offers", offersArr)
            .toString()
        runCatching { ws.send(payload) }
    }

    private suspend fun createOfferEntry(): JSONObject? {
        val iceDone = CompletableDeferred<Unit>()
        val cfg = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        val pc = factory.createPeerConnection(
            cfg,
            object : SimplePeerObserver() {
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {
                    if (state == PeerConnection.IceGatheringState.COMPLETE) iceDone.complete(Unit)
                }
            },
        ) ?: return null

        val dc = pc.createDataChannel("kshare", DataChannel.Init().apply { ordered = true }) ?: run {
            pc.close()
            return null
        }

        val offer = createSdpOffer(pc) ?: run {
            dc.close()
            pc.close()
            return null
        }
        if (!setLocalSdp(pc, offer)) {
            dc.close()
            pc.close()
            return null
        }
        withTimeoutOrNull(1_600L) { iceDone.await() }
        val local = pc.localDescription ?: run {
            dc.close()
            pc.close()
            return null
        }

        val offerId = randomId(16)
        pendingOffers[offerId] = PendingOffer(pc, dc)
        return JSONObject()
            .put("offer_id", offerId)
            .put(
                "offer",
                JSONObject()
                    .put("type", local.type.canonicalForm())
                    .put("sdp", local.description),
            )
    }

    private suspend fun handleTrackerMessage(ws: WebSocket, raw: String) {
        if (!running) return
        val msg = runCatching { JSONObject(raw) }.getOrNull() ?: return
        if (msg.optString("info_hash") != infoHash) return
        val remotePeerId = msg.optString("peer_id")
        if (remotePeerId.isEmpty() || remotePeerId == myPeerId) return

        val offerObj = msg.optJSONObject("offer")
        if (offerObj != null) {
            val existing = peers[remotePeerId]
            if (existing != null && existing.dc.state() == DataChannel.State.OPEN) return

            val offerId = msg.optString("offer_id")
            val offerSdp = offerObj.optString("sdp")
            if (offerId.isEmpty() || offerSdp.isEmpty()) return

            val iceDone = CompletableDeferred<Unit>()
            val cfg = PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            }
            var holderPc: PeerConnection? = null
            val pc = factory.createPeerConnection(
                cfg,
                object : SimplePeerObserver() {
                    override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {
                        if (state == PeerConnection.IceGatheringState.COMPLETE) iceDone.complete(Unit)
                    }

                    override fun onDataChannel(channel: DataChannel?) {
                        val p = holderPc ?: return
                        if (channel != null) setupDataChannel(remotePeerId, p, channel)
                    }
                },
            ) ?: return
            holderPc = pc

            val okRemote = setRemoteSdp(pc, SessionDescription(SessionDescription.Type.OFFER, offerSdp))
            if (!okRemote) {
                pc.close()
                return
            }
            val answer = createSdpAnswer(pc) ?: run {
                pc.close()
                return
            }
            if (!setLocalSdp(pc, answer)) {
                pc.close()
                return
            }
            withTimeoutOrNull(1_600L) { iceDone.await() }
            val local = pc.localDescription ?: run {
                pc.close()
                return
            }

            val reply = JSONObject()
                .put("action", "announce")
                .put("info_hash", infoHash)
                .put("peer_id", myPeerId)
                .put("to_peer_id", remotePeerId)
                .put("offer_id", offerId)
                .put(
                    "answer",
                    JSONObject()
                        .put("type", local.type.canonicalForm())
                        .put("sdp", local.description),
                )
                .toString()
            runCatching { ws.send(reply) }
            return
        }

        val answerObj = msg.optJSONObject("answer")
        if (answerObj != null) {
            val offerId = msg.optString("offer_id")
            val pending = pendingOffers.remove(offerId) ?: return
            val existing = peers[remotePeerId]
            if (existing != null && existing.dc.state() == DataChannel.State.OPEN) {
                runCatching { pending.dc.close() }
                runCatching { pending.pc.close() }
                return
            }
            setupDataChannel(remotePeerId, pending.pc, pending.dc)
            val ansSdp = answerObj.optString("sdp")
            if (ansSdp.isNotEmpty()) {
                setRemoteSdp(pending.pc, SessionDescription(SessionDescription.Type.ANSWER, ansSdp))
            }
        }
    }

    private fun setupDataChannel(remotePeerId: String, pc: PeerConnection, dc: DataChannel) {
        val session = PeerSession(peerId = remotePeerId, pc = pc, dc = dc)
        peers[remotePeerId] = session

        dc.registerObserver(
            object : DataChannel.Observer {
                override fun onBufferedAmountChange(previousAmount: Long) {}

                override fun onStateChange() {
                    val state = dc.state()
                    if (state == DataChannel.State.OPEN) {
                        sendText(dc, JSONObject().put("type", "hello").put("name", deviceName).toString())
                        emitPeers()
                    } else if (state == DataChannel.State.CLOSED || state == DataChannel.State.CLOSING) {
                        if (peers[remotePeerId]?.dc === dc) {
                            peers.remove(remotePeerId)
                            scope.launch {
                                cleanupIncomingFile(session)
                                session.pendingApprovals.values.forEach { it.complete(false) }
                                runCatching { pc.close() }
                            }
                            emitPeers()
                        }
                    }
                }

                override fun onMessage(buffer: DataChannel.Buffer?) {
                    if (buffer == null) return
                    val data = buffer.data
                    val bytes = ByteArray(data.remaining())
                    data.get(bytes)
                    if (!buffer.binary) {
                        val text = String(bytes, StandardCharsets.UTF_8)
                        handleControlJson(session, text)
                    } else {
                        handleBinaryChunk(session, bytes)
                    }
                }
            },
        )
    }

    private fun handleControlJson(session: PeerSession, raw: String) {
        val msg = runCatching { JSONObject(raw) }.getOrNull() ?: return
        when (msg.optString("type")) {
            "hello" -> {
                session.name = msg.optString("name", "K-Share").trim().take(32).ifEmpty { "K-Share" }
                emitPeers()
            }

            "offer-files" -> {
                val transferId = msg.optString("transferId")
                if (!allowIncoming || transferId.isEmpty()) {
                    sendText(
                        session.dc,
                        JSONObject().put("type", "decline-files").put("transferId", transferId).toString(),
                    )
                    return
                }
                pendingIncomingPeerId = session.peerId
                pendingIncomingTransferId = transferId
                val filesArr = msg.optJSONArray("files")
                cb.onIncomingOffer(
                    WebP2pIncomingOffer(
                        peerId = session.peerId,
                        transferId = transferId,
                        senderName = session.name,
                        code = msg.optString("code", "0000"),
                        fileCount = filesArr?.length() ?: 1,
                    ),
                )
            }

            "accept-files", "decline-files" -> {
                val transferId = msg.optString("transferId")
                session.pendingApprovals.remove(transferId)?.complete(msg.optString("type") == "accept-files")
            }

            "file-start" -> {
                val transferId = msg.optString("transferId")
                if (session.incomingTransferId != transferId) return
                cleanupIncomingFile(session)
                val name = FileSaver.sanitizeFileName(msg.optString("name", "file"))
                val size = msg.optLong("size", 0L).coerceAtLeast(0L)
                val itemId = -idSeq.incrementAndGet()
                val tmp = File(app.cacheDir, "kshare_p2p_${System.nanoTime()}.part")
                val out = runCatching { BufferedOutputStream(FileOutputStream(tmp), 64 * 1024) }.getOrNull() ?: return
                session.incomingFile = IncomingFileState(itemId, name, size, tmp, out)
                cb.onTransferItemAdded(TransferItem(itemId, name, sending = false, total = size))
            }

            "file-end" -> {
                val cur = session.incomingFile ?: return
                session.incomingFile = null
                scope.launch {
                    runCatching { cur.out.flush() }
                    runCatching { cur.out.close() }
                    val savedUri = runCatching {
                        FileInputStream(cur.tempFile).use { fis -> saver.save(cur.name, fis) }
                    }.getOrNull()
                    runCatching { cur.tempFile.delete() }
                    if (savedUri != null) {
                        cb.onTransferItemCompleted(
                            id = cur.itemId,
                            name = cur.name,
                            size = cur.receivedBytes,
                            uri = savedUri.toString(),
                            sending = false,
                        )
                    } else {
                        cb.onTransferEnded(remoteCancel = false, error = app.getString(R.string.core_err_save_failed, "P2P"))
                    }
                }
            }

            "cancel" -> {
                cleanupIncomingFile(session)
                session.incomingTransferId = null
                if (activeSendPeerId == session.peerId) {
                    activeSendCancelled = true
                }
                cb.onTransferEnded(remoteCancel = true, error = null)
            }
        }
    }

    private fun handleBinaryChunk(session: PeerSession, bytes: ByteArray) {
        val cur = session.incomingFile ?: return
        runCatching {
            cur.out.write(bytes)
            cur.receivedBytes += bytes.size
            val now = System.nanoTime()
            if (now - cur.lastUiNs > 120_000_000L || cur.receivedBytes >= cur.size) {
                cur.lastUiNs = now
                cb.onTransferItemProgress(cur.itemId, cur.receivedBytes, cur.size)
            }
        }
    }

    private fun cleanupIncomingFile(session: PeerSession) {
        val cur = session.incomingFile ?: return
        session.incomingFile = null
        runCatching { cur.out.close() }
        runCatching { cur.tempFile.delete() }
    }

    private fun emitPeers() {
        val list = peers.values
            .filter { it.dc.state() == DataChannel.State.OPEN }
            .map { WebP2pPeer(it.peerId, it.name) }
        cb.onPeersChanged(list)
    }

    private fun sendText(dc: DataChannel, text: String) {
        if (dc.state() != DataChannel.State.OPEN) return
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        runCatching { dc.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), false)) }
    }

    // ---------- STUN & SDP Yardımcıları ----------

    private suspend fun detectPublicIp(): String? = withContext(Dispatchers.IO) {
        val result = CompletableDeferred<String?>()
        val cfg = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        val pc = factory.createPeerConnection(
            cfg,
            object : SimplePeerObserver() {
                override fun onIceCandidate(candidate: IceCandidate?) {
                    val sdp = candidate?.sdp ?: return
                    if ("typ srflx" !in sdp) return
                    val parts = sdp.split(' ')
                    var ip = parts.getOrNull(4)?.takeIf { it.isNotBlank() } ?: return
                    if (':' in ip) {
                        ip = ip.split(':').take(4).joinToString(":")
                    }
                    result.complete(ip)
                }

                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {
                    if (state == PeerConnection.IceGatheringState.COMPLETE) result.complete(null)
                }
            },
        ) ?: return@withContext null

        try {
            pc.createDataChannel("probe", DataChannel.Init())
            val offer = createSdpOffer(pc)
            if (offer != null) setLocalSdp(pc, offer)
            withTimeoutOrNull(3_000L) { result.await() }
        } finally {
            runCatching { pc.close() }
        }
    }

    private suspend fun createSdpOffer(pc: PeerConnection): SessionDescription? {
        val d = CompletableDeferred<SessionDescription?>()
        pc.createOffer(
            object : SimpleSdpObserver() {
                override fun onCreateSuccess(sdp: SessionDescription?) { d.complete(sdp) }
                override fun onCreateFailure(error: String?) { d.complete(null) }
            },
            MediaConstraints(),
        )
        return withTimeoutOrNull(5_000L) { d.await() }
    }

    private suspend fun createSdpAnswer(pc: PeerConnection): SessionDescription? {
        val d = CompletableDeferred<SessionDescription?>()
        pc.createAnswer(
            object : SimpleSdpObserver() {
                override fun onCreateSuccess(sdp: SessionDescription?) { d.complete(sdp) }
                override fun onCreateFailure(error: String?) { d.complete(null) }
            },
            MediaConstraints(),
        )
        return withTimeoutOrNull(5_000L) { d.await() }
    }

    private suspend fun setLocalSdp(pc: PeerConnection, sdp: SessionDescription): Boolean {
        val d = CompletableDeferred<Boolean>()
        pc.setLocalDescription(
            object : SimpleSdpObserver() {
                override fun onSetSuccess() { d.complete(true) }
                override fun onSetFailure(error: String?) { d.complete(false) }
            },
            sdp,
        )
        return withTimeoutOrNull(5_000L) { d.await() } ?: false
    }

    private suspend fun setRemoteSdp(pc: PeerConnection, sdp: SessionDescription): Boolean {
        val d = CompletableDeferred<Boolean>()
        pc.setRemoteDescription(
            object : SimpleSdpObserver() {
                override fun onSetSuccess() { d.complete(true) }
                override fun onSetFailure(error: String?) { d.complete(false) }
            },
            sdp,
        )
        return withTimeoutOrNull(5_000L) { d.await() } ?: false
    }

    private data class ResolvedSendFile(
        val id: Long,
        val uri: Uri,
        val name: String,
        val size: Long,
        val mime: String,
    )

    private fun resolveFile(uri: Uri): ResolvedSendFile? {
        var name: String? = null
        var size = -1L
        runCatching {
            app.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0) name = c.getString(ni)
                    if (si >= 0) size = c.getLong(si)
                }
            }
        }
        if (size < 0L) {
            size = runCatching {
                app.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }
            }.getOrNull() ?: -1L
        }
        if (size < 0L) return null
        val cleanName = name?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        val mime = app.contentResolver.getType(uri) ?: "application/octet-stream"
        return ResolvedSendFile(-idSeq.incrementAndGet(), uri, cleanName, size, mime)
    }

    private fun hashTo20Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(StandardCharsets.UTF_8))
        return (0 until 10).joinToString("") { i -> String.format(Locale.US, "%02x", digest[i]) }
    }

    private fun randomId(len: Int): String {
        val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        return (1..len).map { chars[random.nextInt(chars.length)] }.joinToString("")
    }

    private open class SimplePeerObserver : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {}
        override fun onIceConnectionReceivingChange(receiving: Boolean) {}
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
        override fun onIceCandidate(candidate: IceCandidate?) {}
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
        override fun onAddStream(stream: MediaStream?) {}
        override fun onRemoveStream(stream: MediaStream?) {}
        override fun onDataChannel(channel: DataChannel?) {}
        override fun onRenegotiationNeeded() {}
        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {}
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }

    private companion object {
        val rtcInitialized = AtomicBoolean(false)
        const val CHUNK_SIZE = 32 * 1024
        const val HIGH_WATER = 1024 * 1024L
        val TRACKERS = listOf(
            "wss://tracker.openwebtorrent.com",
            "wss://tracker.webtorrent.dev",
            "wss://tracker.files.fm:7073/announce",
        )
        val ICE_URLS = listOf(
            "stun:stun.cloudflare.com:3478",
            "stun:stun.l.google.com:19302",
            "stun:stun1.l.google.com:19302",
        )
    }
}
