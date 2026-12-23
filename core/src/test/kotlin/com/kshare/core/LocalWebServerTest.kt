package com.kshare.core

import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalWebServerTest {

    @Test
    fun pinLocksAfterFiveFailuresAndExpiresAfterLockout() {
        val guard = WebAccessGuard()
        val ip = "192.168.1.42"
        val t0 = 1_000_000L

        repeat(WebAccessGuard.MAX_PIN_ATTEMPTS - 1) { i ->
            assertFalse(guard.recordPinFailure(ip, t0 + i * 100L))
            assertFalse(guard.isPinLocked(ip, t0 + i * 100L))
        }

        // 5. hatalı denemede kilitlenmeli
        assertTrue(guard.recordPinFailure(ip, t0 + 500L))
        assertTrue(guard.isPinLocked(ip, t0 + 1_000L))
        // Kilit süresi dolunca açılmalı
        assertFalse(guard.isPinLocked(ip, t0 + 500L + WebAccessGuard.PIN_LOCKOUT_MS + 1L))
    }

    @Test
    fun pinSuccessResetsFailureCounter() {
        val guard = WebAccessGuard()
        val ip = "192.168.1.43"
        val t0 = 2_000_000L

        repeat(WebAccessGuard.MAX_PIN_ATTEMPTS - 1) {
            guard.recordPinFailure(ip, t0)
        }
        guard.recordPinSuccess(ip, t0 + 100L)
        assertFalse(guard.recordPinFailure(ip, t0 + 200L))
        assertFalse(guard.isPinLocked(ip, t0 + 300L))
    }

    @Test
    fun accessRequestRateLimitBlocksSixthRequestInWindow() {
        val guard = WebAccessGuard()
        val ip = "10.0.0.15"
        val t0 = 5_000_000L

        repeat(WebAccessGuard.MAX_ACCESS_REQUESTS_PER_WINDOW) { i ->
            assertTrue(guard.allowAccessRequest(ip, t0 + i * 1_000L))
        }
        // Aynı dakika içinde 6. istek reddedilmeli
        assertFalse(guard.allowAccessRequest(ip, t0 + 10_000L))
        // Pencere (60 sn) geçince yeniden izin verilmeli
        assertTrue(guard.allowAccessRequest(ip, t0 + WebAccessGuard.ACCESS_RATE_WINDOW_MS + 1L))
    }

    @Test
    fun approvalAndDenialRecordsExpireAfterTtl() {
        val guard = WebAccessGuard()
        val t0 = 10_000_000L

        guard.addPendingRequest("clientA123", "192.168.1.5", "Chrome", t0)
        assertEquals("pending", guard.statusOf("clientA123", requireApproval = true, now = t0))

        guard.approve("clientA123", t0 + 1_000L)
        assertEquals("approved", guard.statusOf("clientA123", requireApproval = true, now = t0 + 2_000L))
        assertEquals(
            "none",
            guard.statusOf("clientA123", requireApproval = true, now = t0 + 1_000L + WebAccessGuard.APPROVED_CLIENT_TTL_MS + 1L),
        )

        guard.deny("clientB456", t0)
        assertEquals("denied", guard.statusOf("clientB456", requireApproval = true, now = t0 + 1_000L))
        assertEquals(
            "none",
            guard.statusOf("clientB456", requireApproval = true, now = t0 + WebAccessGuard.DENIED_CLIENT_TTL_MS + 1L),
        )
    }

    @Test
    fun parseRequestRejectsOversizedUriAndTooManyHeaders() {
        val hugeUri = "GET /" + "a".repeat(WebHttpUtils.MAX_HEADER_LINE_BYTES + 10) + " HTTP/1.1\r\n\r\n"
        assertEquals(
            ParsedHttpRequest.UriTooLong,
            WebHttpUtils.parseRequest(ByteArrayInputStream(hugeUri.toByteArray(StandardCharsets.UTF_8))),
        )

        val tooManyHeaders = buildString {
            append("GET /tok/api/files HTTP/1.1\r\n")
            repeat(WebHttpUtils.MAX_HEADER_COUNT + 2) { i ->
                append("X-Test-$i: v\r\n")
            }
            append("\r\n")
        }
        assertEquals(
            ParsedHttpRequest.HeadersTooLarge,
            WebHttpUtils.parseRequest(ByteArrayInputStream(tooManyHeaders.toByteArray(StandardCharsets.UTF_8))),
        )
    }

    @Test
    fun parseRequestReadsValidHeadersLowercased() {
        val raw = "POST /abc1234567/upload HTTP/1.1\r\nHost: 192.168.1.2:8765\r\nContent-Length: 42\r\nCookie: kshare_pin=1234; kshare_client=xyz\r\n\r\n"
        val res = WebHttpUtils.parseRequest(ByteArrayInputStream(raw.toByteArray(StandardCharsets.UTF_8)))
        assertTrue(res is ParsedHttpRequest.Ok)
        val ok = res as ParsedHttpRequest.Ok
        assertEquals("POST", ok.method)
        assertEquals("/abc1234567/upload", ok.fullPath)
        assertEquals("42", ok.headers["content-length"])
        assertEquals("1234", WebHttpUtils.readCookie(ok.headers, "kshare_pin"))
        assertEquals("xyz", WebHttpUtils.readCookie(ok.headers, "kshare_client"))
    }

    @Test
    fun sanitizeUploadNameBlocksTraversalAndControlChars() {
        val evil = "../../evil\u0000\u202Ename<>?.apk"
        val clean = WebHttpUtils.sanitizeUploadName(evil)
        assertFalse(clean.contains("/"))
        assertFalse(clean.contains("\\"))
        assertFalse(clean.contains(".."))
        assertFalse(clean.contains('\u0000'))
        assertFalse(clean.contains('\u202E'))
        assertTrue(clean.endsWith(".apk"))
    }

    @Test
    fun constantTimePrefixMatchRequiresSlashBoundary() {
        assertTrue(WebHttpUtils.constantTimePrefixMatch("/secret1234", "/secret1234"))
        assertTrue(WebHttpUtils.constantTimePrefixMatch("/secret1234/api/files", "/secret1234"))
        assertFalse(WebHttpUtils.constantTimePrefixMatch("/secret12345/api/files", "/secret1234"))
        assertFalse(WebHttpUtils.constantTimePrefixMatch("/wrong12345", "/secret1234"))
    }
}
