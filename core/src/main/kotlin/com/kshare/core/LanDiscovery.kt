package com.kshare.core

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import java.net.Inet4Address
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

internal data class LanPeer(
    val deviceId: String,
    val name: String,
    val isWatch: Boolean,
    val host: String,
    val port: Int,
)

/**
 * Yerel ağda (LAN) mDNS / DNS-SD (_kshare._tcp.) üzerinden cihaz duyurusu ve keşfi yapar.
 * Kendi cihaz kimliğini filtreler ve her cihazı tekil [LanPeer.deviceId] ile bildirir.
 */
internal class LanDiscovery(
    context: Context,
    private val myDeviceId: String,
    private val onPeerFound: (LanPeer) -> Unit,
    private val onPeerLost: (String) -> Unit,
) {
    private val nsd = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()

    private var regListener: NsdManager.RegistrationListener? = null
    private var discListener: NsdManager.DiscoveryListener? = null
    private val serviceToDeviceId = ConcurrentHashMap<String, String>()
    private val infoCallbacks = ConcurrentHashMap<String, Any>()

    @Volatile private var registeredServiceName: String? = null

    fun startAdvertising(deviceName: String, port: Int) {
        stopAdvertising()
        val mgr = nsd ?: return
        if (port <= 0) return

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

    fun stopAdvertising() {
        val mgr = nsd ?: return
        val listener = regListener ?: return
        regListener = null
        registeredServiceName = null
        runCatching { mgr.unregisterService(listener) }
    }

    fun startDiscovery() {
        stopDiscovery()
        val mgr = nsd ?: return

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!serviceInfo.serviceType.startsWith(SERVICE_TYPE_PREFIX)) return
                if (serviceInfo.serviceName == registeredServiceName) return
                resolve(mgr, serviceInfo)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                unregisterCallback(mgr, serviceInfo.serviceName)
                val deviceId = serviceToDeviceId.remove(serviceInfo.serviceName) ?: return
                onPeerLost(deviceId)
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

    fun stopDiscovery() {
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
        stopAdvertising()
        stopDiscovery()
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
                    onPeerLost(devId)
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
        onPeerFound(LanPeer(deviceId, name, isWatch, ipv4, port))
    }

    private companion object {
        const val SERVICE_TYPE = "_kshare._tcp."
        const val SERVICE_TYPE_PREFIX = "_kshare._tcp"
        const val ATTR_ID = "id"
        const val ATTR_NAME = "name"
        const val ATTR_VER = "v"
        const val PROTOCOL_VER = "2"
    }
}
