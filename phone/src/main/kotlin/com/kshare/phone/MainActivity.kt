package com.kshare.phone

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import com.kshare.core.KShareViewModel
import com.kshare.core.SplashGate
import com.kshare.core.Tab
import com.kshare.core.installKShareSplash

class MainActivity : ComponentActivity() {
    private val vm: KShareViewModel by viewModels()
    private val splashGate = SplashGate()

    override fun onCreate(savedInstanceState: Bundle?) {
        installKShareSplash(splashGate)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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
            return
        }
        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND ->
                listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> return
        }
        if (uris.isNotEmpty()) vm.setSelected(uris)
    }

    companion object {
        const val EXTRA_OPEN_RECEIVE = "com.kshare.phone.OPEN_RECEIVE"
    }
}
