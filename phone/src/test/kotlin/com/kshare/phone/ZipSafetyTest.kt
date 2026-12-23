package com.kshare.phone

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ZipSafetyTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    private fun buildZipBytes(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            for ((name, data) in entries) {
                zos.putNextEntry(ZipEntry(name))
                if (data.isNotEmpty()) {
                    zos.write(data)
                }
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun buildZeroBombZip(entryName: String, uncompressedBytes: Int, extraEntry: Pair<String, ByteArray>? = null): ByteArray {
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        ZipOutputStream(out).use { zos ->
            if (extraEntry != null) {
                zos.putNextEntry(ZipEntry(extraEntry.first))
                zos.write(extraEntry.second)
                zos.closeEntry()
            }
            zos.putNextEntry(ZipEntry(entryName))
            var remaining = uncompressedBytes
            while (remaining > 0) {
                val n = minOf(chunk.size, remaining)
                zos.write(chunk, 0, n)
                remaining -= n
            }
            zos.closeEntry()
        }
        return out.toByteArray()
    }

    @Test
    fun extractZipHereExtractsValidFiles() {
        val zipFile = File(tempFolder.root, "sample.zip")
        val bytes = buildZipBytes(
            listOf(
                "docs/" to ByteArray(0),
                "docs/hello.txt" to "merhaba".toByteArray(),
                "root.txt" to "kshare".toByteArray(),
            ),
        )
        FileOutputStream(zipFile).use { it.write(bytes) }

        val outDir = ZipSafety.extractZipHere(zipFile)
        assertNotNull(outDir)
        assertEquals("merhaba", File(outDir, "docs/hello.txt").readText())
        assertEquals("kshare", File(outDir, "root.txt").readText())
    }

    @Test
    fun extractZipHereBlocksZipSlip() {
        val sub = tempFolder.newFolder("work")
        val zipFile = File(sub, "evil.zip")
        val bytes = buildZipBytes(listOf("../escaped.txt" to "pwned".toByteArray()))
        FileOutputStream(zipFile).use { it.write(bytes) }

        val outDir = ZipSafety.extractZipHere(zipFile)
        assertNull(outDir)
        assertFalse(File(tempFolder.root, "escaped.txt").exists())
        assertFalse(File(sub, "escaped.txt").exists())
    }

    @Test
    fun extractZipHereBlocksHighCompressionRatioBomb() {
        val zipFile = File(tempFolder.root, "bomb.zip")
        val bytes = buildZeroBombZip("bomb.bin", uncompressedBytes = 12 * 1024 * 1024)
        FileOutputStream(zipFile).use { it.write(bytes) }

        val outDir = ZipSafety.extractZipHere(zipFile)
        assertNull(outDir)
        assertFalse(File(tempFolder.root, "bomb").exists())
    }

    @Test
    fun extractZipHereBlocksDirectoryEntryPayloadOverLimit() {
        val zipFile = File(tempFolder.root, "dir_bomb.zip")
        val bytes = buildZipBytes(
            listOf(
                "assets/" to ByteArray(4096) { (it % 251).toByte() },
                "readme.txt" to "ok".toByteArray(),
            ),
        )
        FileOutputStream(zipFile).use { it.write(bytes) }

        val outDir = ZipSafety.extractZipHere(zipFile, maxTotalBytes = 1024L)
        assertNull(outDir)
        assertFalse(File(tempFolder.root, "dir_bomb").exists())
    }

    @Test
    fun extractApkBundleExtractsOnlyApks() {
        val bytes = buildZipBytes(
            listOf(
                "splits/" to ByteArray(0),
                "base.apk" to "apk1".toByteArray(),
                "splits/config.arm64_v8a.apk" to "apk2".toByteArray(),
                "icon.png" to "png".toByteArray(),
                "__MACOSX/._base.apk" to "junk".toByteArray(),
            ),
        )
        val dest = tempFolder.newFolder("bundle")
        val extracted = ZipSafety.extractApkBundle(ByteArrayInputStream(bytes), dest)

        assertEquals(2, extracted.size)
        assertTrue(extracted.all { it.name.endsWith(".apk") && it.exists() })
    }

    @Test
    fun extractApkBundleBlocksPathTraversal() {
        val bytes = buildZipBytes(listOf("../../evil.apk" to "apk".toByteArray()))
        val dest = tempFolder.newFolder("bundle_slip")

        assertThrows(IOException::class.java) {
            ZipSafety.extractApkBundle(ByteArrayInputStream(bytes), dest)
        }
    }

    @Test
    fun extractApkBundleEnforcesMaxApkLimit() {
        val entries = (0..ZipSafety.MAX_BUNDLE_APKS).map { idx ->
            "split_$idx.apk" to byteArrayOf(1, 2, 3)
        }
        val bytes = buildZipBytes(entries)
        val dest = tempFolder.newFolder("bundle_limit")

        assertThrows(IOException::class.java) {
            ZipSafety.extractApkBundle(ByteArrayInputStream(bytes), dest)
        }
    }

    @Test
    fun extractApkBundleBlocksNonApkZipBomb() {
        val bytes = buildZeroBombZip(
            entryName = "assets/dummy.bin",
            uncompressedBytes = 12 * 1024 * 1024,
            extraEntry = "base.apk" to "apk".toByteArray(),
        )
        val dest = tempFolder.newFolder("bundle_non_apk_bomb")

        assertThrows(IOException::class.java) {
            ZipSafety.extractApkBundle(ByteArrayInputStream(bytes), dest)
        }
    }

    @Test
    fun extractApkBundleBlocksDirectoryEntryPayloadOverLimit() {
        val bytes = buildZipBytes(
            listOf(
                "assets/" to ByteArray(4096) { (it % 251).toByte() },
                "base.apk" to "apk".toByteArray(),
            ),
        )
        val dest = tempFolder.newFolder("bundle_dir_bomb")

        assertThrows(IOException::class.java) {
            ZipSafety.extractApkBundle(
                rawStream = ByteArrayInputStream(bytes),
                destDir = dest,
                maxTotalBytes = 1024L,
            )
        }
    }

    @Test
    fun extractApkBundleEnforcesMaxTotalBytesAcrossNonApkEntries() {
        val bytes = buildZipBytes(
            listOf(
                "assets/filler.dat" to ByteArray(3000) { (it % 251).toByte() },
                "base.apk" to ByteArray(500) { 1 },
            ),
        )
        val dest = tempFolder.newFolder("bundle_total_limit")

        assertThrows(IOException::class.java) {
            ZipSafety.extractApkBundle(
                rawStream = ByteArrayInputStream(bytes),
                destDir = dest,
                maxTotalBytes = 2048L,
            )
        }
    }

    @Test
    fun extractApkBundleEnforcesMaxEntriesLimit() {
        val entries = (1..5).map { idx -> "f_$idx.txt" to byteArrayOf(1) }
        val bytes = buildZipBytes(entries)
        val dest = tempFolder.newFolder("bundle_max_entries")

        assertThrows(IOException::class.java) {
            ZipSafety.extractApkBundle(
                rawStream = ByteArrayInputStream(bytes),
                destDir = dest,
                maxEntries = 3,
            )
        }
    }

    @Test
    fun extractApkBundleEnforcesTimeout() {
        val bytes = buildZipBytes(listOf("base.apk" to "apk".toByteArray()))
        val dest = tempFolder.newFolder("bundle_timeout")

        assertThrows(IOException::class.java) {
            ZipSafety.extractApkBundle(
                rawStream = ByteArrayInputStream(bytes),
                destDir = dest,
                maxDurationNs = -1L,
            )
        }
    }

    @Test
    fun copyWithLimitRejectsOversizedStream() {
        val data = ByteArray(2048) { 7 }
        val out = ByteArrayOutputStream()

        assertThrows(IOException::class.java) {
            ZipSafety.copyWithLimit(ByteArrayInputStream(data), out, maxBytes = 1024L)
        }
    }
}
