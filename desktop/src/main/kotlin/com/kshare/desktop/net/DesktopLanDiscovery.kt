package com.kshare.desktop.net

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

internal class DesktopLanDiscovery(
    private val myDeviceId: String,
    private val onPeerFound: (LanPeer) -> Unit,
    private val onPeerLost: (String) -> Unit,
) {
    private val lastSeen = ConcurrentHashMap<String, Long>()
    @Volatile private var advRunning = false
    @Volatile private var discRunning = false
    @Volatile private var listenSocket: DatagramSocket? = null
    private var advThread: Thread? = null
    private var discThread: Thread? = null

    @Synchronized
    fun startAdvertising(deviceName: String, port: Int) {
        stopAdvertising()
        if (port <= 0) return

        advRunning = true
        val safeName = deviceName.replace("|", " ").trim().take(32).ifEmpty { "K-Share PC" }
        val payload = "${DesktopProtocol.UDP_MAGIC}|$myDeviceId|$port|$safeName"
            .toByteArray(StandardCharsets.UTF_8)

        advThread = Thread({
            var boundSock: DatagramSocket? = null
            var fallbackSock: DatagramSocket? = null
            try {
                val bindIp = findLocalLanIp()
                boundSock = runCatching {
                    if (!bindIp.isNullOrBlank()) {
                        DatagramSocket(InetSocketAddress(InetAddress.getByName(bindIp), 0))
                    } else {
                        null
                    }
                }.getOrNull()?.apply { broadcast = true }

                fallbackSock = DatagramSocket().apply { broadcast = true }

                while (advRunning) {
                    val activeIp = bindIp ?: findLocalLanIp()
                    val targets = collectBroadcastAddresses(activeIp)
                    for (addr in targets) {
                        val packet = DatagramPacket(payload, payload.size, addr, DesktopProtocol.UDP_PORT)
                        val sent = boundSock?.let { runCatching { it.send(packet); true }.getOrDefault(false) } ?: false
                        if (!sent) {
                            runCatching { fallbackSock.send(packet) }
                        }
                    }
                    try {
                        Thread.sleep(DesktopProtocol.UDP_BEACON_INTERVAL_MS)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            } catch (_: Exception) {
            } finally {
                runCatching { boundSock?.close() }
                runCatching { fallbackSock?.close() }
            }
        }, "kshare-desktop-lan-adv").apply {
            isDaemon = true
            start()
        }
    }

    @Synchronized
    fun stopAdvertising() {
        advRunning = false
        advThread?.interrupt()
        advThread = null
    }

    @Synchronized
    fun startDiscovery() {
        stopDiscovery()
        discRunning = true
        discThread = Thread({
            var sock: DatagramSocket? = null
            try {
                sock = DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    bind(InetSocketAddress(DesktopProtocol.UDP_PORT))
                    soTimeout = 1_500
                }
                listenSocket = sock
                val buf = ByteArray(512)

                while (discRunning && !sock.isClosed) {
                    try {
                        val pkt = DatagramPacket(buf, buf.size)
                        sock.receive(pkt)
                        val host = (pkt.address as? Inet4Address)
                            ?.takeIf { !it.isLoopbackAddress }
                            ?.hostAddress
                        if (host != null) {
                            val text = String(pkt.data, pkt.offset, pkt.length, StandardCharsets.UTF_8)
                            parseUdpBeacon(text, host)?.let { peer ->
                                lastSeen[peer.deviceId] = System.currentTimeMillis()
                                onPeerFound(peer)
                            }
                        }
                    } catch (_: SocketTimeoutException) {
                    } catch (_: Exception) {
                        if (!discRunning) break
                    }

                    val now = System.currentTimeMillis()
                    val expired = lastSeen.entries
                        .filter { now - it.value > DesktopProtocol.UDP_PEER_TTL_MS }
                        .map { it.key }
                    for (devId in expired) {
                        if (lastSeen.remove(devId) != null) {
                            onPeerLost(devId)
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                if (listenSocket === sock) listenSocket = null
                runCatching { sock?.close() }
            }
        }, "kshare-desktop-lan-disc").apply {
            isDaemon = true
            start()
        }
    }

    @Synchronized
    fun stopDiscovery() {
        discRunning = false
        runCatching { listenSocket?.close() }
        listenSocket = null
        discThread?.interrupt()
        discThread = null
        lastSeen.clear()
    }

    fun stopAll() {
        stopAdvertising()
        stopDiscovery()
    }

    private fun parseUdpBeacon(raw: String, host: String): LanPeer? {
        val parts = raw.split('|', limit = 4)
        if (parts.size < 4 || parts[0] != DesktopProtocol.UDP_MAGIC) return null
        val deviceId = parts[1].trim()
        if (deviceId.isEmpty() || deviceId == myDeviceId) return null
        val port = parts[2].toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        val name = parts[3].trim().ifEmpty { "K-Share" }
        return LanPeer(
            deviceId = deviceId,
            name = name,
            type = PeerDeviceType.fromDeviceId(deviceId),
            host = host,
            port = port,
        )
    }

    companion object {
        private val VIRTUAL_HINTS = listOf(
            "virtual", "vmware", "vbox", "vethernet", "wsl", "hyper-v",
            "docker", "br-", "tun", "tap", "tailscale", "zerotier", "hamachi",
        )

        fun collectBroadcastAddresses(bindIp: String? = null): List<InetAddress> {
            val out = LinkedHashSet<InetAddress>()
            if (!bindIp.isNullOrBlank()) {
                val octets = bindIp.split('.')
                if (octets.size == 4) {
                    runCatching { out += InetAddress.getByName("${octets[0]}.${octets[1]}.${octets[2]}.255") }
                }
            }
            runCatching {
                val ifaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                for (ni in ifaces) {
                    if (!ni.isUp || ni.isLoopback) continue
                    for (ia in ni.interfaceAddresses) {
                        val bcast = ia.broadcast
                        if (bcast is Inet4Address) {
                            out += bcast
                            continue
                        }
                        val ipv4 = ia.address as? Inet4Address ?: continue
                        if (ipv4.isLoopbackAddress || !ipv4.isSiteLocalAddress) continue
                        val prefix = ia.networkPrefixLength.toInt()
                        if (prefix in 1..30) {
                            val bytes = ipv4.address
                            val ipInt = ((bytes[0].toInt() and 0xFF) shl 24) or
                                ((bytes[1].toInt() and 0xFF) shl 16) or
                                ((bytes[2].toInt() and 0xFF) shl 8) or
                                (bytes[3].toInt() and 0xFF)
                            val mask = (-1) shl (32 - prefix)
                            val bcastInt = ipInt or mask.inv()
                            val bcastBytes = byteArrayOf(
                                (bcastInt ushr 24).toByte(),
                                (bcastInt ushr 16).toByte(),
                                (bcastInt ushr 8).toByte(),
                                bcastInt.toByte(),
                            )
                            runCatching { out += InetAddress.getByAddress(bcastBytes) }
                        }
                    }
                }
            }
            runCatching { out += InetAddress.getByName("255.255.255.255") }
            return out.toList()
        }

        fun findLocalLanIp(): String? {
            val ifaces = runCatching {
                NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            }.getOrDefault(emptyList())

            var preferred: String? = null
            var fallback: String? = null

            for (ni in ifaces) {
                if (!ni.isUp || ni.isLoopback || ni.isPointToPoint) continue
                val label = "${ni.name} ${ni.displayName.orEmpty()}".lowercase(Locale.ROOT)
                val isVirtual = VIRTUAL_HINTS.any { it in label }

                val ipv4 = ni.inetAddresses.toList()
                    .filterIsInstance<Inet4Address>()
                    .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
                    ?.hostAddress ?: continue

                if (!isVirtual) {
                    val isPrimary = "eth" in label || "en" in label || "wlan" in label ||
                        "wi-fi" in label || "wifi" in label || "wireless" in label
                    if (isPrimary) return ipv4
                    if (preferred == null) preferred = ipv4
                } else if (fallback == null) {
                    fallback = ipv4
                }
            }
            return preferred ?: fallback
        }
    }
}
