package com.kshare.desktop.net

import com.kshare.desktop.DesktopI18n
import java.io.File
import java.net.InetAddress
import java.util.Properties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class DesktopSettingsState(
    val deviceName: String = DesktopSettings.defaultDeviceName(),
    val downloadDir: File = DesktopStorage.defaultDownloadDir,
    val themeMode: Int = DesktopSettings.THEME_DARK,
    val languageMode: Int = DesktopSettings.LANG_SYSTEM,
    val amoledBlack: Boolean = true,
    val parallelEnabled: Boolean = true,
    val minimizeToTray: Boolean = true,
    val statsEnabled: Boolean = true,
    val autoAccept: Boolean = false,
    val autoUpdate: Boolean = true,
    val trustedPeers: List<TrustedPeerRecord> = emptyList(),
)

class DesktopSettings {
    private val file: File get() = File(DesktopStorage.configDir, "settings.properties")
    private val _state = MutableStateFlow(load())
    val state: StateFlow<DesktopSettingsState> = _state.asStateFlow()

    private val trustListener: () -> Unit = {
        _state.update { it.copy(trustedPeers = DesktopTrustedKeyStore.listAll()) }
    }

    init {
        DesktopI18n.setMode(_state.value.languageMode)
        DesktopTrustedKeyStore.addListener(trustListener)
    }

    fun dispose() {
        DesktopTrustedKeyStore.removeListener(trustListener)
    }

    fun updateDeviceName(name: String) {
        val clean = name.trim().take(32).ifEmpty { defaultDeviceName() }
        updateAndSave { it.copy(deviceName = clean) }
    }

    fun resetDeviceName() = updateAndSave { it.copy(deviceName = defaultDeviceName()) }

    fun updateDownloadDir(dir: File) {
        dir.mkdirs()
        updateAndSave { it.copy(downloadDir = dir) }
    }

    fun updateThemeMode(mode: Int) = updateAndSave { it.copy(themeMode = mode.coerceIn(0, 2)) }

    fun updateLanguageMode(mode: Int) {
        val clamped = mode.coerceIn(LANG_SYSTEM, LANG_EN)
        DesktopI18n.setMode(clamped)
        updateAndSave { it.copy(languageMode = clamped) }
    }

    fun updateAmoledBlack(enabled: Boolean) = updateAndSave { it.copy(amoledBlack = enabled) }
    fun updateParallelEnabled(enabled: Boolean) = updateAndSave { it.copy(parallelEnabled = enabled) }
    fun updateMinimizeToTray(enabled: Boolean) = updateAndSave { it.copy(minimizeToTray = enabled) }
    fun updateStatsEnabled(enabled: Boolean) = updateAndSave { it.copy(statsEnabled = enabled) }
    fun updateAutoAccept(enabled: Boolean) = updateAndSave { it.copy(autoAccept = enabled) }
    fun updateAutoUpdate(enabled: Boolean) = updateAndSave { it.copy(autoUpdate = enabled) }

    fun removeTrustedDevice(deviceId: String) {
        DesktopTrustedKeyStore.remove(deviceId)
    }

    fun isTrustedOrAutoAccept(deviceId: String): Boolean =
        _state.value.autoAccept || DesktopTrustedKeyStore.hasPinnedKey(deviceId)

    private fun updateAndSave(transform: (DesktopSettingsState) -> DesktopSettingsState) {
        val next = transform(_state.value)
        _state.value = next
        save(next)
    }

    private fun load(): DesktopSettingsState {
        val props = Properties()
        if (file.exists()) {
            runCatching { file.inputStream().use(props::load) }
        }
        val dirPath = props.getProperty("download_dir")?.trim().orEmpty()
        val downloadDir = if (dirPath.isNotEmpty()) File(dirPath).apply { mkdirs() } else DesktopStorage.defaultDownloadDir
        val lang = props.getProperty("language_mode")?.toIntOrNull()?.coerceIn(LANG_SYSTEM, LANG_EN) ?: LANG_SYSTEM
        DesktopI18n.setMode(lang)
        return DesktopSettingsState(
            deviceName = props.getProperty("device_name")?.trim()?.takeIf { it.isNotEmpty() } ?: defaultDeviceName(),
            downloadDir = downloadDir,
            themeMode = props.getProperty("theme_mode")?.toIntOrNull()?.coerceIn(0, 2) ?: THEME_DARK,
            languageMode = lang,
            amoledBlack = props.getProperty("amoled_black")?.toBooleanStrictOrNull() ?: true,
            parallelEnabled = props.getProperty("parallel_enabled")?.toBooleanStrictOrNull() ?: true,
            minimizeToTray = props.getProperty("minimize_to_tray")?.toBooleanStrictOrNull() ?: true,
            statsEnabled = props.getProperty("stats_enabled")?.toBooleanStrictOrNull() ?: true,
            autoAccept = props.getProperty("auto_accept")?.toBooleanStrictOrNull() ?: false,
            autoUpdate = props.getProperty("auto_update")?.toBooleanStrictOrNull() ?: true,
            trustedPeers = DesktopTrustedKeyStore.listAll(),
        )
    }

    private fun save(s: DesktopSettingsState) {
        val props = Properties().apply {
            setProperty("device_name", s.deviceName)
            setProperty("download_dir", s.downloadDir.absolutePath)
            setProperty("theme_mode", s.themeMode.toString())
            setProperty("language_mode", s.languageMode.toString())
            setProperty("amoled_black", s.amoledBlack.toString())
            setProperty("parallel_enabled", s.parallelEnabled.toString())
            setProperty("minimize_to_tray", s.minimizeToTray.toString())
            setProperty("stats_enabled", s.statsEnabled.toString())
            setProperty("auto_accept", s.autoAccept.toString())
            setProperty("auto_update", s.autoUpdate.toString())
        }
        runCatching { file.outputStream().use { props.store(it, "K-Share Desktop Settings") } }
    }

    companion object {
        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2

        const val LANG_SYSTEM = DesktopI18n.LANG_SYSTEM
        const val LANG_TR = DesktopI18n.LANG_TR
        const val LANG_EN = DesktopI18n.LANG_EN

        fun defaultDeviceName(): String {
            val host = System.getenv("COMPUTERNAME")?.takeIf { it.isNotBlank() }
                ?: runCatching { InetAddress.getLocalHost().hostName }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: System.getProperty("user.name")?.takeIf { it.isNotBlank() }
                ?: "K-Share PC"
            return host.substringBefore('.').take(32)
        }
    }
}
