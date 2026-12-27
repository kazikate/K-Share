package com.kshare.desktop.net

import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.Properties
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet

data class TrustedPeerRecord(
    val deviceId: String,
    val name: String,
    val publicKey: String,
)

internal object DesktopStorage {
    val configDir: File
        get() = File(System.getProperty("user.home"), ".kshare").apply { mkdirs() }

    val defaultDownloadDir: File
        get() = File(File(System.getProperty("user.home"), "Downloads"), "K-Share").apply { mkdirs() }
}

internal object DesktopIdentity {
    private const val SIGN_ALGO = "SHA256withECDSA"
    private val identityFile: File get() = File(DesktopStorage.configDir, "identity.properties")

    @Volatile private var cachedPair: KeyPair? = null
    @Volatile private var cachedUid: String? = null

    val deviceId: String
        get() = "D:${ensureUid()}"

    @Synchronized
    private fun ensureUid(): String {
        cachedUid?.let { return it }
        val props = loadProps()
        val existing = props.getProperty("uid")?.trim()?.takeIf { it.isNotEmpty() }
        if (existing != null) {
            cachedUid = existing
            return existing
        }
        val created = UUID.randomUUID().toString().replace("-", "").take(12)
        props.setProperty("uid", created)
        saveProps(props)
        cachedUid = created
        return created
    }

    @Synchronized
    private fun ensureKeyPair(): KeyPair? {
        cachedPair?.let { return it }
        return runCatching {
            val props = loadProps()
            val pubB64 = props.getProperty("pub")?.trim()
            val privB64 = props.getProperty("priv")?.trim()
            val kf = KeyFactory.getInstance("EC")

            val pair = if (!pubB64.isNullOrEmpty() && !privB64.isNullOrEmpty()) {
                val pub = kf.generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(pubB64)))
                val priv = kf.generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(privB64)))
                KeyPair(pub, priv)
            } else {
                val kpg = KeyPairGenerator.getInstance("EC")
                kpg.initialize(ECGenParameterSpec("secp256r1"))
                kpg.generateKeyPair().also { generated ->
                    props.setProperty("pub", Base64.getEncoder().encodeToString(generated.public.encoded))
                    props.setProperty("priv", Base64.getEncoder().encodeToString(generated.private.encoded))
                    if (props.getProperty("uid").isNullOrBlank()) {
                        props.setProperty("uid", UUID.randomUUID().toString().replace("-", "").take(12))
                    }
                    saveProps(props)
                }
            }
            cachedPair = pair
            pair
        }.getOrNull()
    }

    fun publicKeyBase64(): String? = ensureKeyPair()?.public?.encoded?.let {
        Base64.getEncoder().encodeToString(it)
    }

    fun sign(message: String): String? = runCatching {
        val priv = ensureKeyPair()?.private ?: return@runCatching null
        val sig = Signature.getInstance(SIGN_ALGO).apply {
            initSign(priv)
            update(message.toByteArray(StandardCharsets.UTF_8))
        }.sign()
        Base64.getEncoder().encodeToString(sig)
    }.getOrNull()

    fun verify(publicKeyBase64: String, message: String, signatureBase64: String): Boolean = runCatching {
        val pubKey = KeyFactory.getInstance("EC")
            .generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(publicKeyBase64)))
        val sigBytes = Base64.getDecoder().decode(signatureBase64)
        Signature.getInstance(SIGN_ALGO).apply {
            initVerify(pubKey)
            update(message.toByteArray(StandardCharsets.UTF_8))
        }.verify(sigBytes)
    }.getOrDefault(false)

    private fun loadProps(): Properties = Properties().apply {
        if (identityFile.exists()) {
            runCatching { identityFile.inputStream().use(::load) }
        }
    }

    private fun saveProps(props: Properties) {
        runCatching {
            identityFile.outputStream().use { props.store(it, "K-Share Desktop Identity") }
            identityFile.setReadable(false, false)
            identityFile.setReadable(true, true)
            identityFile.setWritable(false, false)
            identityFile.setWritable(true, true)
        }
    }
}

object DesktopTrustedKeyStore {
    private const val SEP = '\u001F'
    private val storeFile: File get() = File(DesktopStorage.configDir, "trusted_peers.properties")
    private val pendingTrust = ConcurrentHashMap<String, String>()
    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    @Volatile private var cachedMap: Map<String, TrustedPeerRecord>? = null

    fun addListener(listener: () -> Unit) { listeners.add(listener) }
    fun removeListener(listener: () -> Unit) { listeners.remove(listener) }

    fun markPendingTrust(deviceId: String, deviceName: String) {
        val clean = deviceId.trim()
        if (clean.isEmpty() || clean.startsWith("legacy:")) return
        pendingTrust[clean] = deviceName.trim().ifEmpty { clean }
    }

    internal fun consumePendingTrust(deviceId: String): String? = pendingTrust.remove(deviceId)

    internal fun pin(deviceId: String, deviceName: String, publicKey: String) {
        val id = deviceId.trim()
        val key = publicKey.trim()
        if (id.isEmpty() || key.isEmpty()) return
        val all = loadMap().toMutableMap()
        all[id] = TrustedPeerRecord(id, deviceName.trim().ifEmpty { id }, key)
        saveMap(all)
        listeners.forEach { runCatching { it() } }
    }

    fun getPublicKey(deviceId: String): String? = loadMap()[deviceId.trim()]?.publicKey
    fun hasPinnedKey(deviceId: String): Boolean = getPublicKey(deviceId) != null
    fun listAll(): List<TrustedPeerRecord> = loadMap().values.toList()

    fun remove(deviceId: String) {
        pendingTrust.remove(deviceId)
        val all = loadMap().toMutableMap()
        if (all.remove(deviceId) != null) {
            saveMap(all)
            listeners.forEach { runCatching { it() } }
        }
    }

    @Synchronized
    private fun loadMap(): Map<String, TrustedPeerRecord> {
        cachedMap?.let { return it }
        val props = Properties()
        if (storeFile.exists()) {
            runCatching { storeFile.inputStream().use(props::load) }
        }
        val map = LinkedHashMap<String, TrustedPeerRecord>()
        for (name in props.stringPropertyNames()) {
            val raw = props.getProperty(name).orEmpty()
            val sepIdx = raw.indexOf(SEP)
            if (sepIdx <= 0) continue
            val peerName = raw.substring(0, sepIdx).trim()
            val pub = raw.substring(sepIdx + 1).trim()
            if (pub.isNotEmpty()) {
                map[name] = TrustedPeerRecord(name, peerName.ifEmpty { name }, pub)
            }
        }
        cachedMap = map
        return map
    }

    @Synchronized
    private fun saveMap(map: Map<String, TrustedPeerRecord>) {
        val copy = LinkedHashMap(map)
        cachedMap = copy
        val props = Properties()
        copy.values.forEach { r -> props.setProperty(r.deviceId, "${r.name}$SEP${r.publicKey}") }
        runCatching { storeFile.outputStream().use { props.store(it, "K-Share Trusted Peers") } }
    }
}
