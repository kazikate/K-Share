package com.kshare.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

val LocalDesktopIsTr = staticCompositionLocalOf {
    Locale.getDefault().language.equals("tr", ignoreCase = true)
}

object DesktopI18n {
    const val LANG_SYSTEM = 0
    const val LANG_TR = 1
    const val LANG_EN = 2

    @Volatile
    private var currentMode: Int = LANG_SYSTEM

    fun setMode(mode: Int) {
        currentMode = mode.coerceIn(LANG_SYSTEM, LANG_EN)
    }

    fun isTurkish(mode: Int): Boolean = when (mode) {
        LANG_TR -> true
        LANG_EN -> false
        else -> Locale.getDefault().language.equals("tr", ignoreCase = true)
    }

    fun isTurkishNow(): Boolean = isTurkish(currentMode)

    fun localeFor(isTr: Boolean): Locale = if (isTr) Locale("tr", "TR") else Locale.US

    fun t(tr: String, en: String): String = if (isTurkishNow()) tr else en
}

@Composable
internal fun dt(tr: String, en: String): String = if (LocalDesktopIsTr.current) tr else en

@Composable
internal fun isDesktopTr(): Boolean = LocalDesktopIsTr.current
