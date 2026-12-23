package com.kshare.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    private val validHashA = "a".repeat(64)
    private val validHashB = "b".repeat(64)

    @Test
    fun parseSha256DigestAcceptsPrefixedAndPlainHex() {
        assertEquals(validHashA, UpdateVerifier.parseSha256Digest(validHashA))
        assertEquals(validHashA, UpdateVerifier.parseSha256Digest("sha256:$validHashA"))
        assertEquals(validHashA, UpdateVerifier.parseSha256Digest("SHA256:${validHashA.uppercase()}"))
        assertNull(UpdateVerifier.parseSha256Digest("short"))
        assertNull(UpdateVerifier.parseSha256Digest("g".repeat(64)))
        assertNull(UpdateVerifier.parseSha256Digest(null))
    }

    @Test
    fun findHashInManifestMatchesExactAssetAndIgnoresCorruptLines() {
        val manifest = """
            # K-Share v2.6.0 checksums
            not-a-valid-hash  K-Share-phone-2.6.0.apk
            $validHashA  *release-assets/K-Share-phone-2.6.0.apk
            $validHashB  K-Share-watch-2.6.0.apk
        """.trimIndent()

        assertEquals(validHashA, UpdateVerifier.findHashInManifest(manifest, "K-Share-phone-2.6.0.apk"))
        assertEquals(validHashB, UpdateVerifier.findHashInManifest(manifest, "k-share-watch-2.6.0.apk"))
        assertNull(UpdateVerifier.findHashInManifest(manifest, "K-Share-unknown.apk"))
        assertNull(UpdateVerifier.findHashInManifest(manifest, null))
    }

    @Test
    fun hashesMatchRejectsMismatchAndMalformedInput() {
        assertTrue(UpdateVerifier.hashesMatch(validHashA, validHashA.uppercase()))
        assertFalse(UpdateVerifier.hashesMatch(validHashA, validHashB))
        assertFalse(UpdateVerifier.hashesMatch(validHashA, "corrupt"))
        assertFalse(UpdateVerifier.hashesMatch(null, validHashA))
    }

    @Test
    fun signersMatchEnforcesNonEmptyExactSetEquality() {
        assertTrue(UpdateVerifier.signersMatch(setOf(validHashA), setOf(validHashA)))
        assertFalse(UpdateVerifier.signersMatch(setOf(validHashA), setOf(validHashB)))
        assertFalse(UpdateVerifier.signersMatch(emptySet(), emptySet()))
        assertFalse(UpdateVerifier.signersMatch(setOf(validHashA), emptySet()))
        assertFalse(UpdateVerifier.signersMatch(setOf(validHashA), setOf(validHashA, validHashB)))
    }

    @Test
    fun isHttpsUrlBlocksCleartextHttp() {
        assertTrue(UpdateVerifier.isHttpsUrl("https://github.com/kazikate/K-Share/releases/latest"))
        assertFalse(UpdateVerifier.isHttpsUrl("http://github.com/kazikate/K-Share/releases/latest"))
        assertFalse(UpdateVerifier.isHttpsUrl("file:///sdcard/update.apk"))
        assertFalse(UpdateVerifier.isHttpsUrl(""))
    }

    @Test
    fun isNewerVersionComparesSemVerCorrectly() {
        assertTrue(UpdateVerifier.isNewerVersion("v2.6.0", "2.5.0"))
        assertTrue(UpdateVerifier.isNewerVersion("v2.6.1", "2.6.0-dev.120"))
        assertTrue(UpdateVerifier.isNewerVersion("v3.0.0", "2.9.9"))
        assertFalse(UpdateVerifier.isNewerVersion("v2.6.0", "2.6.0"))
        assertFalse(UpdateVerifier.isNewerVersion("v2.5.9", "2.6.0"))
    }

    @Test
    fun sanitizeWatchDisplayNameReplacesGarbledBase64Id() {
        assertEquals("Galaxy Watch 7", UpdateVerifier.sanitizeWatchDisplayName("Galaxy Watch 7"))
        assertEquals("Wear OS", UpdateVerifier.sanitizeWatchDisplayName("aBcDeFgHiJkLmNoPqRsTuVwXyZ012345=="))
        assertEquals("Wear OS", UpdateVerifier.sanitizeWatchDisplayName("   "))
    }
}
