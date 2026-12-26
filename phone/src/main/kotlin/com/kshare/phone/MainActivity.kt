package com.kshare.phone

import android.app.UiModeManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.IntentCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.kshare.core.KShareViewModel
import com.kshare.core.SplashGate
import com.kshare.core.Tab
import com.kshare.core.installKShareSplash
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow

enum class KShareLaunchAction {
    OpenSend,
    OpenSendWithFiles,
    OpenReceive,
    OpenWebShare,
    JoinQrSession,
    PairLanPeer,
    OpenTvMedia,
}

data class KShareLaunchEvent(
    val action: KShareLaunchAction,
    val payload: String? = null,
    val uri: Uri? = null,
    val isVideo: Boolean? = null,
    val id: Long = System.nanoTime(),
)

object KShareLaunchBus {
    val pending = MutableStateFlow<KShareLaunchEvent?>(null)

    fun emit(
        action: KShareLaunchAction,
        payload: String? = null,
        uri: Uri? = null,
        isVideo: Boolean? = null,
    ) {
        pending.value = KShareLaunchEvent(action, payload, uri, isVideo)
    }

    fun consume(id: Long) {
        if (pending.value?.id == id) pending.value = null
    }
}

class MainActivity : ComponentActivity() {
    private val vm: KShareViewModel by viewModels()
    private val splashGate = SplashGate()

