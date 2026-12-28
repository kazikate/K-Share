package com.kshare.desktop.net

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.InetSocketAddress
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

internal class DesktopV3Transport(
    private val scope: CoroutineScope,
    private val resumeStore: DesktopResumeStore,
    private val downloadDir: () -> File,
    private val state: MutableStateFlow<ShareState>,
    private val cancelledItems: MutableSet<Long>,
    private val isSending: () -> Boolean,
    private val isReceiving: () -> Boolean,
    private val isPaused: () -> Boolean,
    private val isParallelEnabled: () -> Boolean,
    private val getCancelAt: () -> Long,
    private val getLastItemCancelAt: () -> Long,
    private val sendControlMessage: (String) -> Unit,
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

    private val fastSockets = ConcurrentHashMap.newKeySet<Socket>()
    private val activeItemSockets = ConcurrentHashMap<Long, Socket>()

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
        runCatching { fastServer?.close() }
        fastServer = null
        activeItemSockets.clear()
        fastSockets.toList().forEach { runCatching { it.close() } }
        fastSockets.clear()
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
        val receivedCounter = AtomicInteger(0)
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
                    var currentResume: DesktopResumeSession? = null
                    var isV2Stream = false
                    try {
                        socket.tcpNoDelay = true
                        socket.receiveBufferSize = 1 shl 20
                        socket.soTimeout = DesktopProtocol.DATA_READ_TIMEOUT_MS
                        val rawIn = DataInputStream(BufferedInputStream(socket.getInputStream(), 256 * 1024))
                        val rawOut = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 64 * 1024))
                        if (rawIn.readUTF() != token) return@launch

                        val header = rawIn.readInt()
                        if (header == DesktopProtocol.V3E_STREAM_MAGIC) {
                            receiveV3(
                                socket = socket,
                                rawIn = rawIn,
                                rawOut = rawOut,
                                sessionKey = sessionKey,
                                receivedCounter = receivedCounter,
                                onTrack = { fid, res ->
                                    currentFileId = fid
                                    currentResume = res
                                },
                            )
                            return@launch
                        }

                        isV2Stream = header == DesktopProtocol.V2_STREAM_MAGIC ||
                            header == DesktopProtocol.V2E_STREAM_MAGIC
                        if (!isV2Stream) throw IOException("Unsupported stream protocol: $header")

                        receiveV2(
                            socket = socket,
                            rawIn = rawIn,
                            rawOut = rawOut,
                            encrypted = header == DesktopProtocol.V2E_STREAM_MAGIC,
                            sessionKey = sessionKey,
                            receivedCounter = receivedCounter,
                            onTrackId = { currentFileId = it },
                        )
                    } catch (e: Exception) {
                        val cid = currentFileId
                        val res = currentResume
                        if (cid != null && cid in cancelledItems) {
                            if (res != null) resumeStore.discard(res)
                            state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == cid }) }
                        } else {
                            if (res != null) resumeStore.releaseKeepPartial(res)
                            if (waitIfItemCancelled(cid)) {
                                if (cid != null) {
                                    state.update { s -> s.copy(transfers = s.transfers.filterNot { it.id == cid }) }
                                }
                            } else if (!fastDone && System.currentTimeMillis() - getCancelAt() >= 2500L) {
                                if (isV2Stream) {
                                    runCatching {
                                        DataOutputStream(socket.getOutputStream()).apply {
                                            writeInt(DesktopProtocol.V2_ACK_ERROR)
                                            flush()
                                        }
                                    }
                                }
                                onFail("Transfer interrupted: ${e.message ?: e.javaClass.simpleName}")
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

    private suspend fun receiveV3(
        socket: Socket,
        rawIn: DataInputStream,
        rawOut: DataOutputStream,
        sessionKey: SecretKeySpec,
        receivedCounter: AtomicInteger,
        onTrack: (Long?, DesktopResumeSession?) -> Unit,
    ) {
        val c2sSalt = ByteArray(DesktopCrypto.SALT_BYTES)
        rawIn.readFully(c2sSalt)
        val s2cSalt = DesktopCrypto.randomSalt()
        rawOut.write(s2cSalt)
        rawOut.flush()

        val encIn = DataInputStream(DesktopCrypto.ChunkedGcmInputStream(rawIn, sessionKey, c2sSalt))
        val encOut = DataOutputStream(DesktopCrypto.ChunkedGcmOutputStream(rawOut, sessionKey, s2cSalt))

        val chunkBuf = ByteArray(DesktopProtocol.RESUME_CHUNK_BYTES)
        val chunkDigest = MessageDigest.getInstance("SHA-256")
        val expectedChunkHash = ByteArray(32)
        val expectedFullHash = ByteArray(32)

        while (!fastDone && isReceiving()) {
            socket.soTimeout = DesktopProtocol.DATA_READ_TIMEOUT_MS
            val id = encIn.readLong()
            if (id == 0L) break

            val rawName = encIn.readUTF()
            val size = encIn.readLong()
            val name = DesktopProtocol.validateIncomingFileHeader(rawName, size, receivedCounter.incrementAndGet())
            val quickHash = encIn.readUTF()
            val chunkSize = encIn.readInt().coerceIn(64 * 1024, DesktopProtocol.RESUME_CHUNK_BYTES)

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
                    s.copy(transfers = s.transfers.map { if (it.id == id) it.copy(done = session.resumeOffset, total = size) else it })
                } else {
                    s.copy(transfers = s.transfers + TransferItem(id, name, sending = false, done = session.resumeOffset, total = size))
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
                    if (chunkOff == DesktopProtocol.V3_KEEPALIVE_OFFSET) continue
                    val chunkLen = encIn.readInt()
                    if (chunkOff != written || chunkLen <= 0 || chunkLen > chunkBuf.size || written + chunkLen > size) {
                        throw IOException("Invalid chunk header (off=$chunkOff, len=$chunkLen)")
                    }
                    encIn.readFully(expectedChunkHash)
                    encIn.readFully(chunkBuf, 0, chunkLen)

                    chunkDigest.reset()
                    chunkDigest.update(chunkBuf, 0, chunkLen)
                    if (!MessageDigest.isEqual(chunkDigest.digest(), expectedChunkHash)) {
                        throw IOException("Chunk SHA-256 mismatch ($name)")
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

            socket.soTimeout = DesktopProtocol.FINALIZE_TIMEOUT_MS
            encIn.readFully(expectedFullHash)
            val actualFullHash = fullDigest?.digest() ?: resumeStore.computeFileSha256(session.partFile)
            if (!MessageDigest.isEqual(actualFullHash, expectedFullHash)) {
                resumeStore.discard(session)
                onTrack(null, null)
                encOut.writeInt(DesktopProtocol.V3_FILE_HASH_MISMATCH)
                encOut.flush()
                throw IOException("File SHA-256 verification failed ($name)")
            }

            val savedFile = resumeStore.finalizeToDownloadDir(session.partFile, downloadDir(), name)
            resumeStore.discard(session)
            activeItemSockets.remove(id)
            onTrack(null, null)

            if (id !in cancelledItems) {
                state.update { s ->
                    s.copy(
                        transfers = s.transfers.map {
                            if (it.id == id) it.copy(done = size, total = size, finished = true, file = savedFile) else it
                        },
                        received = listOf(ReceivedFile(savedFile.name, savedFile, size, System.currentTimeMillis())) + s.received,
                    )
                }
            }

            encOut.writeInt(DesktopProtocol.V3_FILE_OK)
            encOut.flush()
        }

        encOut.writeInt(DesktopProtocol.V2_ACK_OK)
        encOut.flush()
    }

    private suspend fun receiveV2(
        socket: Socket,
        rawIn: DataInputStream,
        rawOut: DataOutputStream,
        encrypted: Boolean,
        sessionKey: SecretKeySpec,
        receivedCounter: AtomicInteger,
        onTrackId: (Long?) -> Unit,
    ) {
        val streamIn = if (encrypted) {
            val salt = ByteArray(DesktopCrypto.SALT_BYTES)
            rawIn.readFully(salt)
            DataInputStream(DesktopCrypto.ChunkedGcmInputStream(rawIn, sessionKey, salt))
        } else {
            rawIn
        }

        while (!fastDone && isReceiving()) {
            val id = streamIn.readLong()
            if (id == 0L) break
            val rawName = streamIn.readUTF()
            val size = streamIn.readLong()
            val name = DesktopProtocol.validateIncomingFileHeader(rawName, size, receivedCounter.incrementAndGet())

            if (id in cancelledItems) {
                runCatching {
                    rawOut.write(DesktopProtocol.V2_CANCEL_BYTE)
                    rawOut.flush()
                }
                delay(120L)
                return
            }

            onTrackId(id)
            activeItemSockets[id] = socket
            state.update { s ->
                if (s.transfers.any { it.id == id }) s
                else s.copy(transfers = s.transfers + TransferItem(id, name, sending = false, total = size))
            }

            var lastUi = 0L
            val savedFile = resumeStore.saveStreamToDownloadDir(downloadDir(), name, size, streamIn) { done ->
                val now = System.nanoTime()
                if (now - lastUi > 120_000_000L) {
                    lastUi = now
                    updateItem(id) { it.copy(done = done) }
                }
            }
            activeItemSockets.remove(id)
            onTrackId(null)

            if (id !in cancelledItems) {
                state.update { s ->
                    s.copy(
                        transfers = s.transfers.map {
                            if (it.id == id) it.copy(done = size, total = size, finished = true, file = savedFile) else it
                        },
                        received = listOf(ReceivedFile(savedFile.name, savedFile, size, System.currentTimeMillis())) + s.received,
                    )
                }
            }
        }
        rawOut.writeInt(DesktopProtocol.V2_ACK_OK)
        rawOut.flush()
    }

    suspend fun sendViaWifi(addr: FastAddr, files: List<File>): Boolean = withContext(Dispatchers.IO) {
        val queuedFiles = files.filter { it.isFile && it.canRead() }.mapIndexed { i, f ->
            QueuedFile(-(i + 1L), f, f.name, f.length())
        }
        if (queuedFiles.isEmpty()) return@withContext false

        val probe = Socket()
        try {
            probe.connect(InetSocketAddress(addr.ip, addr.port), 3_000)
        } catch (_: Exception) {
            runCatching { probe.close() }
            return@withContext false
        }

        state.update { s ->
            s.copy(
                transfers = queuedFiles.map { f ->
                    TransferItem(f.id, f.name, sending = true, total = f.size, file = f.file)
                },
            )
        }

        val workerCount = computeWorkerCount(queuedFiles, addr.maxStreams)
        val queue = ConcurrentLinkedQueue(queuedFiles)
        val sentCounter = AtomicInteger(0)

        try {
            coroutineScope {
                val jobs = (0 until workerCount).map { idx ->
                    async(Dispatchers.IO) {
                        runSendWorkerV3(addr, queue, sentCounter, if (idx == 0) probe else null)
                    }
                }
                jobs.awaitAll()
            }

            val completedCount = sentCounter.get()
            sendControlMessage(DesktopProtocol.FAST_DONE_MSG)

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
            val msg = "Transfer interrupted: ${e.message ?: e.javaClass.simpleName}"
            if (completedCount > 0) {
                onSendPartialDone(completedCount, msg)
            } else if (isSending()) {
                val err = if (System.currentTimeMillis() - getLastItemCancelAt() >= 2_000L) msg else null
                onSendFailedRecover(err)
            }
        }
        true
    }

    private fun computeWorkerCount(files: List<QueuedFile>, peerMaxStreams: Int): Int {
        if (!isParallelEnabled() || peerMaxStreams <= 1 || files.size <= 1) return 1
        val allLarge = files.all { it.size >= DesktopProtocol.LARGE_FILE_BYTES }
        val target = if (allLarge) 2 else DesktopProtocol.MAX_PARALLEL_STREAMS
        return minOf(target, peerMaxStreams, files.size)
    }

    private suspend fun runSendWorkerV3(
        addr: FastAddr,
        queue: ConcurrentLinkedQueue<QueuedFile>,
        sentCounter: AtomicInteger,
        initialSocket: Socket?,
    ) {
        var reusableSocket = initialSocket
        var retryFile: QueuedFile? = null
        var handshakeRetries = 0
        val chunkBuf = ByteArray(DesktopProtocol.RESUME_CHUNK_BYTES)
        val chunkDigest = MessageDigest.getInstance("SHA-256")

        while (isSending()) {
            if (retryFile == null && queue.isEmpty() && reusableSocket == null) break

            val socket = reusableSocket ?: Socket().also { s ->
                s.connect(InetSocketAddress(addr.ip, addr.port), 4_000)
            }
            reusableSocket = null
            fastSockets.add(socket)

            var currentFile: QueuedFile? = null
            var bytesSentOnCurrent = false
            try {
                socket.tcpNoDelay = true
                socket.sendBufferSize = 1 shl 20
                socket.soTimeout = DesktopProtocol.DATA_READ_TIMEOUT_MS

                val rawOut = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), 256 * 1024))
                val rawIn = DataInputStream(BufferedInputStream(socket.getInputStream(), 64 * 1024))

                val c2sSalt = DesktopCrypto.randomSalt()
                rawOut.writeUTF(addr.token)
                rawOut.writeInt(DesktopProtocol.V3E_STREAM_MAGIC)
                rawOut.write(c2sSalt)
                rawOut.flush()

                val s2cSalt = ByteArray(DesktopCrypto.SALT_BYTES)
                rawIn.readFully(s2cSalt)

                val encOut = DataOutputStream(DesktopCrypto.ChunkedGcmOutputStream(rawOut, addr.aesKey, c2sSalt))
                val encIn = DataInputStream(DesktopCrypto.ChunkedGcmInputStream(rawIn, addr.aesKey, s2cSalt))

                while (isSending()) {
                    val f = retryFile?.also { retryFile = null } ?: queue.poll() ?: break
                    if (f.id in cancelledItems) continue

                    currentFile = f
                    bytesSentOnCurrent = false
                    activeItemSockets[f.id] = socket
                    socket.soTimeout = DesktopProtocol.DATA_READ_TIMEOUT_MS

                    val quickHash = resumeStore.computeQuickFingerprint(f.file, f.size)
                    encOut.writeLong(f.id)
                    encOut.writeUTF(f.name)
                    encOut.writeLong(f.size)
                    encOut.writeUTF(quickHash)
                    encOut.writeInt(DesktopProtocol.RESUME_CHUNK_BYTES)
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
                    if (startOffset > 0L) updateItem(f.id) { it.copy(done = startOffset) }

                    val fullDigest = if (startOffset == 0L) MessageDigest.getInstance("SHA-256") else null
                    var sent = startOffset
                    var chunksSinceFlush = 0
                    var lastUi = 0L

                    FileInputStream(f.file).use { fis ->
                        if (startOffset > 0L) fis.channel.position(startOffset)
                        while (sent < f.size) {
                            while (isPaused() && isSending() && f.id !in cancelledItems) {
                                encOut.writeLong(DesktopProtocol.V3_KEEPALIVE_OFFSET)
                                encOut.flush()
                                delay(1_500L)
                            }
                            if (!isSending()) return
                            if (f.id in cancelledItems) throw ItemCancelledException()

                            val targetLen = minOf(DesktopProtocol.RESUME_CHUNK_BYTES.toLong(), f.size - sent).toInt()
                            val n = readFullyChunk(fis, chunkBuf, targetLen)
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
                    socket.soTimeout = DesktopProtocol.FINALIZE_TIMEOUT_MS
                    val fullHash = fullDigest?.digest() ?: resumeStore.computeFileSha256(f.file)
                    encOut.write(fullHash)
                    encOut.flush()

                    val fileStatus = encIn.readInt()
                    if (fileStatus == DesktopProtocol.V3_FILE_HASH_MISMATCH) {
                        throw IOException("SHA-256 verification failed on receiver (${f.name})")
                    }
                    if (fileStatus != DesktopProtocol.V3_FILE_OK) {
                        throw IOException("Receiver rejected file (status=$fileStatus)")
                    }

                    updateItem(f.id) { it.copy(done = f.size, finished = true) }
                    sentCounter.incrementAndGet()
                    activeItemSockets.remove(f.id)
                    currentFile = null
                }

                socket.soTimeout = DesktopProtocol.FINALIZE_TIMEOUT_MS
                encOut.writeLong(0L)
                encOut.flush()
                val ack = encIn.readInt()
                if (ack != DesktopProtocol.V2_ACK_OK) {
                    throw IOException("Invalid receiver ACK: $ack")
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

                if (!isSending() || System.currentTimeMillis() - getCancelAt() < 2_500L) return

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
                if (cid == null && waitIfItemCancelled(null)) return
                throw e
            } finally {
                currentFile?.id?.let { activeItemSockets.remove(it) }
                fastSockets.remove(socket)
                runCatching { socket.close() }
            }
        }
    }

    private suspend fun waitIfItemCancelled(cid: Long?): Boolean {
        if (cid != null && cid in cancelledItems) return true
        if (System.currentTimeMillis() - getLastItemCancelAt() < 2_000L) return true
        repeat(20) {
            delay(50L)
            if (cid != null && cid in cancelledItems) return true
            if (System.currentTimeMillis() - getLastItemCancelAt() < 2_000L) return true
            if (System.currentTimeMillis() - getCancelAt() < 2_500L) return true
        }
        return false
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
}
