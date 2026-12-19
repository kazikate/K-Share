package com.kshare.phone

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.kshare.core.KShareViewModel
import com.kshare.core.SplashGate
import com.kshare.core.Tab
import com.kshare.core.installKShareSplash
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow

enum class KShareLaunchAction {
    OpenReceive,
    OpenApps,
    OpenText,
    OpenWebShare,
}

object KShareLaunchBus {
    val pending = MutableStateFlow<KShareLaunchAction?>(null)
}

class MainActivity : ComponentActivity() {
    private val vm: KShareViewModel by viewModels()
    private val splashGate = SplashGate()

    override fun onCreate(savedInstanceState: Bundle?) {
        installKShareSplash(splashGate)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        registerShortcuts()
        handleIntent(intent)
        val settings = AppSettings(this)
        setContent { KShareTheme(settings) { PhoneApp(vm, settings, onReady = splashGate::release) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        if (intent.getBooleanExtra(EXTRA_OPEN_RECEIVE, false)) {
            vm.setTab(Tab.Receive)
            KShareLaunchBus.pending.value = KShareLaunchAction.OpenReceive
            return
        }

        when (intent.getStringExtra(EXTRA_LAUNCH_ACTION)) {
            ACTION_RECEIVE -> {
                vm.setTab(Tab.Receive)
                KShareLaunchBus.pending.value = KShareLaunchAction.OpenReceive
                return
            }
            ACTION_APPS -> {
                vm.setTab(Tab.Send)
                KShareLaunchBus.pending.value = KShareLaunchAction.OpenApps
                return
            }
            ACTION_TEXT -> {
                vm.setTab(Tab.Send)
                KShareLaunchBus.pending.value = KShareLaunchAction.OpenText
                return
            }
        }

        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND ->
                listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> return
        }
        if (uris.isNotEmpty()) {
            vm.setSelected(uris)
            val shortcutId = intent.getStringExtra(ShortcutManagerCompat.EXTRA_SHORTCUT_ID)
            if (shortcutId == SHORTCUT_WEB_QR) {
                KShareLaunchBus.pending.value = KShareLaunchAction.OpenWebShare
            }
        }
    }

    private fun registerShortcuts() {
        val isTr = Locale.getDefault().language == "tr"
        val iconRes = applicationInfo.icon.takeIf { it != 0 } ?: R.drawable.ic_kshare_tile
        val icon = IconCompat.createWithResource(this, iconRes)

        val receiveShortcut = ShortcutInfoCompat.Builder(this, "kshare_receive")
            .setShortLabel(if (isTr) "Dosya Al" else "Receive")
            .setLongLabel(if (isTr) "Dosya Almaya Başla" else "Start Receiving Files")
            .setIcon(icon)
            .setIntent(
                Intent(this, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    putExtra(EXTRA_LAUNCH_ACTION, ACTION_RECEIVE)
                },
            )
            .build()

        val appsShortcut = ShortcutInfoCompat.Builder(this, "kshare_apps")
            .setShortLabel(if (isTr) "APK Gönder" else "Send Apps")
            .setLongLabel(if (isTr) "Uygulama (APK) Gönder" else "Send Installed Apps")
            .setIcon(icon)
            .setIntent(
                Intent(this, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    putExtra(EXTRA_LAUNCH_ACTION, ACTION_APPS)
                },
            )
            .build()

        val textShortcut = ShortcutInfoCompat.Builder(this, "kshare_text")
            .setShortLabel(if (isTr) "Metin / Pano" else "Share Text")
            .setLongLabel(if (isTr) "Metin veya Pano Paylaş" else "Share Text or Clipboard")
            .setIcon(icon)
            .setIntent(
                Intent(this, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    putExtra(EXTRA_LAUNCH_ACTION, ACTION_TEXT)
                },
            )
            .build()

        // Android Paylaş menüsünde doğrudan Web / QR hedefi olarak görünür
        val webQrDirectShare = ShortcutInfoCompat.Builder(this, SHORTCUT_WEB_QR)
            .setShortLabel(if (isTr) "Web / QR Paylaş" else "Web / QR Share")
            .setLongLabel(if (isTr) "K-Share Web / QR ile Paylaş" else "Share via K-Share Web / QR")
            .setIcon(icon)
            .setLongLived(true)
            .setCategories(setOf("com.kshare.phone.category.WEB_QR_SHARE"))
            .setIntent(
                Intent(this, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                },
            )
            .build()

        runCatching {
            ShortcutManagerCompat.setDynamicShortcuts(
                this,
                listOf(receiveShortcut, appsShortcut, textShortcut, webQrDirectShare),
            )
        }
    }

    companion object {
        const val EXTRA_OPEN_RECEIVE = "com.kshare.phone.OPEN_RECEIVE"
        const val EXTRA_LAUNCH_ACTION = "com.kshare.phone.LAUNCH_ACTION"
        const val ACTION_RECEIVE = "receive"
        const val ACTION_APPS = "apps"
        const val ACTION_TEXT = "text"
        const val SHORTCUT_WEB_QR = "kshare_direct_web_qr"
    }
}
