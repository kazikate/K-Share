package com.kshare.core

import android.app.Application
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Tab { Send, Receive, Files }

/** Telefon, TV ve saat uygulaması ortak kullanır. */
class KShareViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("kshare", 0)

    val systemName: String =
        Settings.Global.getString(app.contentResolver, Settings.Global.DEVICE_NAME)
            ?.takeIf { it.isNotBlank() } ?: Build.MODEL

    private val _deviceName = MutableStateFlow(
        prefs.getString("name", null)?.takeIf { it.isNotBlank() } ?: systemName,
    )
    val deviceNameFlow: StateFlow<String> = _deviceName.asStateFlow()
    val deviceName: String get() = _deviceName.value

    private val _parallelEnabled = MutableStateFlow(prefs.getBoolean("parallel", true))
    val parallelEnabled: StateFlow<Boolean> = _parallelEnabled.asStateFlow()

    private val engine = KShareEngine(app, _deviceName.value).apply {
        parallelEnabled = _parallelEnabled.value
    }
    val state: StateFlow<ShareState> = engine.state
    val lanListenEndpoint: StateFlow<LanListenEndpoint?> = engine.lanListenEndpoint

    private val _selected = MutableStateFlow<List<Uri>>(emptyList())
    val selected: StateFlow<List<Uri>> = _selected.asStateFlow()

    private val _tab = MutableStateFlow(Tab.Send)
    val tab: StateFlow<Tab> = _tab.asStateFlow()

    private val _files = MutableStateFlow<List<SavedFile>>(emptyList())
    val files: StateFlow<List<SavedFile>> = _files.asStateFlow()

    fun setTab(value: Tab) { _tab.value = value }

    fun setSelected(uris: List<Uri>) {
        _selected.value = uris
        _tab.value = Tab.Send
    }

    fun selectOnly(uri: Uri) { _selected.value = listOf(uri) }

    fun toggle(uri: Uri) = _selected.update { if (uri in it) it - uri else it + uri }

    fun setDeviceName(name: String) {
        val n = name.trim().take(32).ifEmpty { systemName }
        prefs.edit().putString("name", n).apply()
        _deviceName.value = n
        engine.deviceName = n
        if (engine.state.value.stage == Stage.Advertising) engine.startReceiving()
    }

    fun resetDeviceName() = setDeviceName(systemName)

    fun setParallelEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("parallel", enabled).apply()
        _parallelEnabled.value = enabled
        engine.parallelEnabled = enabled
    }

    fun refreshFiles() {
        _files.value = FileStore.list(getApplication<Application>())
    }

    fun deleteFile(file: SavedFile) {
        FileStore.delete(getApplication<Application>(), file.uri)
        refreshFiles()
    }

    fun startSending() {
        engine.clearTransfers()
        engine.startDiscovery()
    }

    fun startReceiving() {
        engine.clearTransfers()
        engine.startReceiving()
    }

    /**
     * TV veya doğrudan LAN QR paylaşımı için kamera, Circle to Search ve
     * uygulama içi tarayıcının hepsiyle uyumlu Quick Pair adresi üretir.
     */
    fun buildPairUri(): String? {
        val ep = lanListenEndpoint.value ?: return null
        return Uri.Builder()
            .scheme("https")
            .authority("kazikate.github.io")
            .appendPath("K-Share")
            .appendPath("pair")
            .appendQueryParameter("ip", ep.ip)
            .appendQueryParameter("port", ep.port.toString())
            .appendQueryParameter("id", ep.deviceId)
            .appendQueryParameter("name", _deviceName.value)
            .build()
            .toString()
    }

    fun registerDirectLanPeer(host: String, port: Int, deviceId: String, name: String): Peer =
        engine.registerDirectLanPeer(host, port, deviceId, name)

    fun sendDirectLan(host: String, port: Int, deviceId: String, name: String) =
        engine.sendDirectLan(host, port, deviceId, name, _selected.value)

    fun sendTo(peer: Peer) = engine.sendTo(peer.id, _selected.value)
    fun accept() = engine.accept()
    fun decline() = engine.decline()
    fun confirmOutgoing() = engine.confirmOutgoing()
    fun declineOutgoing() = engine.declineOutgoing()
    fun stop() = engine.stopAll()

    /** Süren aktarımı duraklatır / devam ettirir (iki tarafta da eşzamanlı). */
    fun pause() = engine.pauseTransfer()
    fun resume() = engine.resumeTransfer()
    fun togglePause() = engine.togglePause()

    /** Süren aktarımı tamamen iptal eder (iki tarafta da durur). */
    fun cancel() = engine.cancelTransfer()

    /** Kuyruktaki veya o an aktarılan tek bir dosyayı iptal eder. */
    fun cancelItem(id: Long) = engine.cancelItem(id)

    fun remove(uri: Uri) = _selected.update { it - uri }

    fun clearSelected() {
        _selected.value = emptyList()
    }

    init {
        // Gönderim bitince seçili dosyalar temizlensin
        viewModelScope.launch {
            engine.state.collect { s ->
                if (s.stage == Stage.Done && _selected.value.isNotEmpty()) _selected.value = emptyList()
            }
        }
    }

    override fun onCleared() {
        engine.stopAll()
    }
}
