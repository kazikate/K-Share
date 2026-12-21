package com.kshare.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.PowerManager

/** Aktarım modundayken Wi-Fi'nin uykuya geçmesini engeller (Wear OS dahil). */
internal class WifiKeeper(private val ctx: Context) {
    private var wifiLock: WifiManager.WifiLock? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var started = false
    private val isWatch =
        ctx.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_WATCH)

    private val cm: ConnectivityManager?
        get() = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    fun start() {
        if (started) return
        started = true
        try {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "kshare:wifi").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {
        }
        try {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kshare:cpu").apply {
                setReferenceCounted(false)
                acquire(30 * 60 * 1000L)
            }
        } catch (_: Exception) {
        }
        // Ağa bağlama yalnızca saatte gerekli. Telefonda süreci Wi-Fi'ye sabitlemek Nearby'nin
        // radyo geçişleriyle çakışıp 8007 hatalarına yol açabiliyordu.
        if (!isWatch) return
        try {
            // Wear OS: bu istek sistemin Wi-Fi'yi açık tutmasını sağlar
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    cm?.bindProcessToNetwork(network)
                }

                override fun onLost(network: Network) {
                    cm?.bindProcessToNetwork(null)
                }
            }
            callback = cb
            cm?.requestNetwork(request, cb)
        } catch (_: Exception) {
        }
    }

    fun stop() {
        if (!started) return
        started = false
        try { wifiLock?.takeIf { it.isHeld }?.release() } catch (_: Exception) {}
        wifiLock = null
        try { wakeLock?.takeIf { it.isHeld }?.release() } catch (_: Exception) {}
        wakeLock = null
        try { cm?.bindProcessToNetwork(null) } catch (_: Exception) {}
        try { callback?.let { cm?.unregisterNetworkCallback(it) } } catch (_: Exception) {}
        callback = null
    }
}
