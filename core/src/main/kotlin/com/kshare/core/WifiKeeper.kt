package com.kshare.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.PowerManager
import java.net.Inet4Address
import java.util.concurrent.Executors

/**
 * Aktarım modundayken Wi-Fi'nin uykuya geçmesini engeller (Wear OS dahil).
 * Bluetooth bağlıyken Wear OS'in Wi-Fi yongasını uyandırması için yüksek bant genişliği
 * (TRANSPORT_WIFI + NOT_METERED + INTERNET) isteği açar; internetsiz yerel ağlar için
 * ayrıca yalnızca TRANSPORT_WIFI isteği de tutar.
 */
internal class WifiKeeper(
    private val ctx: Context,
    private val onWifiNetwork: ((Network?) -> Unit)? = null,
) {
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "kshare-wifi-keeper").apply { isDaemon = true }
    }
    private var wifiLock: WifiManager.WifiLock? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var highBwCallback: ConnectivityManager.NetworkCallback? = null
    private var lanOnlyCallback: ConnectivityManager.NetworkCallback? = null
    private var started = false
    @Volatile private var activeNetwork: Network? = null
    @Volatile private var lastIpv4: String? = null

    private val cm: ConnectivityManager?
        get() = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    fun start() {
        executor.execute { startInternal() }
    }

    fun stop() {
        executor.execute { stopInternal() }
    }

    private fun handleNetworkReady(network: Network, ipv4: String? = null) {
        val changed = activeNetwork != network || (ipv4 != null && ipv4 != lastIpv4)
        activeNetwork = network
        if (ipv4 != null) lastIpv4 = ipv4
        runCatching { cm?.bindProcessToNetwork(network) }
        if (changed) {
            onWifiNetwork?.invoke(network)
        }
    }

    private fun handleNetworkLost(network: Network) {
        if (activeNetwork != network) return
        activeNetwork = null
        lastIpv4 = null
        runCatching { cm?.bindProcessToNetwork(null) }
        onWifiNetwork?.invoke(null)
    }

    private fun newWifiCallback(): ConnectivityManager.NetworkCallback =
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val ipv4 = runCatching {
                    cm?.getLinkProperties(network)?.linkAddresses
                        ?.map { it.address }
                        ?.filterIsInstance<Inet4Address>()
                        ?.firstOrNull { !it.isLoopbackAddress }
                        ?.hostAddress
                }.getOrNull()
                handleNetworkReady(network, ipv4)
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                val ipv4 = linkProperties.linkAddresses
                    .map { it.address }
                    .filterIsInstance<Inet4Address>()
                    .firstOrNull { !it.isLoopbackAddress }
                    ?.hostAddress
                if (ipv4 != null) {
                    handleNetworkReady(network, ipv4)
                }
            }

            override fun onLost(network: Network) {
                handleNetworkLost(network)
            }
        }

    private fun startInternal() {
        if (started) return
        started = true
        activeNetwork = null
        lastIpv4 = null

        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        try {
            wifiLock = wm?.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "kshare:wifi")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {
        }
        try {
            multicastLock = wm?.createMulticastLock("kshare:mdns")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {
        }
        try {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kshare:cpu")?.apply {
                setReferenceCounted(false)
                acquire(30 * 60 * 1000L)
            }
        } catch (_: Exception) {
        }

        // 1) Wear OS'te Bluetooth bağlıyken Wi-Fi radyosunu uyandıran yüksek bant genişliği isteği
        try {
            val highBwRequest = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                .build()
            val cb = newWifiCallback()
            highBwCallback = cb
            cm?.requestNetwork(highBwRequest, cb)
        } catch (_: Exception) {
        }

        // 2) İnternet bağlantısı olmayan yerel ağlar (offline LAN) için yedek Wi-Fi isteği
        try {
            val lanOnlyRequest = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            val cb = newWifiCallback()
            lanOnlyCallback = cb
            cm?.requestNetwork(lanOnlyRequest, cb)
        } catch (_: Exception) {
        }
    }

    private fun stopInternal() {
        if (!started) return
        started = false
        activeNetwork = null
        lastIpv4 = null
        try { wifiLock?.takeIf { it.isHeld }?.release() } catch (_: Exception) {}
        wifiLock = null
        try { multicastLock?.takeIf { it.isHeld }?.release() } catch (_: Exception) {}
        multicastLock = null
        try { wakeLock?.takeIf { it.isHeld }?.release() } catch (_: Exception) {}
        wakeLock = null
        try { cm?.bindProcessToNetwork(null) } catch (_: Exception) {}
        try { highBwCallback?.let { cm?.unregisterNetworkCallback(it) } } catch (_: Exception) {}
        highBwCallback = null
        try { lanOnlyCallback?.let { cm?.unregisterNetworkCallback(it) } } catch (_: Exception) {}
        lanOnlyCallback = null
        onWifiNetwork?.invoke(null)
    }
}
