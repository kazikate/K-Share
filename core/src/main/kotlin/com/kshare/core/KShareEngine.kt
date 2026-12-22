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
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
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
)

private data class QueuedFile(
    val id: Long,
    val uri: Uri,
    val name: String,
    val size: Long,
)

private class ItemCancelledException : Exception()

/**
 * Quick Share tarzı aktarım.
 * Eşleşme ve adres alışverişi Nearby ile, güvenilir cihaz doğrulaması ECDSA challenge-response ile,
 * dosya akışı mümkünse aynı Wi-Fi ağı üzerinden AES-256-GCM şifreli paralel TCP (V2E) ile yapılır.
 */
class KShareEngine(context: Context, var deviceName: String) {

    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("kshare", 0)
    private val client: ConnectionsClient = Nearby.getConnectionsClient(app)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val saver = FileSaver(app)
    private val wifi = WifiKeeper(app)
    private val secureRandom = SecureRandom()

    private val myType: String =
        if (app.packageManager.hasSystemFeature(PackageManager.FEATURE_WATCH)) "W" else "P"

    /** Paralel aktarım tercihi (saatte daima 1 akış kullanılır). */
    @Volatile var parallelEnabled: Boolean = true

    /** Kurulum başına sabit kriptografik cihaz kimliği. */
    private val myUid: String = prefs.getString("uid", null)?.takeIf { it.isNotBlank() }
        ?: secureToken(12).also {
            prefs.edit().putString("uid", it).apply()
        }

    private val myDeviceId: String get() = "$myType:$myUid"

    private val _state = MutableStateFlow(ShareState())
    val state: StateFlow<ShareState> = _state.asStateFlow()

    @Volatile private var sending = false
    @Volatile private var receiving = false
    private var pendingUris: List<Uri> = emptyList()
    private var activeEndpoint: String? = null
    private var outgoingTotal = 0
    private val names = HashMap<Long, String>()
    private val incomingFiles = HashMap<Long, Payload>()
    private val outgoing = HashSet<Long>()
    private val peerKeys = HashMap<String, String>()
    private val peerLastSeen = HashMap<String, Long>()
    private var startJob: Job? = null
    /** Wi-Fi (TCP) aktarımı sürerken true. Nearby bağlantısı kopsa bile aktarım bozulmasın. */
    @Volatile private var fastActive = false
    /** Devam eden dosya kaydı sayısı: kayıt bitmeden radyo sıfırlanmasın. */
    private val savingCount = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile private var deferredDisconnect: String? = null
    /** Her reset()te artar; eski başlatma denemelerinin geç gelen callback'leri yok sayılır. */
    @Volatile private var startGen = 0
    private var discoveryRefreshJob: Job? = null
    private var errorClearJob: Job? = null
    private var pendingRetryJob: Job? = null
    private var retryPeerDeferred: CompletableDeferred<String>? = null
    private var retryTargetKey: String? = null
    private var retryOldPeerId: String? = null

    // Kriptografik güvenilir cihaz doğrulama durumu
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
    /** Gönderici tarafında, daha önce güvenilen alıcının kimliği doğrulanana kadar aktarımı bekletir. */
    private var outgoingAuthGate: CompletableDeferred<Boolean>? = null

    // Wi-Fi (doğrudan şifreli paralel TCP) yolu
    private var fastAddr: CompletableDeferred<FastAddr>? = null
    private var fastJob: Job? = null
    @Volatile private var fastServer: ServerSocket? = null
    @Volatile private var fastDone = false
    private val fastSockets = ConcurrentHashMap.newKeySet<Socket>()
    private val activeItemSockets = ConcurrentHashMap<Long, Socket>()
    private val cancelledItems = ConcurrentHashMap.newKeySet<Long>()
    private var fastIdSeq = 0L

    /** Son iptalin zamanı: iptalin yol açtığı (soket kapandı, payload iptal edildi) hatalar gösterilmez. */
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

