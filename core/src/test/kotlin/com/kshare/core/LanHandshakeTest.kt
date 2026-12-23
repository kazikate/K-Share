package com.kshare.core

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanHandshakeTest {

    private class TestIdentity {
        val pair: KeyPair = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
        }.generateKeyPair()

        val pubBase64: String = Base64.getEncoder().encodeToString(pair.public.encoded)

        fun sign(message: String): String {
            val sig = Signature.getInstance("SHA256withECDSA").apply {
                initSign(pair.private)
                update(message.toByteArray(StandardCharsets.UTF_8))
            }.sign()
            return Base64.getEncoder().encodeToString(sig)
        }

        companion object {
            fun verify(pubBase64: String, message: String, sigBase64: String): Boolean = runCatching {
                val pub = KeyFactory.getInstance("EC")
                    .generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(pubBase64)))
                Signature.getInstance("SHA256withECDSA").apply {
                    initVerify(pub)
                    update(message.toByteArray(StandardCharsets.UTF_8))
                }.verify(Base64.getDecoder().decode(sigBase64))
            }.getOrDefault(false)
        }
    }

    private fun createPipeStreams(): Pair<Pair<DataInputStream, DataOutputStream>, Pair<DataInputStream, DataOutputStream>> {
        val c2sOut = PipedOutputStream()
        val c2sIn = PipedInputStream(c2sOut, 16 * 1024)
        val s2cOut = PipedOutputStream()
        val s2cIn = PipedInputStream(s2cOut, 16 * 1024)
        val clientStreams = DataInputStream(s2cIn) to DataOutputStream(c2sOut)
        val serverStreams = DataInputStream(c2sIn) to DataOutputStream(s2cOut)
        return clientStreams to serverStreams
    }

    @Test
    fun mutualHandshakeDerivesIdenticalSessionKeyAndSixDigitCode() {
        val clientId = TestIdentity()
        val serverId = TestIdentity()
        val (clientIo, serverIo) = createPipeStreams()
        val exec = Executors.newFixedThreadPool(2)
        var clientShownCode: String? = null

        try {
            val serverFuture = exec.submit<LanHandshakeResult?> {
                LanHandshake.performServerHandshake(
                    inp = serverIo.first,
                    out = serverIo.second,
                    writeLock = Any(),
                    myDeviceId = "P:receiver01",
                    random = SecureRandom(),
                    pinnedKeyLookup = { devId -> if (devId == "P:sender01") clientId.pubBase64 else null },
                    localIdentityPub = { serverId.pubBase64 },
                    signer = serverId::sign,
                    verifier = TestIdentity::verify,
                )
            }
            val clientFuture = exec.submit<LanHandshakeResult?> {
                LanHandshake.performClientHandshake(
                    inp = clientIo.first,
                    out = clientIo.second,
                    writeLock = Any(),
                    myDeviceId = "P:sender01",
                    myDeviceName = "Galaxy Phone",
                    expectedPeerDeviceId = "P:receiver01",
                    random = SecureRandom(),
                    pinnedKeyLookup = { devId -> if (devId == "P:receiver01") serverId.pubBase64 else null },
                    onAuthDigits = { clientShownCode = it },
                    localIdentityPub = { clientId.pubBase64 },
                    signer = clientId::sign,
                    verifier = TestIdentity::verify,
                )
            }

            val serverRes = serverFuture.get(5, TimeUnit.SECONDS)
            val clientRes = clientFuture.get(5, TimeUnit.SECONDS)

            assertNotNull(serverRes)
            assertNotNull(clientRes)
            assertArrayEquals(serverRes!!.sessionKey.encoded, clientRes!!.sessionKey.encoded)
            assertEquals(serverRes.authDigits, clientRes.authDigits)
            assertEquals(serverRes.authDigits, clientShownCode)
            assertTrue(serverRes.authDigits.matches(Regex("\\d{6}")))
            assertEquals(serverRes.transcriptHash, clientRes.transcriptHash)
        } finally {
            exec.shutdownNow()
        }
    }

    @Test
    fun clientRejectsSpoofedPinnedServer() {
        val clientId = TestIdentity()
        val realServerId = TestIdentity()
        val attackerServerId = TestIdentity()
        val (clientIo, serverIo) = createPipeStreams()
        val exec = Executors.newFixedThreadPool(2)

        try {
            val serverFuture = exec.submit<LanHandshakeResult?> {
                runCatching {
                    LanHandshake.performServerHandshake(
                        inp = serverIo.first,
                        out = serverIo.second,
                        writeLock = Any(),
                        myDeviceId = "P:receiver01",
                        random = SecureRandom(),
                        pinnedKeyLookup = { null },
                        localIdentityPub = { attackerServerId.pubBase64 },
                        signer = attackerServerId::sign,
                        verifier = TestIdentity::verify,
                    )
                }.getOrNull()
            }
            val clientFuture = exec.submit<LanHandshakeResult?> {
                LanHandshake.performClientHandshake(
                    inp = clientIo.first,
                    out = clientIo.second,
                    writeLock = Any(),
                    myDeviceId = "P:sender01",
                    myDeviceName = "Galaxy Phone",
                    expectedPeerDeviceId = "P:receiver01",
                    random = SecureRandom(),
                    pinnedKeyLookup = { devId -> if (devId == "P:receiver01") realServerId.pubBase64 else null },
                    onAuthDigits = {},
                    localIdentityPub = { clientId.pubBase64 },
                    signer = clientId::sign,
                    verifier = TestIdentity::verify,
                )
            }

            assertNull(clientFuture.get(5, TimeUnit.SECONDS))
            clientIo.second.close()
            assertNull(serverFuture.get(5, TimeUnit.SECONDS))
        } finally {
            exec.shutdownNow()
        }
    }

    @Test
    fun serverRejectsSpoofedPinnedClient() {
        val realClientId = TestIdentity()
        val attackerClientId = TestIdentity()
        val serverId = TestIdentity()
        val (clientIo, serverIo) = createPipeStreams()
        val exec = Executors.newFixedThreadPool(2)

        try {
            val serverFuture = exec.submit<LanHandshakeResult?> {
                LanHandshake.performServerHandshake(
                    inp = serverIo.first,
                    out = serverIo.second,
                    writeLock = Any(),
                    myDeviceId = "P:receiver01",
                    random = SecureRandom(),
                    pinnedKeyLookup = { devId -> if (devId == "P:sender01") realClientId.pubBase64 else null },
                    localIdentityPub = { serverId.pubBase64 },
                    signer = serverId::sign,
                    verifier = TestIdentity::verify,
                )
            }
            val clientFuture = exec.submit<LanHandshakeResult?> {
                LanHandshake.performClientHandshake(
                    inp = clientIo.first,
                    out = clientIo.second,
                    writeLock = Any(),
                    myDeviceId = "P:sender01",
                    myDeviceName = "Attacker",
                    expectedPeerDeviceId = "P:receiver01",
                    random = SecureRandom(),
                    pinnedKeyLookup = { null },
                    onAuthDigits = {},
                    localIdentityPub = { attackerClientId.pubBase64 },
                    signer = attackerClientId::sign,
                    verifier = TestIdentity::verify,
                )
            }

            assertNull(serverFuture.get(5, TimeUnit.SECONDS))
            assertNotNull(clientFuture.get(5, TimeUnit.SECONDS))
            assertEquals(TransferProtocol.LAN_STATUS_REJECT, clientIo.first.readInt())
        } finally {
            exec.shutdownNow()
        }
    }

    @Test
    fun clientRejectsUnexpectedPeerDeviceId() {
        val clientId = TestIdentity()
        val serverId = TestIdentity()
        val (clientIo, serverIo) = createPipeStreams()
        val exec = Executors.newFixedThreadPool(2)

        try {
            exec.submit {
                runCatching {
                    LanHandshake.performServerHandshake(
                        inp = serverIo.first,
                        out = serverIo.second,
                        writeLock = Any(),
                        myDeviceId = "P:different_id",
                        random = SecureRandom(),
                        pinnedKeyLookup = { null },
                        localIdentityPub = { serverId.pubBase64 },
                        signer = serverId::sign,
                        verifier = TestIdentity::verify,
                    )
                }
            }
            val clientFuture = exec.submit<LanHandshakeResult?> {
                LanHandshake.performClientHandshake(
                    inp = clientIo.first,
                    out = clientIo.second,
                    writeLock = Any(),
                    myDeviceId = "P:sender01",
                    myDeviceName = "Galaxy Phone",
                    expectedPeerDeviceId = "P:expected_id",
                    random = SecureRandom(),
                    pinnedKeyLookup = { null },
                    onAuthDigits = {},
                    localIdentityPub = { clientId.pubBase64 },
                    signer = clientId::sign,
                    verifier = TestIdentity::verify,
                )
            }

            assertNull(clientFuture.get(5, TimeUnit.SECONDS))
        } finally {
            exec.shutdownNow()
        }
    }

    @Test
    fun transcriptHashChangesWhenNonceOrPeerIdTampered() {
        val base = LanHandshake.computeTranscriptHash(
            senderDeviceId = "P:sender01",
            receiverDeviceId = "P:receiver01",
            senderEcdhPub = "pubA",
            receiverEcdhPub = "pubB",
            senderNonce = "nonceSender1234567890",
            receiverNonce = "nonceReceiver12345678",
        )
        val tamperedNonce = LanHandshake.computeTranscriptHash(
            senderDeviceId = "P:sender01",
            receiverDeviceId = "P:receiver01",
            senderEcdhPub = "pubA",
            receiverEcdhPub = "pubB",
            senderNonce = "nonceSender1234567891",
            receiverNonce = "nonceReceiver12345678",
        )
        val tamperedId = LanHandshake.computeTranscriptHash(
            senderDeviceId = "P:sender02",
            receiverDeviceId = "P:receiver01",
            senderEcdhPub = "pubA",
            receiverEcdhPub = "pubB",
            senderNonce = "nonceSender1234567890",
            receiverNonce = "nonceReceiver12345678",
        )
        assertNotEquals(base, tamperedNonce)
        assertNotEquals(base, tamperedId)
    }

    @Test
    fun lengthPrefixedTranscriptPreventsDelimiterCollision() {
        val encA = LanHandshake.encodeTranscriptFields(listOf("KSHARE_KSL2", "ABC|DEF", "GHI"))
        val encB = LanHandshake.encodeTranscriptFields(listOf("KSHARE_KSL2", "ABC", "DEF|GHI"))
        assertFalse(encA.contentEquals(encB))

        val hashA = LanHandshake.computeTranscriptHash(
            senderDeviceId = "ABC|DEF",
            receiverDeviceId = "GHI",
            senderEcdhPub = "pubA",
            receiverEcdhPub = "pubB",
            senderNonce = "nonceSender1234567890",
            receiverNonce = "nonceReceiver12345678",
        )
        val hashB = LanHandshake.computeTranscriptHash(
            senderDeviceId = "ABC",
            receiverDeviceId = "DEF|GHI",
            senderEcdhPub = "pubA",
            receiverEcdhPub = "pubB",
            senderNonce = "nonceSender1234567890",
            receiverNonce = "nonceReceiver12345678",
        )
        assertNotEquals(hashA, hashB)
    }

    @Test
    fun serverRejectsTamperedClientSignature() {
        val clientId = TestIdentity()
        val serverId = TestIdentity()
        val (clientIo, serverIo) = createPipeStreams()
        val exec = Executors.newFixedThreadPool(2)

        try {
            val serverFuture = exec.submit<LanHandshakeResult?> {
                LanHandshake.performServerHandshake(
                    inp = serverIo.first,
                    out = serverIo.second,
                    writeLock = Any(),
                    myDeviceId = "P:receiver01",
                    random = SecureRandom(),
                    pinnedKeyLookup = { null },
                    localIdentityPub = { serverId.pubBase64 },
                    signer = serverId::sign,
                    verifier = TestIdentity::verify,
                )
            }
            val clientFuture = exec.submit<LanHandshakeResult?> {
                LanHandshake.performClientHandshake(
                    inp = clientIo.first,
                    out = clientIo.second,
                    writeLock = Any(),
                    myDeviceId = "P:sender01",
                    myDeviceName = "Galaxy Phone",
                    expectedPeerDeviceId = "P:receiver01",
                    random = SecureRandom(),
                    pinnedKeyLookup = { null },
                    onAuthDigits = {},
                    localIdentityPub = { clientId.pubBase64 },
                    signer = { clientId.sign("TAMPERED_TRANSCRIPT") },
                    verifier = TestIdentity::verify,
                )
            }

            assertNull(serverFuture.get(5, TimeUnit.SECONDS))
            assertNotNull(clientFuture.get(5, TimeUnit.SECONDS))
            assertEquals(TransferProtocol.LAN_STATUS_REJECT, clientIo.first.readInt())
        } finally {
            exec.shutdownNow()
        }
    }

    @Test
    fun clientRejectsTamperedServerSignature() {
        val clientId = TestIdentity()
        val serverId = TestIdentity()
        val (clientIo, serverIo) = createPipeStreams()
        val exec = Executors.newFixedThreadPool(2)

        try {
            val serverFuture = exec.submit<LanHandshakeResult?> {
                runCatching {
                    LanHandshake.performServerHandshake(
                        inp = serverIo.first,
                        out = serverIo.second,
                        writeLock = Any(),
                        myDeviceId = "P:receiver01",
                        random = SecureRandom(),
                        pinnedKeyLookup = { null },
                        localIdentityPub = { serverId.pubBase64 },
                        signer = { serverId.sign("TAMPERED_SERVER_TRANSCRIPT") },
                        verifier = TestIdentity::verify,
                    )
                }.getOrNull()
            }
            val clientFuture = exec.submit<LanHandshakeResult?> {
                LanHandshake.performClientHandshake(
                    inp = clientIo.first,
                    out = clientIo.second,
                    writeLock = Any(),
                    myDeviceId = "P:sender01",
                    myDeviceName = "Galaxy Phone",
                    expectedPeerDeviceId = "P:receiver01",
                    random = SecureRandom(),
                    pinnedKeyLookup = { null },
                    onAuthDigits = {},
                    localIdentityPub = { clientId.pubBase64 },
                    signer = clientId::sign,
                    verifier = TestIdentity::verify,
                )
            }

            assertNull(clientFuture.get(5, TimeUnit.SECONDS))
            clientIo.second.close()
            assertNull(serverFuture.get(5, TimeUnit.SECONDS))
        } finally {
            exec.shutdownNow()
        }
    }
}
