package com.kshare.phone

import android.app.Activity
import android.content.ClipData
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
import java.util.Locale

private fun Activity.finishIsolated() {
    if (isTaskRoot) finishAndRemoveTask() else finish()
}

/**
 * Diğer uygulamalardan (Samsung Dosyalarım, tarayıcılar vb.) "Birlikte aç" ile gelen
 * APK / APKS / XAPK / APKM dosyalarını ana K-Share uygulamasını öne getirmeden
 * doğrudan şeffaf zemin üzerinde kurar.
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
            finishIsolated()
            return
        }

        setContent {
            KShareTheme(settings) {
                Box(Modifier.fillMaxSize()) {
                    request?.let { req ->
                        PackageInstallSheet(
                            req = req,
                            settings = settings,
                            embeddedInActivity = true,
                            onDismiss = { finishIsolated() },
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
 * ana K-Share uygulamasını açmadan doğrudan AMOLED Metin Görüntüleyici ile gösterir.
 */
class ExternalTextViewerActivity : ComponentActivity() {
    private var source by mutableStateOf<PhoneTextSource?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        source = buildTextSource(intent)
        if (source == null) {
            finishIsolated()
            return
        }

        val settings = AppSettings(this)
        setContent {
            KShareTheme(settings) {
                source?.let { src ->
                    PhoneTextViewerScreen(
                        source = src,
                        onDismiss = { finishIsolated() },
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

/**
 * Android TV dosya yöneticilerinden "Birlikte aç -> K-Share Media" ile gelen
 * görsel ve videoları ana K-Share uygulamasını başlatmadan doğrudan oynatır.
 */
class ExternalMediaViewerActivity : ComponentActivity() {
    private var mediaItem by mutableStateOf<TvMediaItem?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        mediaItem = buildMediaItem(intent)
        if (mediaItem == null) {
            finishIsolated()
            return
        }

        val settings = AppSettings(this)
        setContent {
            KShareTheme(settings) {
                mediaItem?.let { item ->
                    TvMediaViewerOverlay(
                        items = listOf(item),
                        initialIndex = 0,
                        onShare = { uri ->
                            val shareIntent = Intent(this@ExternalMediaViewerActivity, MainActivity::class.java).apply {
                                action = Intent.ACTION_SEND
                                type = if (item.isVideo) "video/*" else "image/*"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                clipData = ClipData.newRawUri(item.name, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { startActivity(shareIntent) }
                            finishIsolated()
                        },
                        onDismiss = { finishIsolated() },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val next = buildMediaItem(intent)
        if (next != null) mediaItem = next
    }

    private fun buildMediaItem(intent: Intent?): TvMediaItem? {
        val uri = intent?.data ?: return null
        val name = resolveExternalDisplayName(this, uri, fallback = "media")
        val mime = (intent.type ?: contentResolver.getType(uri)).orEmpty().lowercase(Locale.ROOT)
        val isVideo = mime.startsWith("video/") || (!mime.startsWith("image/") && isVideoFile(name))
        return TvMediaItem(uri = uri, name = name, isVideo = isVideo)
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