    /** Eşleşme adına cihaz tipi ve sabit kimlik eklenir ("~k:W:abc123..." saat, "~k:P:xyz789..." telefon). */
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

    /** Ham "8007: STATUS_RADIO_ERROR" yerine ne yapılacağını söyleyen metin. */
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
        startAdvertisingWithRetry(attempt = 0, gen = startGen)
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
                        // stopAllEndpoints() burada yok: açık bir bağlantıyı koparıp 8007'yi büyütüyordu
                        client.stopAdvertising()
                        startAdvertisingWithRetry(attempt + 1, gen)
                    } else {
                        fail(describeNearbyError(e))
                    }
                }
        }
    }

    fun startDiscovery() {
        reset()
        sending = true
        wifi.start()
        startDiscoveryWithRetry(attempt = 0, gen = startGen)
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
                    } else {
                        fail(describeNearbyError(e))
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
        val targetKey = peerKeys[peerId]
        pendingUris = uris
        fastAddr = CompletableDeferred()
        _state.update { it.copy(stage = Stage.Connecting, outgoingCode = null, transfers = emptyList(), error = null) }
        requestPeerConnection(peerId, targetKey, allowRetry = true)
    }

    private fun requestPeerConnection(
        peerId: String,
        targetKey: String?,
        allowRetry: Boolean,
        radioAttempt: Int = 0,
    ) {
        val options = ConnectionOptions.Builder()
            .setConnectionType(ConnectionType.NON_DISRUPTIVE)
            .build()
        client.requestConnection(advName(), peerId, connectionCallback, options)
            .addOnFailureListener { e ->
                val isUnknown = e.message?.contains("8011") == true ||
                    e.message?.contains("STATUS_ENDPOINT_UNKNOWN") == true
                if (!isUnknown && isRetryableRadioError(e) && radioAttempt < MAX_RADIO_RETRIES &&
                    sending && _state.value.stage == Stage.Connecting
                ) {
                    // Geçici radyo hatası (8007): kısa bekleyip aynı uç noktaya tekrar dene
                    pendingRetryJob?.cancel()
                    pendingRetryJob = scope.launch {
                        delay(RADIO_RETRY_BACKOFF_MS * (radioAttempt + 1))
                        if (sending && _state.value.stage == Stage.Connecting) {
                            requestPeerConnection(peerId, targetKey, allowRetry, radioAttempt + 1)
                        }
                    }
                } else if (allowRetry && isUnknown && sending && _state.value.stage == Stage.Connecting) {
                    retryUnknownEndpoint(peerId, targetKey)
                } else {
                    val now = System.currentTimeMillis()
                    peerKeys.values.forEach { peerLastSeen[it] = now }
                    _state.update { s -> s.copy(stage = Stage.Discovering, outgoingCode = null) }
                    setError(
                        if (isUnknown) app.getString(R.string.core_err_connection_failed) else describeNearbyError(e),
                    )
                    startDiscoveryRefresh()
                }
            }
    }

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
                val now = System.currentTimeMillis()
                peerKeys.values.forEach { peerLastSeen[it] = now }
                _state.update { s -> s.copy(stage = Stage.Discovering, outgoingCode = null) }
                setError(app.getString(R.string.core_err_connection_failed))
                startDiscoveryRefresh()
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
        client.acceptConnection(req.endpointId, payloadCallback)
    }

    fun decline() {
        val req = _state.value.incoming ?: return
        _state.update { it.copy(incoming = null) }
        pendingAuthDigits.remove(req.endpointId)
        pendingPeerKeys.remove(req.endpointId)
        pendingPeerNames.remove(req.endpointId)
        client.rejectConnection(req.endpointId)
    }

    /** Kuyruktaki veya o an aktarılan tek bir dosyayı diğerlerini bozmadan iptal eder. */
    fun cancelItem(id: Long) {
        val existing = _state.value.transfers.firstOrNull { it.id == id } ?: return
        if (existing.finished) return
        lastItemCancelAt = System.currentTimeMillis()
        cancelledItems.add(id)
        _state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == id }) }

        activeEndpoint?.let { ep ->
            runCatching { client.sendPayload(ep, Payload.fromBytes("$CANCEL_ITEM_PREFIX$id".toByteArray())) }
        }

        if (id in outgoing) {
            runCatching { client.cancelPayload(id) }
            outgoing.remove(id)
            outgoingTotal = (outgoingTotal - 1).coerceAtLeast(0)
            if (outgoing.isEmpty()) {
                val doneCount = _state.value.transfers.count { it.finished }
                if (doneCount > 0) {
                    _state.update { it.copy(stage = Stage.Done, sentCount = doneCount) }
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
                if (receiving) {
                    runCatching {
                        sockToClose.getOutputStream().apply {
                            write(V2_CANCEL_BYTE)
                            flush()
                        }
                    }
                    delay(180)
                } else {
                    delay(250)
                }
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
        _state.update { it.copy(stage = Stage.Idle, incoming = null, outgoingCode = null, linkQuality = 0, error = null) }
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
        startGen++
        deferredDisconnect = null
        startJob?.cancel()
        startJob = null
        discoveryRefreshJob?.cancel()
        discoveryRefreshJob = null
        errorClearJob?.cancel()
        errorClearJob = null
        clearRetry()
        clearAuthState()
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
        cancelledItems.clear()
        peerKeys.clear()
        peerLastSeen.clear()
        pendingAuthDigits.clear()
        pendingPeerKeys.clear()
        pendingPeerNames.clear()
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
                client.stopDiscovery()
                client.stopAdvertising()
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
                    val now = System.currentTimeMillis()
                    peerKeys.values.forEach { peerLastSeen[it] = now }
                    _state.update { s -> s.copy(stage = Stage.Discovering, outgoingCode = null) }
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
            // Bluetooth bağlantısı Wi-Fi aktarımı sürerken kopabilir. Radyoyu burada sıfırlamak
            // soketi kapatıp gönderen ekranı %99'da bırakıyordu; aktarım bitince yeniden başlat.
            if (fastActive && (sending || receiving)) {
                deferredDisconnect = id
                return
            }
            val interrupted = _state.value.stage == Stage.Transferring &&
                (outgoing.isNotEmpty() || incomingFiles.isNotEmpty())
            // Bağlantı biter bitmez radyoyu yeniden başlatmak 8007 (radyo hatası) üretiyordu:
            // Bluetooth/Wi-Fi'nin oturması için kısa bir süre tanı.
            when {
                receiving -> restartAfterDisconnect(id, receiver = true)
                sending && _state.value.stage != Stage.Done -> restartAfterDisconnect(id, receiver = false)
            }
            if (interrupted) fail(app.getString(R.string.core_err_disconnected))
        }
    }

    private fun restartAfterDisconnect(endpointId: String, receiver: Boolean) {
        scope.launch {
            delay(DISCONNECT_SETTLE_MS)
            // Alınan dosya hâlâ kaydediliyorsa (saatte yavaş olabiliyor) bitmesini bekle:
            // reset() Nearby'yi durdurup kaydı ve satırın "bitti" olmasını bozabiliyordu
            var waited = 0L
            while (savingCount.get() > 0 && waited < SAVE_WAIT_MAX_MS) {
                delay(200)
                waited += 200
            }
            // Bu arada başka bir uç noktayla yeni bağlantı kurulduysa radyoya dokunma
            val other = activeEndpoint
            if (other != null && other != endpointId) return@launch
            if (receiver && receiving) startReceiving()
            if (!receiver && sending && _state.value.stage != Stage.Done) startDiscovery()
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
        if (receiving) startReceiving()
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(id: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> payload.asBytes()?.let { bytes ->
                    val s = String(bytes)
                    when {
                        s == CANCEL_MSG -> onRemoteCancel()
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
                                fastAddr?.complete(FastAddr(p[1], port, p[3], isV2, maxStreams, aesKey))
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

    // ---------- Wi-Fi (doğrudan şifreli paralel TCP V2E + V2/V1 uyumlu) yolu ----------

    private fun startFastServer(endpointId: String) {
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
                Payload.fromBytes("FASTADDR|$addr|${server.localPort}|$token|V2|$advertisedStreams|$encodedKey".toByteArray()),
            )
            fastActive = true
            try {
                withContext(Dispatchers.IO) { receiveViaWifi(server, token, sessionKey) }
            } finally {
                fastActive = false
                val id = deferredDisconnect
                deferredDisconnect = null
                if (id != null && receiving) restartAfterDisconnect(id, receiver = true)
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
            server.soTimeout = 20_000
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
                    var isV2Stream = false
                    try {
                        socket.tcpNoDelay = true
                        socket.receiveBufferSize = 1 shl 20
                        socket.soTimeout = 30_000
                        val rawIn = DataInputStream(BufferedInputStream(socket.getInputStream(), 1 shl 16))
                        val rawOut = DataOutputStream(socket.getOutputStream())
                        if (rawIn.readUTF() != token) return@launch

                        val header = rawIn.readInt()
                        isV2Stream = header == V2_STREAM_MAGIC || header == V2E_STREAM_MAGIC
                        _state.update { it.copy(linkQuality = 3) }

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
                        // V2 ACK is sent only after the end marker was received and every
                        // file has been fully written, closed and published by FileSaver.
                        rawOut.writeInt(V2_ACK_OK)
                        rawOut.flush()
                    } catch (e: Exception) {
                        val cid = currentFileId
                        val isItemCancel = waitIfItemCancelled(cid)
                        if (isItemCancel) {
                            if (cid != null) {
                                _state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == cid }) }
                            }
                        } else if (!fastDone && System.currentTimeMillis() - cancelAt >= 2500) {
                            // Tell the sender that the receiver failed instead of silently
                            // closing the socket and making the sender report a blank EOF.
                            runCatching {
                                DataOutputStream(socket.getOutputStream()).apply {
                                    // Legacy V1 expects 1 on success; V2 uses explicit magic ACKs.
                                    writeInt(if (isV2Stream) V2_ACK_ERROR else 0)
                                    flush()
                                }
                            }
                            android.util.Log.e("KShare", "Wi-Fi receive failed: ${e.javaClass.simpleName}: ${e.message}", e)
                            fail(app.getString(R.string.core_err_wifi_interrupted, "Alıcı: ${e.javaClass.simpleName}: ${e.message.orEmpty()}"))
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

    private suspend fun waitIfItemCancelled(cid: Long?): Boolean {
        if (cid != null && cid in cancelledItems) return true
        if (System.currentTimeMillis() - lastItemCancelAt < 2000L) return true
        repeat(30) {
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
                restartAfterDisconnect(id, receiver = false)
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
                        runSendWorkerV2(addr, queue, sentCounter, initial)
                    }
                }
                jobs.awaitAll()
            }

            val completedCount = sentCounter.get()
            activeEndpoint?.let { ep ->
                runCatching { client.sendPayload(ep, Payload.fromBytes(FAST_DONE_MSG.toByteArray())) }
            }

            if (completedCount > 0) {
                // Tüm işçiler hatasız döndü: iptal edilmeyen her dosya karşıya ulaştı.
                // Arayüzde %98-99'da asılı kalan satır bırakma.
                _state.update { s ->
                    s.copy(
                        stage = Stage.Done,
                        sentCount = completedCount,
                        transfers = s.transfers.map {
                            if (it.sending && !it.finished) it.copy(finished = true, done = it.total) else it
                        },
                    )
                }
                val endpoint = activeEndpoint
                scope.launch {
                    delay(1500)
                    if (endpoint != null) client.disconnectFromEndpoint(endpoint)
                }
            } else if (sending) {
                scope.launch { cancelTransfer() }
            }
        } catch (e: Exception) {
            runCatching { probe.close() }
            val completedCount = sentCounter.get()
            android.util.Log.w(
                "KShare",
                "Wi-Fi gönderim istisnası (tamamlanan=$completedCount): ${e.javaClass.simpleName}: ${e.message}",
            )
            if (completedCount > 0) {
                // Some sockets may have received a valid ACK before another socket failed.
                // Preserve only those confirmed files; never turn unacknowledged rows green.
                _state.update { s -> s.copy(stage = Stage.Done, sentCount = completedCount) }
                fail(app.getString(R.string.core_err_wifi_interrupted, e.message ?: e.javaClass.simpleName))
                val endpoint = activeEndpoint
                scope.launch {
                    delay(1500)
                    if (endpoint != null) client.disconnectFromEndpoint(endpoint)
                }
            } else if (sending) {
                val now = System.currentTimeMillis()
                peerKeys.values.forEach { peerLastSeen[it] = now }
                _state.update { it.copy(stage = Stage.Discovering, outgoingCode = null, transfers = emptyList()) }
                if (now - lastItemCancelAt >= 2000L) {
                    fail(app.getString(R.string.core_err_wifi_interrupted, e.message ?: e.javaClass.simpleName))
                }
                startDiscoveryRefresh()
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

    private suspend fun runSendWorkerV2(
        addr: FastAddr,
        queue: ConcurrentLinkedQueue<QueuedFile>,
        sentCounter: AtomicInteger,
        initialSocket: Socket?,
    ) {
        var reusableSocket = initialSocket
        val buf = ByteArray(64 * 1024)
        // Keep files provisional until the receiver confirms the whole stream.
        val completedOnThisSocket = ArrayList<QueuedFile>()

        while (sending) {
            if (queue.isEmpty() && reusableSocket == null) break

            val socket = reusableSocket ?: Socket().also { s ->
                s.connect(InetSocketAddress(addr.ip, addr.port), 4000)
            }
            reusableSocket = null
            fastSockets.add(socket)

            var currentItemId: Long? = null
            var rawIn: java.io.InputStream? = null
            try {
                socket.tcpNoDelay = true
                socket.sendBufferSize = 1 shl 20
                // Saving/publishing a large file on the watch can take longer than 30s.
                socket.soTimeout = 120_000
                val rawOut = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 1 shl 16))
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

                // End marker is part of the V2 (possibly encrypted) stream. The ACK is
                // deliberately read from the raw socket because the receiver sends it
                // outside the encrypted stream, after MediaStore publication.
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

            _state.update { it.copy(stage = Stage.Done, sentCount = files.size) }
            val endpoint = activeEndpoint
            scope.launch {
                delay(1500)
                if (endpoint != null) client.disconnectFromEndpoint(endpoint)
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
                    // Gönderen Nearby'nin son SUCCESS bildirimini kaçırsa bile bitişi bilsin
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
        const val CANCEL_MSG = "KSHARE_CANCEL"
        const val CANCEL_ITEM_PREFIX = "KSHARE_CANCEL_ITEM|"
        const val FAST_DONE_MSG = "KSHARE_FAST_DONE"
        const val RECEIVED_ACK_PREFIX = "KSHARE_RECEIVED|"
        const val IDENTITY_PREFIX = "KSHARE_ID|"
        const val AUTH_CHALLENGE_PREFIX = "KSHARE_AUTH_CHALLENGE|"
        const val AUTH_RESPONSE_PREFIX = "KSHARE_AUTH_RESPONSE|"
        const val AUTH_TIMEOUT_MS = 6_000L
        const val V2_STREAM_MAGIC = -2
        const val V2E_STREAM_MAGIC = -3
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
