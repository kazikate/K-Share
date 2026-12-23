package com.kshare.core

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ResumeStoreTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun resumesFromChunkAlignedVerifiedOffset() {
        val store = ResumeStore(tempFolder.newFolder("partial"))
        val hash = "a1b2c3d4e5f60718293a4b5c6d7e8f90"
        val chunkSize = 64 * 1024
        val totalSize = 200L * 1024L

        val first = store.prepareReceive(hash, totalSize, chunkSize)
        assertEquals(0L, first.resumeOffset)

        // 150 KB yazıp checkpoint kaydet, ardından bağlantı kopmuş gibi kilidi bırak
        first.partFile.writeBytes(ByteArray(150 * 1024) { 0x5A })
        store.recordCheckpoint(first, 150L * 1024L)
        store.releaseKeepPartial(first)

        // İkinci denemede 64 KB katına (128 KB) hizalanarak devam etmeli
        val resumed = store.prepareReceive(hash, totalSize, chunkSize)
        assertEquals(128L * 1024L, resumed.resumeOffset)

        store.discard(resumed)
        assertFalse(resumed.partFile.exists())
        assertFalse(resumed.metaFile.exists())
    }

    @Test
    fun resetsPartialFileWhenSizeOrHashMismatches() {
        val store = ResumeStore(tempFolder.newFolder("mismatch"))
        val hash = "00112233445566778899aabbccddeeff"
        val chunkSize = 64 * 1024

        val first = store.prepareReceive(hash, 200L * 1024L, chunkSize)
        first.partFile.writeBytes(ByteArray(128 * 1024) { 1 })
        store.recordCheckpoint(first, 128L * 1024L)
        store.releaseKeepPartial(first)

        // Farklı toplam boyutla gelindiğinde sıfırdan başlamalı
        val second = store.prepareReceive(hash, 300L * 1024L, chunkSize)
        assertEquals(0L, second.resumeOffset)
        store.discard(second)
    }

    @Test
    fun cleanupExpiredDeletesOldInactiveFilesOnly() {
        val dir = tempFolder.newFolder("cleanup")
        val store = ResumeStore(dir)
        val now = System.currentTimeMillis()

        val oldFile = File(dir, "oldkey.part").apply {
            writeText("stale")
            setLastModified(now - ResumeStore.EXPIRE_MS - 10_000L)
        }
        val freshFile = File(dir, "freshkey.part").apply {
            writeText("fresh")
            setLastModified(now - 60_000L)
        }

        store.cleanupExpired(now)

        assertFalse(oldFile.exists())
        assertTrue(freshFile.exists())
    }

    @Test
    fun computeFileSha256MatchesStandardDigest() {
        val store = ResumeStore(tempFolder.newFolder("sha"))
        val file = tempFolder.newFile("sample.bin")
        val content = "K-Share V3E SHA-256 doğrulama testi".toByteArray()
        file.writeBytes(content)

        val expected = MessageDigest.getInstance("SHA-256").digest(content)
        val actual = store.computeFileSha256(file)
        assertArrayEquals(expected, actual)
    }
}
