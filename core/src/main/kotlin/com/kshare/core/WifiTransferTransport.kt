package com.kshare.core

import android.content.Context
import android.net.Uri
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
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Doğrudan Wi-Fi TCP aktarım motoru (V3E Resumable, V2E, V2 ve V1 uyumlu).
 */
internal class WifiTransferTransport(
    private val app: Context,
    private val scope: CoroutineScope,
    private val saver: FileSaver,
    private val resumeStore: ResumeStore,
    private val myType: String,
    private val state: MutableStateFlow<ShareState>,
    private val cancelledItems: MutableSet<Long>,
    private val isSending: () -> Boolean,
    private val isReceiving: () -> Boolean,
    private val isPaused: () -> Boolean,
    private val isParallelEnabled: () -> Boolean,
    private val getCancelAt: () -> Long,
    private val getLastItemCancelAt: () -> Long,
    private val setLastItemCancelAt: (Long) -> Unit,
    private val sendControlMessage: (String) -> Unit,
    private val displayName: (Uri) -> String,
    private val onFail: (String?) -> Unit,
    private val onClearPause: () -> Unit,
    private val onSendCompleted: (Int) -> Unit,
    private val onSendAbortedEmpty: () -> Unit,
    private val onSendFailedRecover: (String?) -> Unit,
    private val onSendPartialDone: (Int, String?) -> Unit,
) {
    @Volatile var fastServer: ServerSocket? = null
    @Volatile var fastDone = false
    @Volatile var fastActive = false
    var fastJob: Job? = null

    private val fastSockets = ConcurrentHashMap.newKeySet<Socket>()
    private val activeItemSockets = ConcurrentHashMap<Long, Socket>()
    private var fastIdSeq = 0L

    fun markDone() {
        fastDone = true
        runCatching { fastServer?.close() }
    }

    fun closeSocketForItem(id: Long, delayMs: Long) {
        val sock = activeItemSockets.remove(id) ?: return
        scope.launch(Dispatchers.IO) {
            delay(delayMs)
            runCatching { sock.close() }
        }
    }

    fun onLinkLost() {
        if (fastDone) return
        fastSockets.toList().forEach { runCatching { it.close() } }
        runCatching { fastServer?.close() }
    }

    fun closeAll() {
        fastDone = true
        fastJob?.cancel()
        fastJob = null
        runCatching { fastServer?.close() }
        fastServer = null
        activeItemSockets.clear()
        fastSockets.toList().forEach { runCatching { it.close() } }
        fastSockets.clear()
    }

    fun localIp(): String? {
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

    private fun updateItem(id: Long, block: (TransferItem) -> TransferItem) {
        state.update { s -> s.copy(transfers = s.transfers.map { if (it.id == id) block(it) else it }) }
    }

    suspend fun receiveViaWifi(
        server: ServerSocket,
        token: String,
        sessionKey: SecretKeySpec,
    ) = coroutineScope {
        val activeWorkers = AtomicInteger(0)
        val receivedFileCounter = AtomicInteger(0)
        val workerJobs = ArrayList<Job>()
        try {
            server.soTimeout = 15_000
            while (!server.isClosed && !fastDone && isReceiving()) {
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
                        socket.soTimeout = TransferProtocol.DATA_READ_TIMEOUT_MS
                        val rawIn = DataInputStream(BufferedInputStream(socket.getInputStream(), 256 * 1024))
                        val rawOut = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 64 * 1024))
                        if (rawIn.readUTF() != token) return@launch

                        val header = rawIn.readInt()
                        state.update { it.copy(linkQuality = 3) }

                        if (header == TransferProtocol.V3E_STREAM_MAGIC) {
                            receiveViaWifiV3(
                                socket = socket,
                                rawIn = rawIn,
                                rawOut = rawOut,
                                sessionKey = sessionKey,
                                receivedFileCounter = receivedFileCounter,
                                onTrack = { fid, res ->
                                    currentFileId = fid
                                    currentResume = res
                                },
                            )
                            return@launch
                        }

                        isV2Stream = header == TransferProtocol.V2_STREAM_MAGIC ||
                            header == TransferProtocol.V2E_STREAM_MAGIC

                        if (!isV2Stream) {
                            if (header <= 0 || header > TransferProtocol.MAX_FILES_PER_SESSION) {
                                throw IOException("Geçersiz V1 dosya sayısı: $header")
                            }
                            repeat(header) {
                                val rawName = rawIn.readUTF()
                                val size = rawIn.readLong()
                                val name = TransferProtocol.validateIncomingFileHeader(
                                    rawName,
                                    size,
                                    receivedFileCounter.incrementAndGet(),
                                )
                                val id = -(++fastIdSeq)
                                currentFileId = id
                                activeItemSockets[id] = socket
                                state.update {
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
                                state.update { s ->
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

                        val streamIn = if (header == TransferProtocol.V2E_STREAM_MAGIC) {
                            val salt = ByteArray(TransferCrypto.SALT_BYTES)
                            rawIn.readFully(salt)
                            DataInputStream(TransferCrypto.ChunkedGcmInputStream(rawIn, sessionKey, salt))
                        } else {
                            rawIn
                        }

                        while (!fastDone && isReceiving()) {
                            val id = streamIn.readLong()
                            if (id == 0L) break
                            val rawName = streamIn.readUTF()
                            val size = streamIn.readLong()
                            val name = TransferProtocol.validateIncomingFileHeader(
                                rawName,
                                size,
                                receivedFileCounter.incrementAndGet(),
                            )
                            if (id in cancelledItems) {
                                runCatching {
                                    rawOut.write(TransferProtocol.V2_CANCEL_BYTE)
                                    rawOut.flush()
                                }
                                delay(120)
                                return@launch
                            }

                            currentFileId = id
                            activeItemSockets[id] = socket
                            state.update { s ->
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
                                state.update { s ->
                                    s.copy(
                                        transfers = s.transfers.map {
                                            if (it.id == id) it.copy(done = size, total = size, finished = true, uri = uri.toString()) else it
                                        },
                                        received = listOf(ReceivedFile(name, uri.toString(), System.currentTimeMillis())) + s.received,
                                    )
                                }
                            }
                        }
                        rawOut.writeInt(TransferProtocol.V2_ACK_OK)
                        rawOut.flush()
                    } catch (e: Exception) {
                        val cid = currentFileId
                        val res = currentResume
                        val explicitItemCancel = cid != null && cid in cancelledItems
                        if (explicitItemCancel) {
                            if (res != null) resumeStore.discard(res)
                            state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == cid }) }
                        } else {
                            if (res != null) resumeStore.releaseKeepPartial(res)
                            val isAnyCancel = waitIfItemCancelled(cid)
                            if (isAnyCancel) {
                                if (cid != null) {
                                    state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == cid }) }
                                }
                            } else if (!fastDone && System.currentTimeMillis() - getCancelAt() >= 2500) {
                                if (isV2Stream) {
                                    runCatching {
                                        DataOutputStream(socket.getOutputStream()).apply {
                                            writeInt(TransferProtocol.V2_ACK_ERROR)
                                            flush()
                                        }
                                    }
                                }
                                android.util.Log.e("KShare", "Wi-Fi receive failed: ${e.javaClass.simpleName}: ${e.message}", e)
                                onFail(app.getString(R.string.core_err_wifi_interrupted, "Alıcı: ${e.javaClass.simpleName}: ${e.message.orEmpty()}"))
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
        receivedFileCounter: AtomicInteger,
        onTrack: (Long?, ResumeSession?) -> Unit,
    ) {
        val c2sSalt = ByteArray(TransferCrypto.SALT_BYTES)
        rawIn.readFully(c2sSalt)
        val s2cSalt = TransferCrypto.randomSalt()
        rawOut.write(s2cSalt)
        rawOut.flush()

        val encIn = DataInputStream(TransferCrypto.ChunkedGcmInputStream(rawIn, sessionKey, c2sSalt))
        val encOut = DataOutputStream(TransferCrypto.ChunkedGcmOutputStream(rawOut, sessionKey, s2cSalt))

        val chunkBuf = ByteArray(TransferProtocol.RESUME_CHUNK_BYTES)
        val chunkDigest = MessageDigest.getInstance("SHA-256")
        val expectedChunkHash = ByteArray(32)
        val expectedFullHash = ByteArray(32)

        while (!fastDone && isReceiving()) {
            socket.soTimeout = TransferProtocol.DATA_READ_TIMEOUT_MS
            val id = encIn.readLong()
            if (id == 0L) break

            val rawName = encIn.readUTF()
            val size = encIn.readLong()
            val name = TransferProtocol.validateIncomingFileHeader(
                rawName,
                size,
                receivedFileCounter.incrementAndGet(),
            )
            val quickHash = encIn.readUTF()
            val chunkSize = encIn.readInt().coerceIn(64 * 1024, TransferProtocol.RESUME_CHUNK_BYTES)

            if (id in cancelledItems) {
                encOut.writeLong(-1L)
                encOut.flush()
                continue
            }

            val session = resumeStore.prepareReceive(quickHash, size, chunkSize)
            onTrack(id, session)
            activeItemSockets[id] = socket

            state.update { s ->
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
                    if (chunkOff == TransferProtocol.V3_KEEPALIVE_OFFSET) continue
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

            socket.soTimeout = TransferProtocol.FINALIZE_TIMEOUT_MS
            encIn.readFully(expectedFullHash)
            val actualFullHash = fullDigest?.digest() ?: resumeStore.computeFileSha256(session.partFile)
            if (!MessageDigest.isEqual(actualFullHash, expectedFullHash)) {
                resumeStore.discard(session)
                onTrack(null, null)
                encOut.writeInt(TransferProtocol.V3_FILE_HASH_MISMATCH)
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
                state.update { s ->
                    s.copy(
                        transfers = s.transfers.map {
                            if (it.id == id) it.copy(done = size, total = size, finished = true, uri = savedUri.toString()) else it
                        },
                        received = listOf(ReceivedFile(name, savedUri.toString(), System.currentTimeMillis())) + s.received,
                    )
                }
            }

            encOut.writeInt(TransferProtocol.V3_FILE_OK)
            encOut.flush()
        }

        encOut.writeInt(TransferProtocol.V2_ACK_OK)
        encOut.flush()
    }

    private suspend fun waitIfItemCancelled(cid: Long?): Boolean {
        if (cid != null && cid in cancelledItems) return true
        if (System.currentTimeMillis() - getLastItemCancelAt() < 2000L) return true
        repeat(20) {
            delay(50)
            if (cid != null && cid in cancelledItems) return true
            if (System.currentTimeMillis() - getLastItemCancelAt() < 2000L) return true
            if (System.currentTimeMillis() - getCancelAt() < 2500L) return true
        }
        return false
    }

    suspend fun sendViaWifi(addr: FastAddr, pendingUris: List<Uri>): Boolean = withContext(Dispatchers.IO) {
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
        state.update { it.copy(transfers = items, linkQuality = 3) }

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
            sendControlMessage(TransferProtocol.FAST_DONE_MSG)

            if (completedCount > 0) {
                onClearPause()
                onSendCompleted(completedCount)
            } else if (isSending()) {
                onSendAbortedEmpty()
            }
        } catch (e: Exception) {
            runCatching { probe.close() }
            onClearPause()
            val completedCount = sentCounter.get()
            android.util.Log.w(
                "KShare",
                "Wi-Fi gönderim istisnası (tamamlanan=$completedCount): ${e.javaClass.simpleName}: ${e.message}",
            )
            if (completedCount > 0) {
                val errMsg = app.getString(R.string.core_err_wifi_interrupted, e.message ?: e.javaClass.simpleName)
                onSendPartialDone(completedCount, errMsg)
            } else if (isSending()) {
                val now = System.currentTimeMillis()
                val errMsg = if (now - getLastItemCancelAt() >= 2000L) {
                    app.getString(R.string.core_err_wifi_interrupted, e.message ?: e.javaClass.simpleName)
                } else {
                    null
                }
                withContext(Dispatchers.Main.immediate) {
                    onSendFailedRecover(errMsg)
                }
            }
        }
        true
    }

    private fun computeWorkerCount(files: List<QueuedFile>, peerMaxStreams: Int): Int {
        if (!isParallelEnabled() || myType == "W" || peerMaxStreams <= 1 || files.size <= 1) return 1
        val allLarge = files.all { it.size >= TransferProtocol.LARGE_FILE_BYTES }
        val target = if (allLarge) 2 else TransferProtocol.MAX_PARALLEL_STREAMS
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
        val chunkBuf = ByteArray(TransferProtocol.RESUME_CHUNK_BYTES)
        val chunkDigest = MessageDigest.getInstance("SHA-256")

        while (isSending()) {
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
                socket.soTimeout = TransferProtocol.DATA_READ_TIMEOUT_MS

                val rawOut = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 256 * 1024))
                val rawIn = DataInputStream(BufferedInputStream(socket.getInputStream(), 64 * 1024))

                val c2sSalt = TransferCrypto.randomSalt()
                rawOut.writeUTF(addr.token)
                rawOut.writeInt(TransferProtocol.V3E_STREAM_MAGIC)
                rawOut.write(c2sSalt)
                rawOut.flush()

                val s2cSalt = ByteArray(TransferCrypto.SALT_BYTES)
                rawIn.readFully(s2cSalt)

                val encOut = DataOutputStream(TransferCrypto.ChunkedGcmOutputStream(rawOut, aesKey, c2sSalt))
                val encIn = DataInputStream(TransferCrypto.ChunkedGcmInputStream(rawIn, aesKey, s2cSalt))

                while (isSending()) {
                    val f = retryFile?.also { retryFile = null } ?: queue.poll() ?: break
                    if (f.id in cancelledItems) continue

                    currentFile = f
                    bytesSentOnCurrent = false
                    activeItemSockets[f.id] = socket
                    socket.soTimeout = TransferProtocol.DATA_READ_TIMEOUT_MS

                    val quickHash = resumeStore.computeQuickFingerprint(f.uri, f.size)
                    encOut.writeLong(f.id)
                    encOut.writeUTF(f.name)
                    encOut.writeLong(f.size)
                    encOut.writeUTF(quickHash)
                    encOut.writeInt(TransferProtocol.RESUME_CHUNK_BYTES)
                    encOut.flush()

                    val resumeOffset = encIn.readLong()
                    if (resumeOffset < 0L) {
                        cancelledItems.add(f.id)
                        state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == f.id }) }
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
                            while (isPaused() && isSending() && f.id !in cancelledItems) {
                                encOut.writeLong(TransferProtocol.V3_KEEPALIVE_OFFSET)
                                encOut.flush()
                                delay(1_500L)
                            }
                            if (!isSending()) return
                            if (f.id in cancelledItems) throw ItemCancelledException()

                            val targetLen = minOf(TransferProtocol.RESUME_CHUNK_BYTES.toLong(), f.size - sent).toInt()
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
                    socket.soTimeout = TransferProtocol.FINALIZE_TIMEOUT_MS
                    val fullHash = fullDigest?.digest() ?: resumeStore.computeUriSha256(f.uri, f.size)
                    encOut.write(fullHash)
                    encOut.flush()

                    val fileStatus = encIn.readInt()
                    if (fileStatus == TransferProtocol.V3_FILE_HASH_MISMATCH) {
                        throw IOException("Alıcıda SHA-256 bütünlük doğrulaması eşleşmedi (${f.name})")
                    }
                    if (fileStatus != TransferProtocol.V3_FILE_OK) {
                        throw IOException("Alıcı dosyayı onaylamadı (kod=$fileStatus)")
                    }

                    updateItem(f.id) { it.copy(done = f.size, finished = true) }
                    sentCounter.incrementAndGet()
                    activeItemSockets.remove(f.id)
                    currentFile = null
                }

                socket.soTimeout = TransferProtocol.FINALIZE_TIMEOUT_MS
                encOut.writeLong(0L)
                encOut.flush()
                val ack = try {
                    encIn.readInt()
                } catch (e: EOFException) {
                    throw IOException("Alıcı bağlantıyı tamamlanma onayı göndermeden kapattı", e)
                } catch (e: SocketTimeoutException) {
                    throw IOException("Alıcının dosyaları kaydetme onayı zaman aşımına uğradı", e)
                }
                if (ack != TransferProtocol.V2_ACK_OK) {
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

                if (!isSending() || System.currentTimeMillis() - getCancelAt() < 2500L) return

                if (e is EOFException && !bytesSentOnCurrent && handshakeRetries < 1) {
                    handshakeRetries++
                    if (cf != null) retryFile = cf
                    delay(200L)
                    continue
                }

                if (cid != null && waitIfItemCancelled(cid)) {
                    cancelledItems.add(cid)
                    state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == cid }) }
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

        while (isSending()) {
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
                socket.soTimeout = TransferProtocol.FINALIZE_TIMEOUT_MS
                val rawOut = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 256 * 1024))
                val inp = DataInputStream(socket.getInputStream())
                rawIn = inp

                rawOut.writeUTF(addr.token)
                val aesKey = addr.aesKey
                val out = if (aesKey != null) {
                    val salt = TransferCrypto.randomSalt()
                    rawOut.writeInt(TransferProtocol.V2E_STREAM_MAGIC)
                    rawOut.write(salt)
                    rawOut.flush()
                    DataOutputStream(TransferCrypto.ChunkedGcmOutputStream(rawOut, aesKey, salt))
                } else {
                    rawOut.writeInt(TransferProtocol.V2_STREAM_MAGIC)
                    rawOut
                }

                while (isSending()) {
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
                            while (isPaused() && isSending() && f.id !in cancelledItems) {
                                delay(250L)
                            }
                            if (f.id in cancelledItems) throw ItemCancelledException()
                            if (runCatching { inp.available() > 0 }.getOrDefault(false)) {
                                cancelledItems.add(f.id)
                                setLastItemCancelAt(System.currentTimeMillis())
                                state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == f.id }) }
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
                if (ack != TransferProtocol.V2_ACK_OK) {
                    if (ack == TransferProtocol.V2_ACK_ERROR) {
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

                if (!isSending() || System.currentTimeMillis() - getCancelAt() < 2500L) return

                if (cid != null && (peerSentCancelByte || waitIfItemCancelled(cid))) {
                    cancelledItems.add(cid)
                    state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == cid }) }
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
            state.update { it.copy(transfers = items, linkQuality = 3) }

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

            onSendCompleted(files.size)
        } catch (e: Exception) {
            onFail(app.getString(R.string.core_err_wifi_interrupted, e.message.orEmpty()))
        } finally {
            fastSockets.remove(socket)
            runCatching { socket.close() }
        }
        return true
    }
}
