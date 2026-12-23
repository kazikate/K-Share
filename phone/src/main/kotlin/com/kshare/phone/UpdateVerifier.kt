package com.kshare.phone

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale

/**
 * Uygulama güncelleyici için saf JVM doğrulama ve ayrıştırma yardımcıları:
 * HTTPS kontrolü, SHA256SUMS.txt ayrıştırma, sabit zamanlı özet karşılaştırması,
 * geliştirici imza seti eşleştirmesi ve SemVer sürüm karşılaştırması.
 */
internal object UpdateVerifier {

    fun isHttpsUrl(url: String?): Boolean =
        !url.isNullOrBlank() && url.trim().startsWith("https://", ignoreCase = true)

    fun parseSha256Digest(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val hex = raw.trim().removePrefix("sha256:").removePrefix("SHA256:").lowercase(Locale.ROOT)
        return if (hex.length == 64 && hex.all { it in '0'..'9' || it in 'a'..'f' }) hex else null
    }

    fun findHashInManifest(manifestText: String, assetName: String?): String? {
        if (assetName.isNullOrBlank()) return null
        for (line in manifestText.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val parts = trimmed.split(Regex("\\s+"), limit = 2)
            if (parts.size < 2) continue
            val hash = parseSha256Digest(parts[0]) ?: continue
            val file = parts[1].trim().removePrefix("*").substringAfterLast('/')
            if (file.equals(assetName, ignoreCase = true)) {
                return hash
            }
        }
        return null
    }

    fun hashesMatch(actualHex: String?, expectedHex: String?): Boolean {
        val normActual = parseSha256Digest(actualHex) ?: return false
        val normExpected = parseSha256Digest(expectedHex) ?: return false
        return MessageDigest.isEqual(
            normActual.toByteArray(StandardCharsets.US_ASCII),
            normExpected.toByteArray(StandardCharsets.US_ASCII),
        )
    }

    fun signersMatch(expectedSigners: Set<String>, downloadedSigners: Set<String>): Boolean =
        expectedSigners.isNotEmpty() && downloadedSigners.isNotEmpty() && expectedSigners == downloadedSigners

    fun isNewerVersion(remoteTag: String, currentVer: String): Boolean {
        fun parseParts(v: String): List<Int> =
            v.trim().removePrefix("v").removePrefix("V")
                .substringBefore('-')
                .split('.')
                .mapNotNull { it.toIntOrNull() }

        val r = parseParts(remoteTag)
        val c = parseParts(currentVer)
        val max = maxOf(r.size, c.size)
        for (i in 0 until max) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }

    fun sanitizeWatchDisplayName(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return "Wear OS"
        val looksEncoded = clean.length >= 24 && !clean.contains(' ') &&
            clean.all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' || it == '_' || it == '-' }
        return if (looksEncoded) "Wear OS" else clean.take(28)
    }
}
