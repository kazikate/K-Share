package com.kshare.core

import android.app.Application
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Shared by the phone and watch apps. */
class KShareViewModel(app: Application) : AndroidViewModel(app) {

    val deviceName: String =
        Settings.Global.getString(app.contentResolver, Settings.Global.DEVICE_NAME)
            ?.takeIf { it.isNotBlank() } ?: Build.MODEL

    private val engine = KShareEngine(app, deviceName)
    val state: StateFlow<ShareState> = engine.state

    private val _selected = MutableStateFlow<List<Uri>>(emptyList())
    val selected: StateFlow<List<Uri>> = _selected.asStateFlow()

    private val _sendMode = MutableStateFlow(true)
    val sendMode: StateFlow<Boolean> = _sendMode.asStateFlow()

    fun setSendMode(value: Boolean) { _sendMode.value = value }

    fun setSelected(uris: List<Uri>) {
        _selected.value = uris
        _sendMode.value = true
    }

    fun toggle(uri: Uri) = _selected.update { if (uri in it) it - uri else it + uri }

    fun startSending() = engine.startDiscovery()
    fun startReceiving() = engine.startReceiving()
    fun sendTo(peer: Peer) = engine.sendTo(peer.id, _selected.value)
    fun accept() = engine.accept()
    fun decline() = engine.decline()
    fun stop() = engine.stopAll()

    override fun onCleared() {
        engine.stopAll()
    }
}
