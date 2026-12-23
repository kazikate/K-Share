package com.kshare.core

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferProtocolTest {

    @Test
    fun validHeaderPasses() {
        val name = TransferProtocol.validateIncomingFileHeader(
            rawName = "photo_2026.jpg",
            size = 4096L,
            receivedCount = 1,
        )
        assertEquals("photo_2026.jpg", name)
    }

    @Test
    fun boundaryCountAndZeroSizeAllowed() {
        val name = TransferProtocol.validateIncomingFileHeader(
            rawName = "empty.txt",
            size = 0L,
            receivedCount = TransferProtocol.MAX_FILES_PER_SESSION,
        )
        assertEquals("empty.txt", name)
    }

    @Test
    fun excessiveFileCountRejected() {
        assertThrows(IOException::class.java) {
            TransferProtocol.validateIncomingFileHeader(
                rawName = "overflow.bin",
                size = 1024L,
                receivedCount = TransferProtocol.MAX_FILES_PER_SESSION + 1,
            )
        }
    }

    @Test
    fun negativeFileSizeRejected() {
        assertThrows(IOException::class.java) {
            TransferProtocol.validateIncomingFileHeader(
                rawName = "bad.bin",
                size = -1L,
                receivedCount = 1,
            )
        }
    }

    @Test
    fun oversizedFileRejected() {
        assertThrows(IOException::class.java) {
            TransferProtocol.validateIncomingFileHeader(
                rawName = "huge.iso",
                size = TransferProtocol.MAX_FILE_SIZE_BYTES + 1L,
                receivedCount = 1,
            )
        }
    }

    @Test
    fun overlyLongFileNameTruncatedToLimit() {
        val longName = "a".repeat(400) + ".txt"
        val sanitized = TransferProtocol.validateIncomingFileHeader(
            rawName = longName,
            size = 100L,
            receivedCount = 1,
        )
        assertTrue(sanitized.isNotEmpty())
        assertTrue(sanitized.length <= TransferProtocol.MAX_FILE_NAME_LENGTH)
    }

    @Test
    fun pathTraversalCharactersSanitized() {
        val sanitized = TransferProtocol.validateIncomingFileHeader(
            rawName = "../../secret/passwd.txt",
            size = 64L,
            receivedCount = 1,
        )
        assertFalse(sanitized.contains("/"))
        assertFalse(sanitized.contains("\\"))
        assertFalse(sanitized.contains(".."))
    }
}
