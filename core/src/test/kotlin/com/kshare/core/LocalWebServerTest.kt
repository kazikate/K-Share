package com.kshare.core

import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalWebServerTest {

    @Test
    fun generatePinProducesSixDigits() {
        repeat(20) {
            val pin = WebHttpUtils.generatePin()
            assertTrue("PIN 6 haneli olmalı: $pin", pin.matches(Regex("\\d{6}")))
        }
    }

    @Test
    fun pinLocksAfterFiveFailuresAndExpiresAfterLockout() {
        val guard = WebAccessGuard()
        val ip = "192.168.1.42"
        val t0 = 1_000_000L

        repeat(WebAccessGuard.MAX_PIN_ATTEMPTS - 1) { i ->
            assertFalse(guard.recordPinFailure(ip, t0 + i * 100L))
            assertFalse(guard.isPinLocked(ip, t0 + i * 100L))
        }

        assertTrue(guard.recordPinFailure(ip, t0 + 500L))
        assertTrue(guard.isPinLocked(ip, t0 + 1_000L))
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
        assertFalse(guard.allowAccessRequest(ip, t0 + 10_000L))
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
        val raw = "POST /abc1234567/upload HTTP/1.1\r\nHost: 192.168.1.2:8765\r\nContent-Length: 42\r\nCookie: kshare_pin=123456; kshare_client=xyz\r\n\r\n"
        val res = WebHttpUtils.parseRequest(ByteArrayInputStream(raw.toByteArray(StandardCharsets.UTF_8)))
        assertTrue(res is ParsedHttpRequest.Ok)
        val ok = res as ParsedHttpRequest.Ok
        assertEquals("POST", ok.method)
        assertEquals("/abc1234567/upload", ok.fullPath)
        assertEquals("42", ok.headers["content-length"])
        assertEquals("123456", WebHttpUtils.readCookie(ok.headers, "kshare_pin"))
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

    @Test
    fun loopbackHttpSocketEnforcesTokenPinLockoutAndHeaderLimits() {
        val token = "tok9876543"
        val expectedPin = "482915"
        val guard = WebAccessGuard()
        val server = ServerSocket(0, 16, InetAddress.getLoopbackAddress())
        val exec = Executors.newSingleThreadExecutor()

        val loopTask = exec.submit {
            while (!server.isClosed) {
                val client = runCatching { server.accept() }.getOrNull() ?: break
                client.use { s ->
                    s.soTimeout = 3_000
                    val ip = s.inetAddress?.hostAddress ?: "127.0.0.1"
                    val inp = BufferedInputStream(s.getInputStream())
                    val out = s.getOutputStream()
                    when (val parsed = WebHttpUtils.parseRequest(inp)) {
                        ParsedHttpRequest.UriTooLong ->
                            WebHttpUtils.sendText(out, "414 URI Too Long", "text/plain; charset=utf-8", "Too long")
                        ParsedHttpRequest.HeadersTooLarge ->
                            WebHttpUtils.sendText(out, "431 Request Header Fields Too Large", "text/plain; charset=utf-8", "Headers too large")
                        is ParsedHttpRequest.Ok -> {
                            val pathOnly = parsed.fullPath.substringBefore('?')
                            val prefix = "/$token"
                            if (!WebHttpUtils.constantTimePrefixMatch(pathOnly, prefix)) {
                                WebHttpUtils.sendText(out, "403 Forbidden", "text/plain; charset=utf-8", "Forbidden")
                            } else {
                                val sub = pathOnly.removePrefix(prefix).ifEmpty { "/" }
                                if (parsed.method == "POST" && sub == "/api/auth") {
                                    if (guard.isPinLocked(ip)) {
                                        WebHttpUtils.sendText(out, "429 Too Many Requests", "application/json", "{\"locked\":true}")
                                    } else {
                                        val len = (parsed.headers["content-length"]?.toIntOrNull() ?: 0).coerceIn(0, 64)
                                        val buf = ByteArray(len)
                                        var got = 0
                                        while (got < len) {
                                            val r = inp.read(buf, got, len - got)
                                            if (r <= 0) break
                                            got += r
                                        }
                                        val body = String(buf, 0, got, StandardCharsets.UTF_8).trim()
                                        if (WebHttpUtils.constantTimeEquals(body, expectedPin)) {
                                            guard.recordPinSuccess(ip)
                                            WebHttpUtils.sendText(out, "200 OK", "application/json", "{\"ok\":true}")
                                        } else {
                                            guard.recordPinFailure(ip)
                                            WebHttpUtils.sendText(out, "401 Unauthorized", "application/json", "{\"ok\":false}")
                                        }
                                    }
                                } else {
                                    val pin = WebHttpUtils.readCookie(parsed.headers, "kshare_pin")
                                    if (pin != null && WebHttpUtils.constantTimeEquals(pin, expectedPin)) {
                                        WebHttpUtils.sendText(out, "200 OK", "application/json", "{\"files\":[]}")
                                    } else {
                                        WebHttpUtils.sendText(out, "401 Unauthorized", "application/json", "{\"pinRequired\":true}")
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }

        fun sendRaw(rawRequest: String): String {
            Socket(InetAddress.getLoopbackAddress(), server.localPort).use { sock ->
                sock.soTimeout = 3_000
                sock.getOutputStream().write(rawRequest.toByteArray(StandardCharsets.UTF_8))
                sock.getOutputStream().flush()
                return sock.getInputStream().bufferedReader(StandardCharsets.UTF_8).readText()
            }
        }

        try {
            // 1. Yanlış token -> 403 Forbidden
            val wrongTok = sendRaw("GET /wrongtoken/api/files HTTP/1.1\r\nHost: localhost\r\n\r\n")
            assertTrue(wrongTok.startsWith("HTTP/1.1 403 Forbidden"))

            // 2. Doğru token, PIN yok -> 401 Unauthorized
            val noPin = sendRaw("GET /$token/api/files HTTP/1.1\r\nHost: localhost\r\n\r\n")
            assertTrue(noPin.startsWith("HTTP/1.1 401 Unauthorized"))

            // 3. Doğru PIN cookie -> 200 OK
            val validCookie = sendRaw("GET /$token/api/files HTTP/1.1\r\nHost: localhost\r\nCookie: kshare_pin=$expectedPin\r\n\r\n")
            assertTrue(validCookie.startsWith("HTTP/1.1 200 OK"))

            // 4. 5 hatalı PIN sonrası 6. istek -> 429 Too Many Requests
            repeat(WebAccessGuard.MAX_PIN_ATTEMPTS) {
                val fail = sendRaw("POST /$token/api/auth HTTP/1.1\r\nHost: localhost\r\nContent-Length: 6\r\n\r\n000000")
                assertTrue(fail.startsWith("HTTP/1.1 401 Unauthorized"))
            }
            val locked = sendRaw("POST /$token/api/auth HTTP/1.1\r\nHost: localhost\r\nContent-Length: 6\r\n\r\n$expectedPin")
            assertTrue(locked.startsWith("HTTP/1.1 429 Too Many Requests"))

            // 5. Aşırı uzun URI -> 414 URI Too Long
            val hugeUri = sendRaw("GET /" + "x".repeat(WebHttpUtils.MAX_HEADER_LINE_BYTES + 16) + " HTTP/1.1\r\n\r\n")
            assertTrue(hugeUri.startsWith("HTTP/1.1 414 URI Too Long"))

            // 6. Aşırı fazla başlık -> 431 Request Header Fields Too Large
            val manyHeaders = buildString {
                append("GET /$token/api/files HTTP/1.1\r\n")
                repeat(WebHttpUtils.MAX_HEADER_COUNT + 2) { i -> append("X-H-$i: 1\r\n") }
                append("\r\n")
            }
            val tooMany = sendRaw(manyHeaders)
            assertTrue(tooMany.startsWith("HTTP/1.1 431 Request Header Fields Too Large"))
        } finally {
            runCatching { server.close() }
            loopTask.cancel(true)
            exec.shutdownNow()
        }
    }
}
