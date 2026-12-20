package com.kshare.phone

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import java.io.File

/**
 * Diğer uygulamalardan (Samsung Dosyalarım, tarayıcılar vb.) "Birlikte aç" ile gelen
 * APK / APKS / XAPK / APKM dosyalarını şeffaf zemin üzerinde doğrudan K-Share Paket Yükleyici
 * BottomSheet'i ile kurar.
 */
class ExternalInstallActivity : ComponentActivity() {
    private var request by mutableStateOf<InstallRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        enableEdgeToEdge()

        val settings = AppSettings(this)
        request = buildInstallRequest(intent, settings)
        if (request == null) {
            finish()
            return
        }

        setContent {
            KShareTheme(settings) {
                Box(Modifier.fillMaxSize()) {
                    request?.let { req ->
                        PackageInstallSheet(
                            req = req,
                            settings = settings,
                            onDismiss = { finish() },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val next = buildInstallRequest(intent, AppSettings(this))
        if (next != null) request = next
    }

    private fun buildInstallRequest(intent: Intent?, settings: AppSettings): InstallRequest? {
        val uri = intent?.data ?: return null
        val name = resolveExternalDisplayName(this, uri, fallback = "package.apk")
        val file = if (uri.scheme == "file") uri.path?.let(::File) else null
        // Kullanıcı özellikle "Birlikte aç -> K-Share Paket Yükleyici" seçtiği için
        // Default/InstallerX modunda olsa bile kendi BottomSheet'imizi açıyoruz;
        // Root / Shizuku / Dhizuku seçiliyse o arka ucu koruyoruz.
        val forced = when (settings.installerMode) {
            AppSettings.INSTALLER_ROOT,
            AppSettings.INSTALLER_SHIZUKU,
            AppSettings.INSTALLER_DHIZUKU -> settings.installerMode
            else -> AppSettings.INSTALLER_KSHARE
        }
        return InstallRequest(
            uri = uri,
            file = file,
            displayName = name,
            forcedMode = forced,
        )
    }
}

/**
 * Diğer uygulamalardan "Birlikte aç" ile gelen metin / kod / log dosyalarını
 * doğrudan K-Share AMOLED Metin Görüntüleyici ile açar.
 */
class ExternalTextViewerActivity : ComponentActivity() {
    private var source by mutableStateOf<PhoneTextSource?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        source = buildTextSource(intent)
        if (source == null) {
            finish()
            return
        }

        val settings = AppSettings(this)
        setContent {
            KShareTheme(settings) {
                source?.let { src ->
                    PhoneTextViewerScreen(
                        source = src,
                        onDismiss = { finish() },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val next = buildTextSource(intent)
        if (next != null) source = next
    }

    private fun buildTextSource(intent: Intent?): PhoneTextSource? {
        val uri = intent?.data ?: return null
        val name = resolveExternalDisplayName(this, uri, fallback = "document.txt")
        val file = if (uri.scheme == "file") uri.path?.let(::File) else null
        return PhoneTextSource(name = name, uri = uri, file = file)
    }
}

private fun resolveExternalDisplayName(ctx: Context, uri: Uri, fallback: String): String {
    if (uri.scheme == "content") {
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val n = c.getString(idx)
                        if (!n.isNullOrBlank()) return n
                    }
                }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: fallback
}
