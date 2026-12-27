package com.kshare.desktop.net

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.Locale
import javax.crypto.KeyAgreement
import javax.crypto.spec.SecretKeySpec

internal data class HandshakeResult(
    val peerDeviceId: String,
    val peerName: String,
    val peerIdentityPub: String,
    val sessionKey: SecretKeySpec,
    val authDigits: String,
)

internal object DesktopHandshake {
    private const val NONCE_BYTES = 32

    private fun generateEphemeralEcKeyPair(random: SecureRandom): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), random)
        return kpg.generateKeyPair()
    }

    private fun randomNonceBase64(random: SecureRandom): String {
        val bytes = ByteArray(NONCE_BYTES).also { random.nextBytes(it) }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun computeTranscriptHash(
        senderDeviceId: String,
        receiverDeviceId: String,
        senderEcdhPub: String,
        receiverEcdhPub: String,
        senderNonce: String,
        receiverNonce: String,
    ): String {
        val fields = listOf(
            "KSHARE_KSL2",
            senderDeviceId,
            receiverDeviceId,
            senderEcdhPub,
            receiverEcdhPub,
            senderNonce,
            receiverNonce,
        )
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { data ->
            for (field in fields) {
                val bytes = field.toByteArray(StandardCharsets.UTF_8)
                data.writeInt(bytes.size)
                data.write(bytes)
            }
            data.flush()
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(out.toByteArray())
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    private fun deriveSecrets(
        myPair: KeyPair,
        peerPubBase64: String,
        transcriptHash: String,
    ): Pair<SecretKeySpec, String> {
        val peerPub = KeyFactory.getInstance("EC")
            .generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(peerPubBase64)))
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(myPair.private)
        ka.doPhase(peerPub, true)
        val shared = ka.generateSecret()
        val hashBytes = transcriptHash.toByteArray(StandardCharsets.UTF_8)

        val mdKey = MessageDigest.getInstance("SHA-256").apply {
            update("KSHARE_LAN_KEY_V2|".toByteArray(StandardCharsets.UTF_8))
            update(shared)
            update(hashBytes)
        }.digest()

        val mdCode = MessageDigest.getInstance("SHA-256").apply {
            update("KSHARE_LAN_CODE_V2|".toByteArray(StandardCharsets.UTF_8))
            update(shared)
            update(hashBytes)
        }.digest()

        val rawInt = ((mdCode[0].toInt() and 0x7F) shl 24) or
            ((mdCode[1].toInt() and 0xFF) shl 16) or
            ((mdCode[2].toInt() and 0xFF) shl 8) or
            (mdCode[3].toInt() and 0xFF)
        val digits = String.format(Locale.US, "%06d", rawInt % 1_000_000)

        return SecretKeySpec(mdKey, "AES") to digits
    }

    private fun verifyPeerSignature(
        peerIdentityPub: String,
        pinnedPubKey: String?,
        payload: String,
        signature: String,
    ): Boolean {
        if (peerIdentityPub.isBlank() || signature.isBlank()) return false
        if (pinnedPubKey != null && peerIdentityPub != pinnedPubKey) return false
        return DesktopIdentity.verify(pinnedPubKey ?: peerIdentityPub, payload, signature)
    }

    fun performServerHandshake(
        inp: DataInputStream,
        out: DataOutputStream,
        writeLock: Any,
        myDeviceId: String,
        random: SecureRandom,
    ): HandshakeResult? {
        if (inp.readInt() != DesktopProtocol.LAN_CTRL_MAGIC_V2) return null

        val peerDeviceId = inp.readUTF().trim()
        val peerName = inp.readUTF().trim().ifEmpty { "K-Share" }
        val peerEcdhPub = inp.readUTF().trim()
        val peerIdentityPub = inp.readUTF().trim()
        val senderNonce = inp.readUTF().trim()
        if (peerDeviceId.isEmpty() || peerEcdhPub.isEmpty() || senderNonce.length !in 16..128) return null

        val myEcdh = generateEphemeralEcKeyPair(random)
        val myEcdhPub = Base64.getEncoder().encodeToString(myEcdh.public.encoded)
        val myIdPub = DesktopIdentity.publicKeyBase64().orEmpty()
        if (myIdPub.isBlank()) return null
        val receiverNonce = randomNonceBase64(random)

        val transcriptHash = computeTranscriptHash(
            senderDeviceId = peerDeviceId,
            receiverDeviceId = myDeviceId,
            senderEcdhPub = peerEcdhPub,
            receiverEcdhPub = myEcdhPub,
            senderNonce = senderNonce,
            receiverNonce = receiverNonce,
        )
        val (sessionKey, authDigits) = deriveSecrets(myEcdh, peerEcdhPub, transcriptHash)
        val serverSig = DesktopIdentity.sign("KSHARE_LAN_S2C|$transcriptHash") ?: return null

        synchronized(writeLock) {
            out.writeUTF(myDeviceId)
            out.writeUTF(myEcdhPub)
            out.writeUTF(myIdPub)
            out.writeUTF(receiverNonce)
            out.writeUTF(serverSig)
            out.flush()
        }

        val clientSig = inp.readUTF().trim()
        val pinned = DesktopTrustedKeyStore.getPublicKey(peerDeviceId)
        val ok = verifyPeerSignature(peerIdentityPub, pinned, "KSHARE_LAN_C2S|$transcriptHash", clientSig)
        if (!ok) {
            synchronized(writeLock) {
                out.writeInt(DesktopProtocol.LAN_STATUS_REJECT)
                out.flush()
            }
            return null
        }

        return HandshakeResult(peerDeviceId, peerName, peerIdentityPub, sessionKey, authDigits)
    }

    fun performClientHandshake(
        inp: DataInputStream,
        out: DataOutputStream,
        writeLock: Any,
        myDeviceId: String,
        myDeviceName: String,
        expectedPeerDeviceId: String?,
        random: SecureRandom,
        onAuthDigits: (String) -> Unit,
    ): HandshakeResult? {
        val myEcdh = generateEphemeralEcKeyPair(random)
        val myEcdhPub = Base64.getEncoder().encodeToString(myEcdh.public.encoded)
        val myIdPub = DesktopIdentity.publicKeyBase64().orEmpty()
        if (myIdPub.isBlank()) return null
        val senderNonce = randomNonceBase64(random)

        synchronized(writeLock) {
            out.writeInt(DesktopProtocol.LAN_CTRL_MAGIC_V2)
            out.writeUTF(myDeviceId)
            out.writeUTF(myDeviceName)
            out.writeUTF(myEcdhPub)
            out.writeUTF(myIdPub)
            out.writeUTF(senderNonce)
            out.flush()
        }

        val peerDeviceId = inp.readUTF().trim()
        val peerEcdhPub = inp.readUTF().trim()
        val peerIdentityPub = inp.readUTF().trim()
        val receiverNonce = inp.readUTF().trim()
        val serverSig = inp.readUTF().trim()
        if (peerDeviceId.isEmpty() || peerEcdhPub.isEmpty() || receiverNonce.length !in 16..128) return null
        if (expectedPeerDeviceId != null && peerDeviceId != expectedPeerDeviceId) return null

        val transcriptHash = computeTranscriptHash(
            senderDeviceId = myDeviceId,
            receiverDeviceId = peerDeviceId,
            senderEcdhPub = myEcdhPub,
            receiverEcdhPub = peerEcdhPub,
            senderNonce = senderNonce,
            receiverNonce = receiverNonce,
        )
        val pinned = DesktopTrustedKeyStore.getPublicKey(peerDeviceId)
        val ok = verifyPeerSignature(peerIdentityPub, pinned, "KSHARE_LAN_S2C|$transcriptHash", serverSig)
        if (!ok) return null

        val (sessionKey, authDigits) = deriveSecrets(myEcdh, peerEcdhPub, transcriptHash)
        onAuthDigits(authDigits)

        val clientSig = DesktopIdentity.sign("KSHARE_LAN_C2S|$transcriptHash") ?: return null
        synchronized(writeLock) {
            out.writeUTF(clientSig)
            out.flush()
        }

        return HandshakeResult(peerDeviceId, "", peerIdentityPub, sessionKey, authDigits)
    }
}
