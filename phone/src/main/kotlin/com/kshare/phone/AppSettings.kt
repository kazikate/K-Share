package com.kshare.phone

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Telefon uygulaması ayarları. SharedPreferences'ta saklanır; her ayar Compose durumu olduğu için
 * değişince arayüz kendiliğinden güncellenir.
 */
class AppSettings(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("kshare_settings", Context.MODE_PRIVATE)

    /** [THEME_SYSTEM], [THEME_LIGHT] ya da [THEME_DARK]. */
    var themeMode by mutableIntStateOf(prefs.getInt(KEY_THEME, THEME_SYSTEM))
        private set

    /** Duvar kağıdından renk al (Android 12+). */
    var dynamicColor by mutableStateOf(prefs.getBoolean(KEY_DYNAMIC, true))
        private set

    /** Koyu temada arka plan tam siyah olsun. */
    var amoledBlack by mutableStateOf(prefs.getBoolean(KEY_AMOLED, true))
        private set

    /** Gelen dosya isteklerini sormadan kabul et. */
    var autoAccept by mutableStateOf(prefs.getBoolean(KEY_AUTO_ACCEPT, false))
        private set

    /** Gönder / Al ekranlarındayken ekran kapanmasın. */
    var keepScreenOn by mutableStateOf(prefs.getBoolean(KEY_KEEP_ON, true))
        private set

    /** Onaysız otomatik kabul edilecek güvenilir cihaz adları. */
    var trustedDevices by mutableStateOf(
        prefs.getStringSet(KEY_TRUSTED_DEVICES, emptySet())?.toSet().orEmpty(),
    )
        private set

    /** Paket yükleyici tercihi ([INSTALLER_DEFAULT] .. [INSTALLER_INSTALLERX]). */
    var installerMode by mutableIntStateOf(prefs.getInt(KEY_INSTALLER_MODE, INSTALLER_DEFAULT))
        private set

    /** K-Share Paket Yükleyici'de sistem onay penceresini atlama yöntemi ([BYPASS_NONE], [BYPASS_ROOT], [BYPASS_SHIZUKU]). */
    var bypassBackend by mutableIntStateOf(prefs.getInt(KEY_BYPASS_BACKEND, BYPASS_NONE))
        private set

    fun updateThemeMode(value: Int) {
        themeMode = value
        prefs.edit().putInt(KEY_THEME, value).apply()
    }

    fun updateDynamicColor(value: Boolean) {
        dynamicColor = value
        prefs.edit().putBoolean(KEY_DYNAMIC, value).apply()
    }

    fun updateAmoledBlack(value: Boolean) {
        amoledBlack = value
        prefs.edit().putBoolean(KEY_AMOLED, value).apply()
    }

    fun updateAutoAccept(value: Boolean) {
        autoAccept = value
        prefs.edit().putBoolean(KEY_AUTO_ACCEPT, value).apply()
    }

    fun updateKeepScreenOn(value: Boolean) {
        keepScreenOn = value
        prefs.edit().putBoolean(KEY_KEEP_ON, value).apply()
    }

    fun updateInstallerMode(value: Int) {
        installerMode = value
        prefs.edit().putInt(KEY_INSTALLER_MODE, value).apply()
    }

    fun updateBypassBackend(value: Int) {
        bypassBackend = value
        prefs.edit().putInt(KEY_BYPASS_BACKEND, value).apply()
    }

    fun isTrusted(deviceName: String): Boolean {
        val clean = deviceName.trim()
        return clean.isNotEmpty() && clean in trustedDevices
    }

    fun addTrustedDevice(deviceName: String) {
        val clean = deviceName.trim()
        if (clean.isEmpty()) return
        val next = trustedDevices + clean
        trustedDevices = next
        prefs.edit().putStringSet(KEY_TRUSTED_DEVICES, next).apply()
    }

    fun removeTrustedDevice(deviceName: String) {
        val next = trustedDevices - deviceName
        trustedDevices = next
        prefs.edit().putStringSet(KEY_TRUSTED_DEVICES, next).apply()
    }

    companion object {
        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2

        const val INSTALLER_DEFAULT = 0
        const val INSTALLER_SYSTEM = 1
        const val INSTALLER_KSHARE = 2
        const val INSTALLER_ROOT = 3
        const val INSTALLER_SHIZUKU = 4
        const val INSTALLER_DHIZUKU = 5
        const val INSTALLER_INSTALLERX = 6

        const val BYPASS_NONE = 0
        const val BYPASS_ROOT = 1
        const val BYPASS_SHIZUKU = 2

        private const val KEY_THEME = "theme"
        private const val KEY_DYNAMIC = "dynamic_color"
        private const val KEY_AMOLED = "amoled_black"
        private const val KEY_AUTO_ACCEPT = "auto_accept"
        private const val KEY_KEEP_ON = "keep_screen_on"
        private const val KEY_TRUSTED_DEVICES = "trusted_devices"
        private const val KEY_INSTALLER_MODE = "installer_mode"
        private const val KEY_BYPASS_BACKEND = "bypass_backend"
    }
}
