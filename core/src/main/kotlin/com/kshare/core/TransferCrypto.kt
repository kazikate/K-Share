package com.kshare.core

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Wi-Fi doğrudan TCP aktarımı için AES-256-GCM blok şifreleme yardımcısı.
 * Her akış 8 bayt rastgele salt + 4 bayt blok sayacı (12 bayt GCM nonce) kullanır.
 * 256 KB blok boyutu ve yeniden kullanılan tamponlarla GC duraklamalarını en aza indirir.
 */
internal object TransferCrypto {

    private const val KEY_BYTES = 32
    const val SALT_BYTES = 8
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val GCM_TAG_BYTES = GCM_TAG_BITS / 8
    private const val DEFAULT_CHUNK_BYTES = 256 * 1024
    private const val MAX_CHUNK_BYTES = 256 * 1024

    private val random = SecureRandom()

    fun generateKey(): SecretKeySpec {
        val raw = ByteArray(KEY_BYTES)
        random.nextBytes(raw)
        return SecretKeySpec(raw, "AES")
    }

    fun encodeKey(key: SecretKeySpec): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(key.encoded)

    fun decodeKey(encoded: String?): SecretKeySpec? {
        if (encoded.isNullOrBlank()) return null
        return runCatching {
            val raw = Base64.getUrlDecoder().decode(encoded)
            if (raw.size != KEY_BYTES) return null
            SecretKeySpec(raw, "AES")
        }.getOrNull()
    }

    fun randomSalt(): ByteArray = ByteArray(SALT_BYTES).also { random.nextBytes(it) }

    private fun writeCounter(iv: ByteArray, chunkIndex: Int) {
        iv[8] = (chunkIndex ushr 24).toByte()
        iv[9] = (chunkIndex ushr 16).toByte()
        iv[10] = (chunkIndex ushr 8).toByte()
        iv[11] = chunkIndex.toByte()
    }

    class ChunkedGcmOutputStream(
        private val rawOut: OutputStream,
        private val key: SecretKeySpec,
        salt: ByteArray,
        chunkSize: Int = DEFAULT_CHUNK_BYTES,
    ) : OutputStream() {

        init {
            require(salt.size == SALT_BYTES) { "Geçersiz salt boyutu: ${salt.size}" }
        }

        private val dataOut = DataOutputStream(rawOut)
        private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        private val buffer = ByteArray(chunkSize.coerceIn(4096, MAX_CHUNK_BYTES))
        private val encryptedBuf = ByteArray(buffer.size + GCM_TAG_BYTES)
        private val iv = ByteArray(IV_BYTES).also { System.arraycopy(salt, 0, it, 0, SALT_BYTES) }
        private var pos = 0
        private var chunkIndex = 0

        override fun write(b: Int) {
            buffer[pos++] = b.toByte()
            if (pos == buffer.size) flushChunk()
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (off < 0 || len < 0 || off + len > b.size) throw IndexOutOfBoundsException()
            var offset = off
            var remaining = len
            while (remaining > 0) {
                val space = buffer.size - pos
                val toCopy = minOf(space, remaining)
                System.arraycopy(b, offset, buffer, pos, toCopy)
                pos += toCopy
                offset += toCopy
                remaining -= toCopy
                if (pos == buffer.size) flushChunk()
            }
        }

        private fun flushChunk() {
            if (pos == 0) return
            if (chunkIndex == Int.MAX_VALUE) throw IOException("Şifreli akış blok sınırı aşıldı")
            writeCounter(iv, chunkIndex++)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(iv)
            val written = cipher.doFinal(buffer, 0, pos, encryptedBuf, 0)
            dataOut.writeInt(written)
            dataOut.write(encryptedBuf, 0, written)
            pos = 0
        }

        override fun flush() {
            flushChunk()
            rawOut.flush()
        }

        override fun close() {
            flush()
        }
    }

    class ChunkedGcmInputStream(
        rawIn: InputStream,
        private val key: SecretKeySpec,
        salt: ByteArray,
    ) : InputStream() {

        init {
            require(salt.size == SALT_BYTES) { "Geçersiz salt boyutu: ${salt.size}" }
        }

        private val dataIn = DataInputStream(rawIn)
        private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        private val iv = ByteArray(IV_BYTES).also { System.arraycopy(salt, 0, it, 0, SALT_BYTES) }
        private val headerBuf = ByteArray(4)
        private var cipherBuf = ByteArray(DEFAULT_CHUNK_BYTES + GCM_TAG_BYTES)
        private var plain = ByteArray(DEFAULT_CHUNK_BYTES)
        private var pos = 0
        private var len = 0
        private var chunkIndex = 0
        private var eof = false

        private fun readNextChunk(): Boolean {
            if (eof) return false
            val firstByte = dataIn.read()
            if (firstByte == -1) {
                // Çerçeve sınırında temiz akış sonu
                eof = true
                return false
            }
            headerBuf[0] = firstByte.toByte()
            try {
                dataIn.readFully(headerBuf, 1, 3)
            } catch (e: EOFException) {
                throw EOFException("Şifreli çerçeve başlığı yarım kaldı").apply { initCause(e) }
            }

            val cipherLen = ((headerBuf[0].toInt() and 0xFF) shl 24) or
                ((headerBuf[1].toInt() and 0xFF) shl 16) or
                ((headerBuf[2].toInt() and 0xFF) shl 8) or
                (headerBuf[3].toInt() and 0xFF)

            if (cipherLen <= GCM_TAG_BYTES || cipherLen > MAX_CHUNK_BYTES + GCM_TAG_BYTES) {
                throw IOException("Geçersiz şifreli çerçeve boyutu: $cipherLen")
            }
            if (chunkIndex == Int.MAX_VALUE) throw IOException("Şifreli akış blok sınırı aşıldı")

            if (cipherBuf.size < cipherLen) {
                cipherBuf = ByteArray(cipherLen)
            }
            val expectedPlain = cipherLen - GCM_TAG_BYTES
            if (plain.size < expectedPlain) {
                plain = ByteArray(expectedPlain)
            }

            dataIn.readFully(cipherBuf, 0, cipherLen)

            writeCounter(iv, chunkIndex++)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(iv)
            len = cipher.doFinal(cipherBuf, 0, cipherLen, plain, 0)
            pos = 0
            return len > 0
        }

        override fun read(): Int {
            while (pos >= len) {
                if (!readNextChunk()) return -1
            }
            return plain[pos++].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, length: Int): Int {
            if (off < 0 || length < 0 || off + length > b.size) throw IndexOutOfBoundsException()
            if (length == 0) return 0
            while (pos >= len) {
                if (!readNextChunk()) return -1
            }
            val n = minOf(length, len - pos)
            System.arraycopy(plain, pos, b, off, n)
            pos += n
            return n
        }
    }
}
