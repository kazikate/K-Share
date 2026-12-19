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
    OpenSend,
    OpenReceive,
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
            ACTION_SEND_TAB -> {
                vm.setTab(Tab.Send)
                KShareLaunchBus.pending.value = KShareLaunchAction.OpenSend
                return
            }
            ACTION_RECEIVE -> {
                vm.setTab(Tab.Receive)
                KShareLaunchBus.pending.value = KShareLaunchAction.OpenReceive
                return
            }
            ACTION_WEB_QR -> {
                vm.setTab(Tab.Send)
                KShareLaunchBus.pending.value = KShareLaunchAction.OpenWebShare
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

        // Hem Launcher kısayolu hem de Galeri Direct Share hedefi olarak çalışır
        val webQrShortcut = ShortcutInfoCompat.Builder(this, SHORTCUT_WEB_QR)
            .setShortLabel(if (isTr) "QR Paylaş" else "QR Share")
            .setLongLabel(if (isTr) "Web / QR ile Paylaş" else "Share via Web / QR")
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_shortcut_qr))
            .setLongLived(true)
            .setCategories(setOf("com.kshare.phone.category.WEB_QR_SHARE"))
            .setIntent(
                Intent(this, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    putExtra(EXTRA_LAUNCH_ACTION, ACTION_WEB_QR)
                },
            )
            .build()

        runCatching {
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
        const val SHORTCUT_WEB_QR = "kshare_direct_web_qr"
    }
}
