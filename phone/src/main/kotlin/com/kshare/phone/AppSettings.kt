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

    private var trustedDeviceMap: Map<String, String> = loadTrustedEntries()

    /** Ayarlar listesinde gösterilen güvenilir cihaz etiketleri ("Cihaz Adı · son4"). */
    var trustedDevices by mutableStateOf(formatTrustedLabels(trustedDeviceMap))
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

    /**
     * Yalnızca sabit cihaz kimliği (P:<uid> / W:<uid>) eşleşen cihazları güvenilir sayar.
     * Eski yalnızca-isim tabanlı kimlikler (legacy:) güvenlik için kabul edilmez.
     */
    fun isTrusted(deviceId: String): Boolean {
        val cleanId = deviceId.trim()
        if (cleanId.isEmpty() || cleanId.startsWith("legacy:")) return false
        return cleanId in trustedDeviceMap
    }

    fun addTrustedDevice(deviceId: String, deviceName: String) {
        val cleanId = deviceId.trim()
        if (cleanId.isEmpty() || cleanId.startsWith("legacy:")) return
        val cleanName = deviceName.trim().ifEmpty { cleanId }
        val next = trustedDeviceMap + (cleanId to cleanName)
        persistTrustedEntries(next)
    }

    fun removeTrustedDevice(labelOrId: String) {
        val next = trustedDeviceMap.filterNot { (id, name) ->
            id == labelOrId || formatTrustedLabel(id, name) == labelOrId
        }
        persistTrustedEntries(next)
    }

    private fun loadTrustedEntries(): Map<String, String> {
        val raw = prefs.getStringSet(KEY_TRUSTED_ENTRIES, emptySet()).orEmpty()
        val map = LinkedHashMap<String, String>()
        for (entry in raw) {
            val sep = entry.indexOf(ENTRY_SEP)
            if (sep <= 0) continue
            val id = entry.substring(0, sep).trim()
            val name = entry.substring(sep + 1).trim()
            if (id.isNotEmpty() && !id.startsWith("legacy:")) {
                map[id] = name.ifEmpty { id }
            }
        }
        return map
    }

    private fun persistTrustedEntries(map: Map<String, String>) {
        trustedDeviceMap = map
        trustedDevices = formatTrustedLabels(map)
        val encoded = map.entries.map { (id, name) -> "$id$ENTRY_SEP$name" }.toSet()
        prefs.edit().putStringSet(KEY_TRUSTED_ENTRIES, encoded).apply()
    }

    private fun formatTrustedLabels(map: Map<String, String>): Set<String> =
        map.entries.map { (id, name) -> formatTrustedLabel(id, name) }.toSet()

    private fun formatTrustedLabel(id: String, name: String): String {
        val shortId = id.substringAfter(':', id).takeLast(4)
        return "$name · $shortId"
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

        private const val ENTRY_SEP = '\u001F'
        private const val KEY_THEME = "theme"
        private const val KEY_DYNAMIC = "dynamic_color"
        private const val KEY_AMOLED = "amoled_black"
        private const val KEY_AUTO_ACCEPT = "auto_accept"
        private const val KEY_KEEP_ON = "keep_screen_on"
        private const val KEY_TRUSTED_ENTRIES = "trusted_device_entries_v2"
        private const val KEY_INSTALLER_MODE = "installer_mode"
        private const val KEY_BYPASS_BACKEND = "bypass_backend"
    }
}
