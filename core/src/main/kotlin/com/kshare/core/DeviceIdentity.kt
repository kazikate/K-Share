package com.kshare.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Android Keystore destekli EC (P-256) cihaz kimliği.
 * Özel anahtar cihazdan dışarı çıkamaz; challenge-response doğrulaması için kullanılır.
 */
internal object DeviceIdentity {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "kshare_device_identity_v1"
    private const val SIGN_ALGO = "SHA256withECDSA"

    @Volatile private var cachedEntry: KeyStore.PrivateKeyEntry? = null
    @Volatile private var cachedPubBase64: String? = null

    @Synchronized
    private fun ensureKeyEntry(): KeyStore.PrivateKeyEntry? {
        cachedEntry?.let { return it }
        return runCatching {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = ks.getEntry(KEY_ALIAS, null) as? KeyStore.PrivateKeyEntry
            val entry = if (existing != null) {
                existing
            } else {
                val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, KEYSTORE_PROVIDER)
                val spec = KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .build()
                kpg.initialize(spec)
                kpg.generateKeyPair()
                ks.getEntry(KEY_ALIAS, null) as? KeyStore.PrivateKeyEntry
            }
            cachedEntry = entry
            entry
        }.getOrNull()
    }

    fun publicKeyBase64(): String? {
        cachedPubBase64?.let { return it }
        return runCatching {
            val cert = ensureKeyEntry()?.certificate ?: return@runCatching null
            Base64.getEncoder().encodeToString(cert.publicKey.encoded).also { cachedPubBase64 = it }
        }.getOrNull()
    }

    fun sign(message: String): String? = runCatching {
        val priv = ensureKeyEntry()?.privateKey ?: return@runCatching null
        val sig = Signature.getInstance(SIGN_ALGO).apply {
            initSign(priv)
            update(message.toByteArray(StandardCharsets.UTF_8))
        }.sign()
        Base64.getEncoder().encodeToString(sig)
    }.getOrNull()

    fun verify(publicKeyBase64: String, message: String, signatureBase64: String): Boolean = runCatching {
        val pubBytes = Base64.getDecoder().decode(publicKeyBase64)
        val sigBytes = Base64.getDecoder().decode(signatureBase64)
        val pubKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(pubBytes))
        Signature.getInstance(SIGN_ALGO).apply {
            initVerify(pubKey)
            update(message.toByteArray(StandardCharsets.UTF_8))
        }.verify(sigBytes)
    }.getOrDefault(false)
}

data class TrustedPeerRecord(
    val deviceId: String,
    val name: String,
    val publicKey: String,
)

/**
 * Güvenilir cihazların sabitlenmiş (pinned) açık anahtarlarını saklar.
 */
object TrustedKeyStore {
    private const val PREFS_NAME = "kshare_trusted_keys_v1"
    private const val KEY_ENTRIES = "entries"
    private const val SEP = '\u001F'

    private val pendingTrust = ConcurrentHashMap<String, String>()
    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    @Volatile private var cachedMap: Map<String, TrustedPeerRecord>? = null

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyChanged() {
        listeners.forEach { runCatching { it() } }
    }

    fun markPendingTrust(ctx: Context, deviceId: String, deviceName: String) {
        val cleanId = deviceId.trim()
        if (cleanId.isEmpty() || cleanId.startsWith("legacy:")) return
        pendingTrust[cleanId] = deviceName.trim().ifEmpty { cleanId }
    }

    internal fun consumePendingTrust(deviceId: String): String? = pendingTrust.remove(deviceId)

    internal fun pin(ctx: Context, deviceId: String, deviceName: String, publicKey: String) {
        val cleanId = deviceId.trim()
        val cleanKey = publicKey.trim()
        if (cleanId.isEmpty() || cleanId.startsWith("legacy:") || cleanKey.isEmpty()) return
        val cleanName = deviceName.trim().ifEmpty { cleanId }
        val all = loadMap(ctx).toMutableMap()
        all[cleanId] = TrustedPeerRecord(cleanId, cleanName, cleanKey)
        saveMap(ctx, all)
        notifyChanged()
    }

    fun getPublicKey(ctx: Context, deviceId: String): String? {
        val cleanId = deviceId.trim()
        if (cleanId.isEmpty() || cleanId.startsWith("legacy:")) return null
        return loadMap(ctx)[cleanId]?.publicKey
    }

    fun hasPinnedKey(ctx: Context, deviceId: String): Boolean = getPublicKey(ctx, deviceId) != null

    fun listAll(ctx: Context): List<TrustedPeerRecord> = loadMap(ctx).values.toList()

    fun remove(ctx: Context, deviceId: String) {
        pendingTrust.remove(deviceId)
        val all = loadMap(ctx).toMutableMap()
        if (all.remove(deviceId) != null) {
            saveMap(ctx, all)
            notifyChanged()
        }
    }

    @Synchronized
    private fun loadMap(ctx: Context): Map<String, TrustedPeerRecord> {
        cachedMap?.let { return it }
        val prefs = ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getStringSet(KEY_ENTRIES, emptySet()).orEmpty()
        val map = LinkedHashMap<String, TrustedPeerRecord>()
        for (entry in raw) {
            val parts = entry.split(SEP)
            if (parts.size < 3) continue
            val id = parts[0].trim()
            val name = parts[1].trim()
            val pub = parts[2].trim()
            if (id.isNotEmpty() && !id.startsWith("legacy:") && pub.isNotEmpty()) {
                map[id] = TrustedPeerRecord(id, name.ifEmpty { id }, pub)
            }
        }
        cachedMap = map
        return map
    }

    @Synchronized
    private fun saveMap(ctx: Context, map: Map<String, TrustedPeerRecord>) {
        val copy = LinkedHashMap(map)
        cachedMap = copy
        val prefs = ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val encoded = copy.values.map { r -> "${r.deviceId}$SEP${r.name}$SEP${r.publicKey}" }.toSet()
        prefs.edit().putStringSet(KEY_ENTRIES, encoded).apply()
    }
}
