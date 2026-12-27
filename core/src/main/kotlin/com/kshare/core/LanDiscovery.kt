package com.kshare.core

import android.content.Context
import android.net.Network
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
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
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

internal data class LanPeer(
    val deviceId: String,
    val name: String,
    val isWatch: Boolean,
    val isDesktop: Boolean = false,
    val host: String,
    val port: Int,
)

/**
 * Yerel ağda (LAN) hem mDNS / DNS-SD (_kshare._tcp.) hem de UDP Broadcast + Aktif Probe (45871)
 * üzerinden cihaz duyurusu ve keşfi yapar. Tüm NsdManager IPC çağrıları arka plan
 * iş parçacığında sıralı çalışır; UI iş parçacığını bloklamaz.
 */
internal class LanDiscovery(
    private val context: Context,
    private val myDeviceId: String,
    private val onPeerFound: (LanPeer) -> Unit,
    private val onPeerLost: (String) -> Unit,
) {
    private val nsd: NsdManager? by lazy {
        context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    }
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "kshare-lan-nsd").apply { isDaemon = true }
    }

    private var regListener: NsdManager.RegistrationListener? = null
    private var discListener: NsdManager.DiscoveryListener? = null
    private val serviceToDeviceId = ConcurrentHashMap<String, String>()
    private val infoCallbacks = ConcurrentHashMap<String, Any>()
    private val udpLastSeen = ConcurrentHashMap<String, Long>()

    @Volatile private var activeWifiNetwork: Network? = null
    @Volatile private var registeredServiceName: String? = null
    @Volatile private var udpAdvRunning = false
    @Volatile private var udpDiscRunning = false
    @Volatile private var udpAdvGen = 0
    @Volatile private var udpDiscGen = 0
    @Volatile private var udpAdvSocket: DatagramSocket? = null
    @Volatile private var udpListenSocket: DatagramSocket? = null
    private var udpAdvThread: Thread? = null
    private var udpDiscThread: Thread? = null
    private var lastAdvName: String = "K-Share"
    private var lastAdvPort: Int = 0

    fun onWifiNetworkChanged(network: Network?) {
        executor.execute {
            activeWifiNetwork = network
            if (network != null) {
                if (udpDiscRunning) {
                    startUdpDiscoveryInternal()
                }
                if (udpAdvRunning && lastAdvPort > 0) {
                    startUdpAdvertisingInternal(lastAdvName, lastAdvPort)
                }
            }
        }
    }

    fun startAdvertising(deviceName: String, port: Int) {
        executor.execute {
            val hadPrev = regListener != null
            stopAdvertisingInternal()
            if (port <= 0) return@execute
            if (hadPrev) {
                runCatching { Thread.sleep(150L) }
            }

            // 1) mDNS / DNS-SD duyurusu
            nsd?.let { mgr ->
                val shortId = myDeviceId.substringAfter(':', myDeviceId).takeLast(6)
                val info = NsdServiceInfo().apply {
                    serviceName = "KShare-$shortId"
                    serviceType = SERVICE_TYPE
                    setPort(port)
                    setAttribute(ATTR_ID, myDeviceId)
                    setAttribute(ATTR_NAME, deviceName.take(32))
                    setAttribute(ATTR_VER, PROTOCOL_VER)
                }
                val listener = object : NsdManager.RegistrationListener {
                    override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                        registeredServiceName = serviceInfo.serviceName
                    }

                    override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        registeredServiceName = null
                    }

                    override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
                        registeredServiceName = null
                    }

                    override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        registeredServiceName = null
                    }
                }
                regListener = listener
                runCatching { mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
            }

            // 2) UDP Broadcast duyurusu + Probe yanıtlayıcı
            lastAdvName = deviceName
            lastAdvPort = port
            udpAdvRunning = true
            startUdpAdvertisingInternal(deviceName, port)
        }
    }

    private fun startUdpAdvertisingInternal(deviceName: String, port: Int) {
        val gen = ++udpAdvGen
        runCatching { udpAdvSocket?.close() }
        udpAdvSocket = null
        udpAdvThread?.interrupt()
        udpAdvThread = null

        val safeName = deviceName.replace("|", " ").trim().take(32).ifEmpty { "K-Share" }
        val payload = "$UDP_MAGIC|$myDeviceId|$port|$safeName".toByteArray(StandardCharsets.UTF_8)
        val wifiNet = activeWifiNetwork

        udpAdvThread = Thread({
            var sock: DatagramSocket? = null
            var boundToUdpPort = false
            try {
                sock = try {
                    DatagramSocket(null).apply {
                        reuseAddress = true
                        broadcast = true
                        bind(InetSocketAddress(UDP_PORT))
                        soTimeout = 500
                    }.also { boundToUdpPort = true }
                } catch (_: Exception) {
                    DatagramSocket().apply {
                        broadcast = true
                        soTimeout = 500
                    }
                }
                if (wifiNet != null) {
                    runCatching { wifiNet.bindSocket(sock) }
                }
                udpAdvSocket = sock

                val rxBuf = ByteArray(256)
                var lastBeaconMs = 0L
                while (udpAdvRunning && udpAdvGen == gen && !sock.isClosed) {
                    val now = System.currentTimeMillis()
                    if (now - lastBeaconMs >= UDP_BEACON_INTERVAL_MS) {
                        lastBeaconMs = now
                        val targets = collectBroadcastAddresses(findWifiIpv4())
                        for (addr in targets) {
                            runCatching {
                                sock.send(DatagramPacket(payload, payload.size, addr, UDP_PORT))
                            }
                        }
                    }

                    if (boundToUdpPort) {
                        try {
                            val pkt = DatagramPacket(rxBuf, rxBuf.size)
                            sock.receive(pkt)
                            val text = String(pkt.data, pkt.offset, pkt.length, StandardCharsets.UTF_8)
                            if (isProbeFromOtherDevice(text)) {
                                runCatching {
                                    sock.send(DatagramPacket(payload, payload.size, pkt.address, pkt.port))
                                }
                                if (pkt.port != UDP_PORT) {
                                    runCatching {
                                        sock.send(DatagramPacket(payload, payload.size, pkt.address, UDP_PORT))
                                    }
                                }
                            }
                        } catch (_: SocketTimeoutException) {
                        } catch (_: Exception) {
                            if (!udpAdvRunning || udpAdvGen != gen) break
                        }
                    } else {
                        try {
                            Thread.sleep(500L)
                        } catch (_: InterruptedException) {
                            break
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                if (udpAdvSocket === sock) udpAdvSocket = null
                runCatching { sock?.close() }
            }
        }, "kshare-lan-adv").apply {
            isDaemon = true
            start()
        }
    }

    fun stopAdvertising() {
        executor.execute { stopAdvertisingInternal() }
    }

    private fun stopAdvertisingInternal() {
        udpAdvRunning = false
        udpAdvGen++
        lastAdvPort = 0
        runCatching { udpAdvSocket?.close() }
        udpAdvSocket = null
        udpAdvThread?.interrupt()
        udpAdvThread = null

        val mgr = nsd ?: return
        val listener = regListener ?: return
        regListener = null
        registeredServiceName = null
        runCatching { mgr.unregisterService(listener) }
    }

    fun startDiscovery() {
        executor.execute {
            val hadPrev = discListener != null
            stopDiscoveryInternal()
            if (hadPrev) {
                runCatching { Thread.sleep(150L) }
            }

            // 1) mDNS / DNS-SD keşfi
            nsd?.let { mgr ->
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String) = Unit

                    override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                        if (!serviceInfo.serviceType.contains(SERVICE_TYPE_PREFIX)) return
                        if (serviceInfo.serviceName == registeredServiceName) return
                        resolve(mgr, serviceInfo)
                    }

                    override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                        unregisterCallback(mgr, serviceInfo.serviceName)
                        val deviceId = serviceToDeviceId.remove(serviceInfo.serviceName) ?: return
                        if (!udpLastSeen.containsKey(deviceId)) {
                            onPeerLost(deviceId)
                        }
                    }

                    override fun onDiscoveryStopped(serviceType: String) = Unit

                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                        runCatching { mgr.stopServiceDiscovery(this) }
                    }

                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                        runCatching { mgr.stopServiceDiscovery(this) }
                    }
                }
                discListener = listener
                runCatching { mgr.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
            }

            // 2) UDP Broadcast dinleyicisi + wlan0 üzerinden Aktif Probe gönderici
            udpDiscRunning = true
            startUdpDiscoveryInternal()
        }
    }

    private fun startUdpDiscoveryInternal() {
        val gen = ++udpDiscGen
        runCatching { udpListenSocket?.close() }
        udpListenSocket = null
        udpDiscThread?.interrupt()
        udpDiscThread = null

        val wifiNet = activeWifiNetwork
        val probePayload = "$UDP_PROBE_MAGIC|$myDeviceId".toByteArray(StandardCharsets.UTF_8)

        udpDiscThread = Thread({
            var sock: DatagramSocket? = null
            var boundProbeSock: DatagramSocket? = null
            var boundProbeIp: String? = null
            try {
                sock = DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    bind(InetSocketAddress(UDP_PORT))
                    soTimeout = 500
                }
                if (wifiNet != null) {
                    runCatching { wifiNet.bindSocket(sock) }
                }
                udpListenSocket = sock
                val buf = ByteArray(512)
                var lastProbeMs = 0L

                while (udpDiscRunning && udpDiscGen == gen && !sock.isClosed) {
                    val nowBefore = System.currentTimeMillis()
                    if (nowBefore - lastProbeMs >= UDP_PROBE_INTERVAL_MS) {
                        lastProbeMs = nowBefore
                        val currentWifiIp = findWifiIpv4()
                        if (currentWifiIp != null && currentWifiIp != boundProbeIp) {
                            runCatching { boundProbeSock?.close() }
                            boundProbeSock = runCatching {
                                DatagramSocket(InetSocketAddress(InetAddress.getByName(currentWifiIp), 0)).apply {
                                    broadcast = true
                                }.also { s ->
                                    if (wifiNet != null) runCatching { wifiNet.bindSocket(s) }
                                }
                            }.getOrNull()
                            boundProbeIp = if (boundProbeSock != null) currentWifiIp else null
                        }
                        for (addr in collectBroadcastAddresses(currentWifiIp)) {
                            val pkt = DatagramPacket(probePayload, probePayload.size, addr, UDP_PORT)
                            runCatching { sock.send(pkt) }
                            boundProbeSock?.let { runCatching { it.send(pkt) } }
                        }
                    }

                    try {
                        val pkt = DatagramPacket(buf, buf.size)
                        sock.receive(pkt)
                        val host = (pkt.address as? Inet4Address)?.takeIf { !it.isLoopbackAddress }?.hostAddress
                        if (host != null) {
                            val text = String(pkt.data, pkt.offset, pkt.length, StandardCharsets.UTF_8)
                            parseUdpBeacon(text, host)?.let { peer ->
                                udpLastSeen[peer.deviceId] = System.currentTimeMillis()
                                onPeerFound(peer)
                            }
                        }
                    } catch (_: SocketTimeoutException) {
                    } catch (_: Exception) {
                        if (!udpDiscRunning || udpDiscGen != gen) break
                    }

                    val now = System.currentTimeMillis()
                    val expired = udpLastSeen.entries
                        .filter { now - it.value > UDP_PEER_TTL_MS }
                        .map { it.key }
                    for (devId in expired) {
                        udpLastSeen.remove(devId)
                        if (!serviceToDeviceId.containsValue(devId)) {
                            onPeerLost(devId)
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                if (udpListenSocket === sock) udpListenSocket = null
                runCatching { boundProbeSock?.close() }
                runCatching { sock?.close() }
            }
        }, "kshare-lan-disc").apply {
            isDaemon = true
            start()
        }
    }

    fun stopDiscovery() {
        executor.execute { stopDiscoveryInternal() }
    }

    private fun stopDiscoveryInternal() {
        udpDiscRunning = false
        udpDiscGen++
        runCatching { udpListenSocket?.close() }
        udpListenSocket = null
        udpDiscThread?.interrupt()
        udpDiscThread = null
        udpLastSeen.clear()

        val mgr = nsd ?: return
        val listener = discListener
        discListener = null
        if (listener != null) {
            runCatching { mgr.stopServiceDiscovery(listener) }
        }
        infoCallbacks.keys.toList().forEach { unregisterCallback(mgr, it) }
        infoCallbacks.clear()
        serviceToDeviceId.clear()
    }

    fun stopAll() {
        executor.execute {
            stopAdvertisingInternal()
            stopDiscoveryInternal()
        }
    }

    private fun isProbeFromOtherDevice(raw: String): Boolean {
        val parts = raw.split('|', limit = 3)
        if (parts.size < 2 || parts[0] != UDP_PROBE_MAGIC) return false
        val senderId = parts[1].trim()
        return senderId.isNotEmpty() && senderId != myDeviceId
    }

    private fun parseUdpBeacon(raw: String, host: String): LanPeer? {
        val parts = raw.split('|', limit = 4)
        if (parts.size < 4 || parts[0] != UDP_MAGIC) return null
        val deviceId = parts[1].trim()
        if (deviceId.isEmpty() || deviceId == myDeviceId) return null
        val port = parts[2].toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        val name = parts[3].trim().ifEmpty { "K-Share" }
        return LanPeer(
            deviceId = deviceId,
            name = name,
            isWatch = deviceId.startsWith("W:"),
            isDesktop = deviceId.startsWith("D:"),
            host = host,
            port = port,
        )
    }

    private fun findWifiIpv4(): String? {
        var fallback: String? = null
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (ni in ifaces) {
                if (!ni.isUp || ni.isLoopback || ni.isPointToPoint) continue
                val name = ni.name.orEmpty().lowercase(Locale.ROOT)
                val ipv4 = ni.inetAddresses.toList()
                    .filterIsInstance<Inet4Address>()
                    .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
                    ?.hostAddress ?: continue
                if ("wlan" in name || "wifi" in name || "eth" in name) return ipv4
                if (fallback == null) fallback = ipv4
            }
        }
        return fallback
    }

    private fun collectBroadcastAddresses(wifiIp: String? = null): List<InetAddress> {
        val out = LinkedHashSet<InetAddress>()
        if (!wifiIp.isNullOrBlank()) {
            val octets = wifiIp.split('.')
            if (octets.size == 4) {
                runCatching { out += InetAddress.getByName("${octets[0]}.${octets[1]}.${octets[2]}.255") }
            }
        }
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (ni in ifaces) {
                if (!ni.isUp || ni.isLoopback || ni.isPointToPoint) continue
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

    private fun resolve(mgr: NsdManager, info: NsdServiceInfo) {
        if (Build.VERSION.SDK_INT >= 34) {
            unregisterCallback(mgr, info.serviceName)
            val cb = object : NsdManager.ServiceInfoCallback {
                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                    infoCallbacks.remove(info.serviceName)
                }

                override fun onServiceUpdated(serviceInfo: NsdServiceInfo) {
                    handleResolved(serviceInfo)
                }

                override fun onServiceLost() {
                    val devId = serviceToDeviceId.remove(info.serviceName) ?: return
                    if (!udpLastSeen.containsKey(devId)) {
                        onPeerLost(devId)
                    }
                }

                override fun onServiceInfoCallbackUnregistered() = Unit
            }
            infoCallbacks[info.serviceName] = cb
            runCatching { mgr.registerServiceInfoCallback(info, executor, cb) }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                mgr.resolveService(
                    info,
                    object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                        override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                            handleResolved(serviceInfo)
                        }
                    },
                )
            }
        }
    }

    private fun unregisterCallback(mgr: NsdManager, serviceName: String) {
        if (Build.VERSION.SDK_INT >= 34) {
            val cb = infoCallbacks.remove(serviceName) as? NsdManager.ServiceInfoCallback ?: return
            runCatching { mgr.unregisterServiceInfoCallback(cb) }
        }
    }

    private fun handleResolved(info: NsdServiceInfo) {
        val attrs = info.attributes
        val deviceId = attrs[ATTR_ID]?.toString(StandardCharsets.UTF_8)?.trim().orEmpty()
        if (deviceId.isEmpty() || deviceId == myDeviceId) return

        val name = attrs[ATTR_NAME]?.toString(StandardCharsets.UTF_8)?.trim()
            ?.ifEmpty { info.serviceName } ?: info.serviceName
        val isWatch = deviceId.startsWith("W:")
        val isDesktop = deviceId.startsWith("D:")

        val ipv4 = if (Build.VERSION.SDK_INT >= 34) {
            info.hostAddresses.filterIsInstance<Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress }?.hostAddress
        } else {
            @Suppress("DEPRECATION")
            (info.host as? Inet4Address)?.takeIf { !it.isLoopbackAddress }?.hostAddress
        } ?: return

        val port = info.port
        if (port <= 0) return

        serviceToDeviceId[info.serviceName] = deviceId
        onPeerFound(LanPeer(deviceId, name, isWatch, isDesktop, ipv4, port))
    }

    private companion object {
        const val SERVICE_TYPE = "_kshare._tcp."
        const val SERVICE_TYPE_PREFIX = "_kshare._tcp"
        const val ATTR_ID = "id"
        const val ATTR_NAME = "name"
        const val ATTR_VER = "v"
        const val PROTOCOL_VER = "2"
        const val UDP_PORT = 45871
        const val UDP_MAGIC = "KSLAN2"
        const val UDP_PROBE_MAGIC = "KSLAN2_PROBE"
        const val UDP_BEACON_INTERVAL_MS = 1_500L
        const val UDP_PROBE_INTERVAL_MS = 1_500L
        const val UDP_PEER_TTL_MS = 6_000L
    }
}
