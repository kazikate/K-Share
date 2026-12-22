package com.kshare.core

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import java.util.Locale
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.X509ExtendedKeyManager
import javax.security.auth.x500.X500Principal

internal object WebTlsManager {
    private const val TLS_KEY_ALIAS = "kshare_local_https"
    private const val DEFAULT_PORT = 8765
    private const val SOCKET_BACKLOG = 32

    fun findLocalIpv4(): String? {
        val ifaces = runCatching { NetworkInterface.getNetworkInterfaces().toList() }.getOrDefault(emptyList())
        var fallback: String? = null
        for (ni in ifaces) {
            if (!ni.isUp || ni.isLoopback) continue
            val name = ni.name.lowercase(Locale.ROOT)
            for (addr in ni.inetAddresses.toList()) {
                if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                    val ip = addr.hostAddress ?: continue
                    if (name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan")) {
                        return ip
                    }
                    if (fallback == null) fallback = ip
                }
            }
        }
        return fallback
    }

    fun createServerSocket(ip: String, useTls: Boolean): Pair<ServerSocket?, String?> {
        val bindAddr = runCatching { InetAddress.getByName(ip) }.getOrNull() ?: return null to null
        if (!useTls) {
            val sock = runCatching {
                ServerSocket(DEFAULT_PORT, SOCKET_BACKLOG, bindAddr).apply { reuseAddress = true }
            }.getOrElse {
                runCatching { ServerSocket(0, SOCKET_BACKLOG, bindAddr) }.getOrNull()
            }
            return sock to null
        }

        val (sslCtx, fingerprint) = buildLocalTlsContext() ?: return null to null
        val factory = sslCtx.serverSocketFactory
        val sock = runCatching {
            (factory.createServerSocket(DEFAULT_PORT, SOCKET_BACKLOG, bindAddr) as SSLServerSocket).apply {
                reuseAddress = true
            }
        }.getOrElse {
            runCatching { factory.createServerSocket(0, SOCKET_BACKLOG, bindAddr) as SSLServerSocket }.getOrNull()
        } ?: return null to null

        val preferredProtocols = sock.supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }
        if (preferredProtocols.isNotEmpty()) {
            sock.enabledProtocols = preferredProtocols.toTypedArray()
        }
        return sock to fingerprint
    }

    private fun buildLocalTlsContext(): Pair<SSLContext, String>? = runCatching {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        var entry = ks.getEntry(TLS_KEY_ALIAS, null) as? KeyStore.PrivateKeyEntry
        val existingCert = entry?.certificate as? X509Certificate
        val validExisting = existingCert != null && runCatching { existingCert.checkValidity() }.isSuccess

        if (!validExisting) {
            runCatching { ks.deleteEntry(TLS_KEY_ALIAS) }
            val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
            val now = Date()
            val expiry = Date(now.time + 365L * 24L * 60L * 60L * 1000L)
            val spec = KeyGenParameterSpec.Builder(TLS_KEY_ALIAS, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(
                    KeyProperties.DIGEST_SHA256,
                    KeyProperties.DIGEST_SHA384,
                    KeyProperties.DIGEST_SHA512,
                    KeyProperties.DIGEST_NONE,
                )
                .setCertificateSubject(X500Principal("CN=K-Share Local"))
                .setCertificateSerialNumber(BigInteger.valueOf(System.currentTimeMillis()))
                .setCertificateNotBefore(now)
                .setCertificateNotAfter(expiry)
                .build()
            kpg.initialize(spec)
            kpg.generateKeyPair()
            entry = ks.getEntry(TLS_KEY_ALIAS, null) as? KeyStore.PrivateKeyEntry
        }

        val keyEntry = entry ?: return null
        val chain = keyEntry.certificateChain.filterIsInstance<X509Certificate>().toTypedArray()
        if (chain.isEmpty()) return null
        val privKey = keyEntry.privateKey

        val digest = MessageDigest.getInstance("SHA-256").digest(chain[0].encoded)
        val fingerprint = digest.joinToString(":") { b -> String.format(Locale.US, "%02X", b) }

        val keyManager = object : X509ExtendedKeyManager() {
            override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? = null
            override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String? = null
            override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? =
                if (keyType == null || keyType.startsWith("EC", ignoreCase = true)) arrayOf(TLS_KEY_ALIAS) else null

            override fun chooseServerAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String? =
                if (keyType == null || keyType.startsWith("EC", ignoreCase = true)) TLS_KEY_ALIAS else null

            override fun getCertificateChain(alias: String?): Array<X509Certificate>? =
                if (alias == TLS_KEY_ALIAS) chain else null

            override fun getPrivateKey(alias: String?): PrivateKey? =
                if (alias == TLS_KEY_ALIAS) privKey else null
        }

        val ctx = SSLContext.getInstance("TLS").apply {
            init(arrayOf(keyManager), null, SecureRandom())
        }
        ctx to fingerprint
    }.getOrNull()
}
