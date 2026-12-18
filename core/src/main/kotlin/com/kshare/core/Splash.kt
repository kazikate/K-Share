package com.kshare.core

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.animation.AnticipateInterpolator
import androidx.core.animation.doOnEnd
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

/**
 * Splash ekranını uygulama hazır olana kadar tutar.
 * [release] çağrılmazsa takılı kalmasın diye [timeoutMs] sonra kendiliğinden bırakır.
 */
class SplashGate(timeoutMs: Long = 1500L) {
    @Volatile
    var ready = false
        private set

    init {
        Handler(Looper.getMainLooper()).postDelayed({ ready = true }, timeoutMs)
    }

    fun release() {
        ready = true
    }
}

/**
 * Sistem splash ekranını kurar (SplashScreen API). [Activity.onCreate] içinde, super.onCreate'ten ÖNCE çağrılmalı.
 * Çıkışta ikon küçülüp döner, ekran solar.
 */
fun Activity.installKShareSplash(gate: SplashGate) {
    val splashScreen = installSplashScreen()
    splashScreen.setKeepOnScreenCondition { !gate.ready }
    splashScreen.setOnExitAnimationListener { provider ->
        try {
            val animators = mutableListOf(
                ObjectAnimator.ofFloat(provider.view, "alpha", 1f, 0f),
            )
            // Bazı OEM cihazlar iconView vermeyebilir; güvenli şekilde dene
            val icon = try {
                provider.iconView
            } catch (e: Exception) {
                null
            }
            @Suppress("SENSELESS_COMPARISON")
            if (icon != null) {
                animators += ObjectAnimator.ofFloat(icon, "scaleX", 1f, 0.5f)
                animators += ObjectAnimator.ofFloat(icon, "scaleY", 1f, 0.5f)
                animators += ObjectAnimator.ofFloat(icon, "rotation", 0f, -90f)
            } else {
                Log.w("KShareSplash", "iconView yok - OEM cihaz")
            }
            AnimatorSet().apply {
                playTogether(animators.toList())
                interpolator = AnticipateInterpolator()
                duration = 750
                doOnEnd { provider.remove() }
                start()
            }
        } catch (e: Exception) {
            Log.e("KShareSplash", "Çıkış animasyonu hatası", e)
            try {
                provider.remove()
            } catch (e2: Exception) {
                Log.e("KShareSplash", "Splash kaldırılamadı", e2)
            }
        }
    }
}
