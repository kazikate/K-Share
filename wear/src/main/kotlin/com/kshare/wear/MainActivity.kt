package com.kshare.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.kshare.core.KShareViewModel

class MainActivity : ComponentActivity() {
    private val vm: KShareViewModel by viewModels()

    /** Saat kısık (AOD / ambient) moddayken true. */
    private var ambient by mutableStateOf(false)

    /** Ambient güncellemesi (dakikada bir) sayacı: yanma korumasında içeriği kaydırmak için. */
    private var ambientTick by mutableIntStateOf(0)

    // Uygulama ambient modu desteklediğini bildirir; böylece kol inince saat uygulamayı kapatmaz,
    // kısık ekranda açık tutar. (WAKE_LOCK izni ve com.google.android.wearable kütüphanesi gerekir.)
    private val ambientCallback = object : AmbientLifecycleObserver.AmbientLifecycleCallback {
        override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
            ambient = true
        }

        override fun onExitAmbient() {
            ambient = false
        }

        override fun onUpdateAmbient() {
            ambientTick++
        }
    }
    private val ambientObserver = AmbientLifecycleObserver(this, ambientCallback)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(ambientObserver)
        // Wear Compose Material 3 (1.5+) is the Material 3 Expressive design system for Wear OS.
        setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    WearApp(vm)
                    // Ambient modda arayüzün üstü tamamen siyah, düşük güçlü bir ekranla kaplanır.
                    // Uygulama (ve süren aktarım) arkada çalışmaya devam eder, açık kalır.
                    if (ambient) AmbientScreen(ambientTick)
                }
            }
        }
    }
}

/** AOD ekranı: siyah zemin, sönük küçük yazı. Yanma koruması için her güncellemede birkaç piksel kayar. */
@Composable
private fun AmbientScreen(tick: Int) {
    val dx = ((tick % 5) - 2) * 3
    val dy = (((tick / 5) % 5) - 2) * 3
    Box(
        Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "K-Share",
            color = Color.White.copy(alpha = 0.55f),
            modifier = Modifier.offset(dx.dp, dy.dp),
        )
    }
}
