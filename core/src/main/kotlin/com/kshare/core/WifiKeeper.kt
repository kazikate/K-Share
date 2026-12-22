package com.kshare.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.PowerManager
import java.util.concurrent.Executors

/**
 * Aktarım modundayken Wi-Fi'nin uykuya geçmesini engeller (Wear OS dahil).
 * Tüm sistem servisi / Binder IPC çağrıları tek bir arka plan iş parçacığında sıralı çalışır;
 * açılışta ana iş parçacığını (UI) asla bloklamaz.
 */
internal class WifiKeeper(private val ctx: Context) {
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "kshare-wifi-keeper").apply { isDaemon = true }
    }
    private var wifiLock: WifiManager.WifiLock? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var started = false

    private val cm: ConnectivityManager?
        get() = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    fun start() {
        executor.execute { startInternal() }
    }

    fun stop() {
        executor.execute { stopInternal() }
    }

    private fun startInternal() {
        if (started) return
        started = true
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
        try {
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    runCatching { cm?.bindProcessToNetwork(network) }
                }

                override fun onLost(network: Network) {
                    runCatching { cm?.bindProcessToNetwork(null) }
                }
            }
            callback = cb
            cm?.requestNetwork(request, cb)
        } catch (_: Exception) {
        }
    }

    private fun stopInternal() {
        if (!started) return
        started = false
        try { wifiLock?.takeIf { it.isHeld }?.release() } catch (_: Exception) {}
        wifiLock = null
        try { multicastLock?.takeIf { it.isHeld }?.release() } catch (_: Exception) {}
        multicastLock = null
        try { wakeLock?.takeIf { it.isHeld }?.release() } catch (_: Exception) {}
        wakeLock = null
        try { cm?.bindProcessToNetwork(null) } catch (_: Exception) {}
        try { callback?.let { cm?.unregisterNetworkCallback(it) } } catch (_: Exception) {}
        callback = null
    }
}
