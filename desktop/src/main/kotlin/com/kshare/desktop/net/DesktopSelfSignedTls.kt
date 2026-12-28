package com.kshare.desktop.net

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.net.InetAddress
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

internal data class DesktopTlsBundle(
    val sslContext: SSLContext,
    val sha256Fingerprint: String,
)

internal object DesktopSelfSignedTls {
    fun create(ip: String, commonName: String = "K-Share Desktop"): DesktopTlsBundle {
        val random = SecureRandom()
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), random)
        val kp = kpg.generateKeyPair()

        val now = System.currentTimeMillis()
        val notBefore = Date(now - 3_600_000L)
        val notAfter = Date(now + 7L * 24L * 3_600_000L)

        val version = derExplicit(0, derInteger(BigInteger.valueOf(2)))
        val serial = derInteger(BigInteger(63, random).abs().add(BigInteger.ONE))
        val sigAlg = derSequence(derOid(1, 2, 840, 10045, 4, 3, 2))
        val name = derSequence(
            derSet(
                derSequence(
                    derOid(2, 5, 4, 3),
                    derUtf8String(commonName.take(48).ifBlank { "K-Share Desktop" }),
                ),
            ),
        )
        val validity = derSequence(derUtcTime(notBefore), derUtcTime(notAfter))
        val spki = kp.public.encoded

        val sanItems = ArrayList<ByteArray>()
        runCatching {
            val addr = InetAddress.getByName(ip).address
            if (addr.size == 4 || addr.size == 16) {
                sanItems += derTag(0x87, addr)
            }
        }
        sanItems += derTag(0x82, "localhost".toByteArray(StandardCharsets.US_ASCII))
        val sanExt = derSequence(
            derOid(2, 5, 29, 17),
            derOctetString(derSequence(*sanItems.toTypedArray())),
        )
        val bcExt = derSequence(
            derOid(2, 5, 29, 19),
            derTag(0x01, byteArrayOf(0xFF.toByte())),
            derOctetString(derSequence()),
        )
        val extensions = derExplicit(3, derSequence(bcExt, sanExt))

        val tbs = derSequence(version, serial, sigAlg, name, validity, name, spki, extensions)
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(kp.private, random)
        signer.update(tbs)
        val signatureBytes = signer.sign()

        val certDer = derSequence(tbs, sigAlg, derBitString(signatureBytes))
        val cert = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(certDer)) as X509Certificate

        val sha256 = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
            .joinToString(":") { b -> String.format(Locale.US, "%02X", b) }

        val pass = "kshare".toCharArray()
        val ks = KeyStore.getInstance("PKCS12").apply {
            load(null, pass)
            setKeyEntry("kshare", kp.private, pass, arrayOf(cert))
        }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(ks, pass)
        }
        val ssl = SSLContext.getInstance("TLS").apply {
            init(kmf.keyManagers, null, random)
        }
        return DesktopTlsBundle(ssl, sha256)
    }

    private fun derTag(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(content.size + 6)
        out.write(tag)
        val len = content.size
        when {
            len < 128 -> out.write(len)
            len <= 0xFF -> {
                out.write(0x81)
                out.write(len)
            }
            len <= 0xFFFF -> {
                out.write(0x82)
                out.write((len ushr 8) and 0xFF)
                out.write(len and 0xFF)
            }
            else -> {
                out.write(0x83)
                out.write((len ushr 16) and 0xFF)
                out.write((len ushr 8) and 0xFF)
                out.write(len and 0xFF)
            }
        }
        out.write(content)
        return out.toByteArray()
    }

    private fun derSequence(vararg items: ByteArray): ByteArray = derTag(0x30, concat(items))
    private fun derSet(vararg items: ByteArray): ByteArray = derTag(0x31, concat(items))
    private fun derInteger(value: BigInteger): ByteArray = derTag(0x02, value.toByteArray())
    private fun derBitString(bytes: ByteArray): ByteArray = derTag(0x03, byteArrayOf(0x00) + bytes)
    private fun derOctetString(bytes: ByteArray): ByteArray = derTag(0x04, bytes)
    private fun derUtf8String(text: String): ByteArray = derTag(0x0C, text.toByteArray(StandardCharsets.UTF_8))
    private fun derExplicit(tagNum: Int, content: ByteArray): ByteArray = derTag(0xA0 or tagNum, content)

    private fun derUtcTime(date: Date): ByteArray {
        val fmt = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return derTag(0x17, fmt.format(date).toByteArray(StandardCharsets.US_ASCII))
    }

    private fun derOid(vararg arcs: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(arcs[0] * 40 + arcs[1])
        for (i in 2 until arcs.size) {
            var v = arcs[i]
            val stack = IntArray(6)
            var count = 0
            stack[count++] = v and 0x7F
            v = v ushr 7
            while (v > 0) {
                stack[count++] = (v and 0x7F) or 0x80
                v = v ushr 7
            }
            for (j in count - 1 downTo 0) out.write(stack[j])
        }
        return derTag(0x06, out.toByteArray())
    }

    private fun concat(items: Array<out ByteArray>): ByteArray {
        val total = items.sumOf { it.size }
        val out = ByteArrayOutputStream(total)
        for (item in items) out.write(item)
        return out.toByteArray()
    }
}
