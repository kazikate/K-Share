package com.kshare.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class TransferCryptoTest {

    @Test
    fun roundTripMultiChunkPayload() {
        val key = TransferCrypto.generateKey()
        val salt = TransferCrypto.randomSalt()
        val plain = ByteArray(600 * 1024).also { SecureRandom().nextBytes(it) }

        val encrypted = ByteArrayOutputStream().use { raw ->
            TransferCrypto.ChunkedGcmOutputStream(raw, key, salt, chunkSize = 64 * 1024).use { out ->
                out.write(plain)
            }
            raw.toByteArray()
        }

        val decrypted = TransferCrypto.ChunkedGcmInputStream(
            ByteArrayInputStream(encrypted),
            key,
            salt,
        ).use { it.readBytes() }

        assertArrayEquals(plain, decrypted)
    }

    @Test
    fun wrongKeyFailsGcmAuthentication() {
        val key1 = TransferCrypto.generateKey()
        val key2 = TransferCrypto.generateKey()
        val salt = TransferCrypto.randomSalt()

        val encrypted = ByteArrayOutputStream().use { raw ->
            TransferCrypto.ChunkedGcmOutputStream(raw, key1, salt).use { out ->
                out.write("gizli veri".toByteArray())
            }
            raw.toByteArray()
        }

        assertThrows(AEADBadTagException::class.java) {
            TransferCrypto.ChunkedGcmInputStream(ByteArrayInputStream(encrypted), key2, salt).use {
                it.readBytes()
            }
        }
    }

    @Test
    fun tamperedCiphertextFailsGcmAuthentication() {
        val key = TransferCrypto.generateKey()
        val salt = TransferCrypto.randomSalt()

        val encrypted = ByteArrayOutputStream().use { raw ->
            TransferCrypto.ChunkedGcmOutputStream(raw, key, salt).use { out ->
                out.write("butunluk testi".toByteArray())
            }
            raw.toByteArray()
        }

        // Şifreli gövdeden 1 bayt boz
        encrypted[encrypted.lastIndex - 2] = (encrypted[encrypted.lastIndex - 2].toInt() xor 0xFF).toByte()

        assertThrows(AEADBadTagException::class.java) {
            TransferCrypto.ChunkedGcmInputStream(ByteArrayInputStream(encrypted), key, salt).use {
                it.readBytes()
            }
        }
    }

    @Test
    fun truncatedFrameHeaderThrowsEofException() {
        val key = TransferCrypto.generateKey()
        val salt = TransferCrypto.randomSalt()

        val encrypted = ByteArrayOutputStream().use { raw ->
            TransferCrypto.ChunkedGcmOutputStream(raw, key, salt).use { out ->
                out.write("tam cerceve".toByteArray())
            }
            // Yeni çerçevenin 4 baytlık başlığından yalnızca 2 bayt ekleyip akışı kes
            raw.write(byteArrayOf(0x00, 0x01))
            raw.toByteArray()
        }

        assertThrows(EOFException::class.java) {
            TransferCrypto.ChunkedGcmInputStream(ByteArrayInputStream(encrypted), key, salt).use {
                it.readBytes()
            }
        }
    }

    @Test
    fun truncatedPayloadThrowsEofException() {
        val key = TransferCrypto.generateKey()
        val salt = TransferCrypto.randomSalt()

        val encrypted = ByteArrayOutputStream().use { raw ->
            TransferCrypto.ChunkedGcmOutputStream(raw, key, salt).use { out ->
                out.write("kesilmis paket icerigi".toByteArray())
            }
            raw.toByteArray()
        }
        val truncated = encrypted.copyOf(encrypted.size - 5)

        assertThrows(EOFException::class.java) {
            TransferCrypto.ChunkedGcmInputStream(ByteArrayInputStream(truncated), key, salt).use {
                it.readBytes()
            }
        }
    }

    @Test
    fun invalidFrameLengthRejected() {
        val key = TransferCrypto.generateKey()
        val salt = TransferCrypto.randomSalt()
        val bogus = ByteArrayOutputStream().use { raw ->
            DataOutputStream(raw).writeInt(10 * 1024 * 1024)
            raw.toByteArray()
        }

        assertThrows(IOException::class.java) {
            TransferCrypto.ChunkedGcmInputStream(ByteArrayInputStream(bogus), key, salt).use {
                it.readBytes()
            }
        }
    }

    @Test
    fun encodeAndDecodeKeyValidation() {
        val key = TransferCrypto.generateKey()
        val encoded = TransferCrypto.encodeKey(key)
        val decoded = TransferCrypto.decodeKey(encoded)

        assertNotNull(decoded)
        assertArrayEquals(key.encoded, decoded!!.encoded)
        assertNull(TransferCrypto.decodeKey(null))
        assertNull(TransferCrypto.decodeKey(""))
        assertNull(TransferCrypto.decodeKey("kisa"))
        assertEquals(8, TransferCrypto.randomSalt().size)
    }
}
