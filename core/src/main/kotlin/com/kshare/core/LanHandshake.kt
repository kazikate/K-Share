package com.kshare.core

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

internal data class LanHandshakeResult(
    val peerDeviceId: String,
    val peerName: String,
    val peerIdentityPub: String,
    val sessionKey: SecretKeySpec,
    val authDigits: String,
    val transcriptHash: String,
)

/**
 * Çift yönlü kimlik doğrulamalı ve transkript-bağlı ECDH (P-256) LAN el sıkışması (KSL2).
 *
 * Her iki taraf da geçici ECDH açık anahtarlarını, cihaz kimliklerini ve oturum nonce
 * değerlerini kapsayan uzunluk-önekli SHA-256 transkript özetini kendi kalıcı cihaz anahtarıyla imzalar.
 * Sabitlenmiş (pinned) güvenilir cihaz varsa açık anahtar birebir eşleşmek zorundadır.
 */
internal object LanHandshake {

    private const val NONCE_BYTES = 32

    fun generateEphemeralEcKeyPair(random: SecureRandom): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), random)
        return kpg.generateKeyPair()
    }

    fun randomNonceBase64(random: SecureRandom): String {
        val bytes = ByteArray(NONCE_BYTES)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    internal fun encodeTranscriptFields(fields: List<String>): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { data ->
            for (field in fields) {
                val bytes = field.toByteArray(StandardCharsets.UTF_8)
                data.writeInt(bytes.size)
                data.write(bytes)
            }
            data.flush()
        }
        return out.toByteArray()
    }

    fun computeTranscriptHash(
        senderDeviceId: String,
        receiverDeviceId: String,
        senderEcdhPub: String,
        receiverEcdhPub: String,
        senderNonce: String,
        receiverNonce: String,
    ): String {
        val md = MessageDigest.getInstance("SHA-256")
        val encoded = encodeTranscriptFields(
            listOf(
                "KSHARE_KSL2",
                senderDeviceId,
                receiverDeviceId,
                senderEcdhPub,
                receiverEcdhPub,
                senderNonce,
                receiverNonce,
            ),
        )
        val digest = md.digest(encoded)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun serverTranscriptPayload(transcriptHash: String): String = "KSHARE_LAN_S2C|$transcriptHash"

    fun clientTranscriptPayload(transcriptHash: String): String = "KSHARE_LAN_C2S|$transcriptHash"

    fun deriveSecrets(
        myPair: KeyPair,
        peerPubBase64: String,
        transcriptHash: String,
    ): Pair<SecretKeySpec, String> {
        val peerBytes = Base64.getDecoder().decode(peerPubBase64)
        val peerPub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(peerBytes))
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
        verifier: (String, String, String) -> Boolean,
    ): Boolean {
        if (peerIdentityPub.isBlank() || signature.isBlank()) return false
        if (pinnedPubKey != null) {
            if (peerIdentityPub != pinnedPubKey) return false
            return verifier(pinnedPubKey, payload, signature)
        }
        return verifier(peerIdentityPub, payload, signature)
    }

    /**
     * Alıcı (Sunucu) tarafı KSL2 el sıkışması.
     * Doğrulama başarısızsa null döner.
     */
    fun performServerHandshake(
        inp: DataInputStream,
        out: DataOutputStream,
        writeLock: Any,
        myDeviceId: String,
        random: SecureRandom,
        pinnedKeyLookup: (String) -> String?,
        localIdentityPub: () -> String? = DeviceIdentity::publicKeyBase64,
        signer: (String) -> String? = DeviceIdentity::sign,
        verifier: (String, String, String) -> Boolean = DeviceIdentity::verify,
    ): LanHandshakeResult? {
        if (inp.readInt() != TransferProtocol.LAN_CTRL_MAGIC_V2) return null

        val peerDeviceId = inp.readUTF().trim()
        val peerName = inp.readUTF().trim().ifEmpty { "K-Share" }
        val peerEcdhPub = inp.readUTF().trim()
        val peerIdentityPub = inp.readUTF().trim()
        val senderNonce = inp.readUTF().trim()

        if (peerDeviceId.isEmpty() || peerEcdhPub.isEmpty() || senderNonce.length !in 16..128) {
            return null
        }

        val myEcdh = generateEphemeralEcKeyPair(random)
        val myEcdhPub = Base64.getEncoder().encodeToString(myEcdh.public.encoded)
        val myIdPub = localIdentityPub().orEmpty()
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
        val serverSig = signer(serverTranscriptPayload(transcriptHash)) ?: return null
        if (myIdPub.isBlank()) return null

        synchronized(writeLock) {
            out.writeUTF(myDeviceId)
            out.writeUTF(myEcdhPub)
            out.writeUTF(myIdPub)
            out.writeUTF(receiverNonce)
            out.writeUTF(serverSig)
            out.flush()
        }

        val clientSig = inp.readUTF().trim()
        val pinnedPubKey = pinnedKeyLookup(peerDeviceId)
        val clientVerified = verifyPeerSignature(
            peerIdentityPub = peerIdentityPub,
            pinnedPubKey = pinnedPubKey,
            payload = clientTranscriptPayload(transcriptHash),
            signature = clientSig,
            verifier = verifier,
        )
        if (!clientVerified) {
            synchronized(writeLock) {
                out.writeInt(TransferProtocol.LAN_STATUS_REJECT)
                out.flush()
            }
            return null
        }

        return LanHandshakeResult(
            peerDeviceId = peerDeviceId,
            peerName = peerName,
            peerIdentityPub = peerIdentityPub,
            sessionKey = sessionKey,
            authDigits = authDigits,
            transcriptHash = transcriptHash,
        )
    }

    /**
     * Gönderici (İstemci) tarafı KSL2 el sıkışması.
     * Alıcının imzası veya sabitlenmiş anahtarı doğrulanamazsa null döner.
     */
    fun performClientHandshake(
        inp: DataInputStream,
        out: DataOutputStream,
        writeLock: Any,
        myDeviceId: String,
        myDeviceName: String,
        expectedPeerDeviceId: String?,
        random: SecureRandom,
        pinnedKeyLookup: (String) -> String?,
        onAuthDigits: (String) -> Unit,
        localIdentityPub: () -> String? = DeviceIdentity::publicKeyBase64,
        signer: (String) -> String? = DeviceIdentity::sign,
        verifier: (String, String, String) -> Boolean = DeviceIdentity::verify,
    ): LanHandshakeResult? {
        val myEcdh = generateEphemeralEcKeyPair(random)
        val myEcdhPub = Base64.getEncoder().encodeToString(myEcdh.public.encoded)
        val myIdPub = localIdentityPub().orEmpty()
        if (myIdPub.isBlank()) return null
        val senderNonce = randomNonceBase64(random)

        synchronized(writeLock) {
            out.writeInt(TransferProtocol.LAN_CTRL_MAGIC_V2)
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

        if (peerDeviceId.isEmpty() || peerEcdhPub.isEmpty() || receiverNonce.length !in 16..128) {
            return null
        }
        if (expectedPeerDeviceId != null && peerDeviceId != expectedPeerDeviceId) {
            return null
        }

        val transcriptHash = computeTranscriptHash(
            senderDeviceId = myDeviceId,
            receiverDeviceId = peerDeviceId,
            senderEcdhPub = myEcdhPub,
            receiverEcdhPub = peerEcdhPub,
            senderNonce = senderNonce,
            receiverNonce = receiverNonce,
        )

        val pinnedPubKey = pinnedKeyLookup(peerDeviceId)
        val serverVerified = verifyPeerSignature(
            peerIdentityPub = peerIdentityPub,
            pinnedPubKey = pinnedPubKey,
            payload = serverTranscriptPayload(transcriptHash),
            signature = serverSig,
            verifier = verifier,
        )
        if (!serverVerified) return null

        val (sessionKey, authDigits) = deriveSecrets(myEcdh, peerEcdhPub, transcriptHash)
        onAuthDigits(authDigits)

        val clientSig = signer(clientTranscriptPayload(transcriptHash)) ?: return null
        synchronized(writeLock) {
            out.writeUTF(clientSig)
            out.flush()
        }

        return LanHandshakeResult(
            peerDeviceId = peerDeviceId,
            peerName = "",
            peerIdentityPub = peerIdentityPub,
            sessionKey = sessionKey,
            authDigits = authDigits,
            transcriptHash = transcriptHash,
        )
    }
}
