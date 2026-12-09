package com.kshare.core

import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.provider.Settings

object WifiHelper {
    fun isEnabled(ctx: Context): Boolean {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        return wm?.isWifiEnabled == true
    }

    /** Wi-Fi ayarlarını açar; açılamazsa false döner. */
    fun openSettings(ctx: Context): Boolean {
        val intents = listOf(
            Intent(Settings.ACTION_WIFI_SETTINGS),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
        )
        for (i in intents) {
            try {
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }
}