    override fun onCreate(savedInstanceState: Bundle?) {
        installKShareSplash(splashGate)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val isRealTv = isTvDevice()
        kotlin.concurrent.thread(name = "kshare-startup-hooks") {
            syncTvMediaAlias(isRealTv)
            if (!isRealTv) registerShortcuts()
        }
        handleIntent(intent)
        val settings = AppSettings(this)
        val appVersion = resolveAppVersionName()
        setContent {
            val isTv = isRealTv || settings.forceTvMode
            LaunchedEffect(isTv, isRealTv) {
                if (!isRealTv) {
                    requestedOrientation = if (isTv) {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    }
                }
            }
            KShareTheme(settings) {
                if (isTv) {
                    TvApp(
                        vm = vm,
                        settings = settings,
                        isRealTv = isRealTv,
                        onReady = splashGate::release,
                    )
                } else {
                    PhoneApp(vm, settings, onReady = splashGate::release)
                }
                if (appVersion.isNotEmpty()) {
                    AutoUpdateCheckHost(
                        currentVersion = appVersion,
                        isTv = isTv,
                        onSendWearApk = { uri ->
                            vm.setSelected(listOf(uri))
                            vm.setTab(Tab.Send)
                            KShareLaunchBus.emit(KShareLaunchAction.OpenSendWithFiles)
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun syncTvMediaAlias(enable: Boolean) {
        runCatching {
            val cn = ComponentName(this, "com.kshare.phone.TvMediaViewAlias")
            val desired = if (enable) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            if (packageManager.getComponentEnabledSetting(cn) != desired) {
                packageManager.setComponentEnabledSetting(
                    cn,
                    desired,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }

    private fun isTvDevice(): Boolean {
        val uiMode = getSystemService(UiModeManager::class.java)?.currentModeType
        return uiMode == Configuration.UI_MODE_TYPE_TELEVISION ||
            packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }

    private fun resolveAppVersionName(): String = runCatching {
        val info = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
        info.versionName?.trim().orEmpty()
    }.getOrDefault("")

    private fun resolveDisplayName(uri: Uri): String {
        if (uri.scheme.equals("content", ignoreCase = true)) {
            runCatching {
                contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val n = c.getString(0)?.trim()
                        if (!n.isNullOrEmpty()) return n
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "media"
    }

    private fun handleIntent(intent: Intent) {
        val dataUri = intent.data
        if (intent.action == Intent.ACTION_VIEW && dataUri != null) {
            if (dataUri.scheme.equals("kshare", ignoreCase = true)) {
                when (dataUri.host) {
                    "join" -> {
                        val targetUrl = dataUri.getQueryParameter("url")?.trim()
                        if (!targetUrl.isNullOrEmpty()) {
                            KShareLaunchBus.emit(KShareLaunchAction.JoinQrSession, targetUrl)
                            return
                        }
                    }
                    "pair" -> {
                        KShareLaunchBus.emit(KShareLaunchAction.PairLanPeer, dataUri.toString())
                        return
                    }
                }
            } else if (
                (dataUri.scheme.equals("https", ignoreCase = true) || dataUri.scheme.equals("http", ignoreCase = true)) &&
                dataUri.host.equals("kazikate.github.io", ignoreCase = true) &&
                dataUri.path?.startsWith("/K-Share/pair") == true
            ) {
                KShareLaunchBus.emit(KShareLaunchAction.PairLanPeer, dataUri.toString())
                return
            } else if (
                dataUri.scheme.equals("content", ignoreCase = true) ||
                dataUri.scheme.equals("file", ignoreCase = true)
            ) {
                val mime = (intent.type ?: contentResolver.getType(dataUri)).orEmpty().lowercase(Locale.ROOT)
                val name = resolveDisplayName(dataUri)
                val isVideo = mime.startsWith("video/") || (!mime.startsWith("image/") && isVideoFile(name))
                val isImage = mime.startsWith("image/") || (!isVideo && isImageFile(name))
                if (isVideo || isImage) {
                    KShareLaunchBus.emit(
                        action = KShareLaunchAction.OpenTvMedia,
                        payload = name,
                        uri = dataUri,
                        isVideo = isVideo,
                    )
                    return
                }
            }
        }

        if (intent.getBooleanExtra(EXTRA_OPEN_RECEIVE, false)) {
            vm.setTab(Tab.Receive)
            KShareLaunchBus.emit(KShareLaunchAction.OpenReceive)
            return
        }

        when (intent.getStringExtra(EXTRA_LAUNCH_ACTION)) {
            ACTION_SEND_TAB -> {
                vm.setTab(Tab.Send)
                KShareLaunchBus.emit(KShareLaunchAction.OpenSend)
                return
            }
            ACTION_RECEIVE -> {
                vm.setTab(Tab.Receive)
                KShareLaunchBus.emit(KShareLaunchAction.OpenReceive)
                return
            }
            ACTION_WEB_QR -> {
                vm.setTab(Tab.Send)
                KShareLaunchBus.emit(KShareLaunchAction.OpenWebShare)
                return
            }
        }

        val uris = extractSharedUris(intent)
        if (uris.isNotEmpty()) {
            vm.setSelected(uris)
            vm.setTab(Tab.Send)
            KShareLaunchBus.emit(KShareLaunchAction.OpenSendWithFiles)
        }
    }

    private fun extractSharedUris(intent: Intent): List<Uri> {
        val out = LinkedHashSet<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { out += it }
                if (out.isEmpty()) {
                    val clip = intent.clipData
                    if (clip != null) {
                        for (i in 0 until clip.itemCount) {
                            clip.getItemAt(i).uri?.let { out += it }
                        }
                    }
                }
                if (out.isEmpty()) {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                        ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
                    if (!sharedText.isNullOrEmpty()) {
                        saveSharedTextToCache(sharedText)?.let { out += it }
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?.let { out.addAll(it) }
                if (out.isEmpty()) {
                    val clip = intent.clipData
                    if (clip != null) {
                        for (i in 0 until clip.itemCount) {
                            clip.getItemAt(i).uri?.let { out += it }
                        }
                    }
                }
            }
        }
        return out.toList()
    }

    private fun saveSharedTextToCache(text: String): Uri? = runCatching {
        val dir = File(cacheDir, "shared_text").apply { mkdirs() }
        val stamp = SimpleDateFormat("HHmmss", Locale.US).format(Date())
        val file = File(dir, "KShare_Note_$stamp.txt")
        file.writeText(text)
        Uri.fromFile(file)
    }.getOrNull()

    private fun registerShortcuts() {
        val isTr = Locale.getDefault().language == "tr"

        val sendShortcut = ShortcutInfoCompat.Builder(this, "kshare_send")
            .setShortLabel(if (isTr) "Gönder" else "Send")
            .setLongLabel(if (isTr) "Dosya Gönder" else "Send Files")
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_shortcut_send))
            .setIntent(
                Intent(this, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    putExtra(EXTRA_LAUNCH_ACTION, ACTION_SEND_TAB)
                },
            )
            .build()

        val receiveShortcut = ShortcutInfoCompat.Builder(this, "kshare_receive")
            .setShortLabel(if (isTr) "Al" else "Receive")
            .setLongLabel(if (isTr) "Dosya Al" else "Receive Files")
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_shortcut_receive))
            .setIntent(
                Intent(this, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    putExtra(EXTRA_LAUNCH_ACTION, ACTION_RECEIVE)
                },
            )
            .build()

        val webQrShortcut = ShortcutInfoCompat.Builder(this, "kshare_web_qr")
            .setShortLabel(if (isTr) "QR Paylaş" else "QR Share")
            .setLongLabel(if (isTr) "Web / QR ile Paylaş" else "Share via Web / QR")
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_shortcut_qr))
            .setIntent(
                Intent(this, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    putExtra(EXTRA_LAUNCH_ACTION, ACTION_WEB_QR)
                },
            )
            .build()

        runCatching {
            ShortcutManagerCompat.removeAllDynamicShortcuts(this)
            ShortcutManagerCompat.setDynamicShortcuts(
                this,
                listOf(sendShortcut, receiveShortcut, webQrShortcut),
            )
        }
    }

    companion object {
        const val EXTRA_OPEN_RECEIVE = "com.kshare.phone.OPEN_RECEIVE"
        const val EXTRA_LAUNCH_ACTION = "com.kshare.phone.LAUNCH_ACTION"
        const val ACTION_SEND_TAB = "send"
        const val ACTION_RECEIVE = "receive"
        const val ACTION_WEB_QR = "web_qr"
    }
}
