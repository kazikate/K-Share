package com.kshare.phone

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kshare.core.TrustedKeyStore
import com.kshare.core.TrustedPeerRecord

/**
 * Telefon uygulaması ayarları. SharedPreferences'ta saklanır; güvenilir cihazlar
 * [TrustedKeyStore] üzerinden kriptografik açık anahtarla eşleştirilir.
 */
class AppSettings(context: Context) {
    private val appCtx = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val prefs = appCtx.getSharedPreferences("kshare_settings", Context.MODE_PRIVATE)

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

    /** İsteğe bağlı aktarım istatistikleri (varsayılan kapalı). */
    var statsEnabled by mutableStateOf(prefs.getBoolean(KEY_STATS_ENABLED, false))
        private set

    /** Telefonda TV arayüzünü test etmek için önizleme modu. */
    var forceTvMode by mutableStateOf(prefs.getBoolean(KEY_FORCE_TV, false))
        private set

    /** Ayarlar listesinde gösterilen kriptografik olarak sabitlenmiş güvenilir cihazlar. */
    var trustedDevices by mutableStateOf(formatTrustedLabels(TrustedKeyStore.listAll(appCtx)))
        private set

    /** Paket yükleyici tercihi ([INSTALLER_DEFAULT] .. [INSTALLER_INSTALLERX]). */
    var installerMode by mutableIntStateOf(prefs.getInt(KEY_INSTALLER_MODE, INSTALLER_DEFAULT))
        private set

    /** K-Share Paket Yükleyici'de sistem onay penceresini atlama yöntemi ([BYPASS_NONE], [BYPASS_ROOT], [BYPASS_SHIZUKU]). */
    var bypassBackend by mutableIntStateOf(prefs.getInt(KEY_BYPASS_BACKEND, BYPASS_NONE))
        private set

    init {
        TrustedKeyStore.addListener {
            mainHandler.post {
                trustedDevices = formatTrustedLabels(TrustedKeyStore.listAll(appCtx))
            }
        }
    }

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

    fun updateStatsEnabled(value: Boolean) {
        statsEnabled = value
        prefs.edit().putBoolean(KEY_STATS_ENABLED, value).apply()
    }

    fun updateForceTvMode(value: Boolean) {
        forceTvMode = value
        prefs.edit().putBoolean(KEY_FORCE_TV, value).apply()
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
     * Yalnızca açık anahtarı sabitlenmiş cihazları güvenilir sayar.
     * Bağlantı açıldığında KShareEngine ayrıca ECDSA challenge-response doğrulaması yapar.
     */
    fun isTrusted(deviceId: String): Boolean = TrustedKeyStore.hasPinnedKey(appCtx, deviceId)

    /**
     * Cihazı güvenilir olarak işaretler; bağlantı açılıp ECDSA kimlik kanıtı doğrulandığında
     * açık anahtarı TrustedKeyStore'a kalıcı olarak sabitlenir.
     */
    fun addTrustedDevice(deviceId: String, deviceName: String) {
        TrustedKeyStore.markPendingTrust(appCtx, deviceId, deviceName)
    }

    fun removeTrustedDevice(labelOrId: String) {
        val records = TrustedKeyStore.listAll(appCtx)
        val match = records.firstOrNull { r ->
            r.deviceId == labelOrId || formatTrustedLabel(r) == labelOrId
        }
        if (match != null) {
            TrustedKeyStore.remove(appCtx, match.deviceId)
        }
    }

    private fun formatTrustedLabels(records: List<TrustedPeerRecord>): Set<String> =
        records.map { formatTrustedLabel(it) }.toSet()

    private fun formatTrustedLabel(record: TrustedPeerRecord): String {
        val shortId = record.deviceId.substringAfter(':', record.deviceId).takeLast(4)
        return "${record.name} · $shortId"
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
        private const val KEY_STATS_ENABLED = "stats_enabled"
        private const val KEY_FORCE_TV = "force_tv_mode"
        private const val KEY_INSTALLER_MODE = "installer_mode"
        private const val KEY_BYPASS_BACKEND = "bypass_backend"
    }
}
